package com.pantau.cctv.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.DispatcherProvider
import com.pantau.cctv.core.power.DevicePowerGuard
import com.pantau.cctv.domain.model.Camera
import com.pantau.cctv.domain.repository.CameraRepository
import com.pantau.cctv.engine.thumbnail.StaggeredSequentialHarvester
import com.pantau.cctv.ui.navigation.PantauNavTab
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private data class FilterCriteria(
    val city: String? = null,
    val query: String = "",
    val hideOffline: Boolean = false
)

/**
 * UDF ViewModel powering Beranda, Pantau, Daftar, and Top Bar action sheets.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModel(
    private val cameraRepository: CameraRepository,
    private val harvester: StaggeredSequentialHarvester,
    private val powerGuard: DevicePowerGuard,
    private val dispatcherProvider: DispatcherProvider,
    private val logger: AppLogger,
    private val timeProvider: () -> LocalTime = { LocalTime.now() },
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) : ViewModel() {

    private val clockFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")
    private val filterCriteria = MutableStateFlow(FilterCriteria())
    private var lastVisibleIds: List<String> = emptyList()

    private val _uiState = MutableStateFlow(createInitialState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    init {
        startClockTicker()
        seedCatalogAndObserve()
    }

    fun onEvent(event: DashboardEvent) {
        when (event) {
            is DashboardEvent.SelectTab -> {
                _uiState.update { it.copy(selectedTab = event.tab) }
            }
            is DashboardEvent.SelectDensityMode -> {
                _uiState.update { it.copy(densityMode = event.mode) }
            }
            is DashboardEvent.SelectCity -> {
                filterCriteria.update { it.copy(city = event.city) }
                _uiState.update { it.copy(selectedCity = event.city) }
            }
            is DashboardEvent.OpenCityInMonitor -> {
                filterCriteria.update { it.copy(city = event.city) }
                _uiState.update {
                    it.copy(selectedTab = PantauNavTab.MONITOR, selectedCity = event.city)
                }
            }
            is DashboardEvent.UpdateSearchQuery -> {
                filterCriteria.update { it.copy(query = event.query) }
                _uiState.update { it.copy(searchQuery = event.query) }
            }
            DashboardEvent.ToggleHideOffline -> {
                val nextValue = !_uiState.value.hideOffline
                filterCriteria.update { it.copy(hideOffline = nextValue) }
                _uiState.update { it.copy(hideOffline = nextValue) }
            }
            is DashboardEvent.ToggleFavorite -> {
                viewModelScope.launch(dispatcherProvider.io) {
                    cameraRepository.toggleFavorite(event.cameraId)
                }
            }
            is DashboardEvent.OnVisibleCamerasChanged -> {
                if (event.cameraIds != lastVisibleIds) {
                    lastVisibleIds = event.cameraIds
                    harvester.updateVisiblePriorities(event.cameraIds)
                }
            }
            is DashboardEvent.OnCameraSelected -> {
                handleCameraSelected(event.camera)
            }
            DashboardEvent.DismissCameraPreview -> {
                _uiState.update { it.copy(selectedCameraPreview = null) }
            }
            is DashboardEvent.OpenTopSheet -> {
                _uiState.update { it.copy(activeSheet = event.sheet) }
            }
            DashboardEvent.DismissTopSheet -> {
                _uiState.update { it.copy(activeSheet = ActiveTopSheet.NONE) }
            }
            DashboardEvent.TriggerHealthCheckAll -> {
                runHealthCheckAll()
            }
            DashboardEvent.ClearWatchHistory -> {
                viewModelScope.launch(dispatcherProvider.io) {
                    cameraRepository.clearWatchHistory()
                    _uiState.update { it.copy(statusMessage = "Riwayat tontonan dibersihkan") }
                }
            }
            DashboardEvent.DismissStatusMessage -> {
                _uiState.update { it.copy(statusMessage = null) }
            }
        }
    }

    private fun handleCameraSelected(camera: Camera) {
        _uiState.update { it.copy(selectedCameraPreview = camera) }
        viewModelScope.launch(dispatcherProvider.io) {
            cameraRepository.markWatched(camera.id, clockMs())
        }
    }

    private fun runHealthCheckAll() {
        if (_uiState.value.isCheckingHealth) return
        _uiState.update { it.copy(isCheckingHealth = true) }
        viewModelScope.launch(dispatcherProvider.io) {
            when (val result = cameraRepository.refreshHealthAll()) {
                is AppResult.Success -> {
                    val summary = result.value
                    _uiState.update {
                        it.copy(
                            isCheckingHealth = false,
                            lastHealthSummary = summary,
                            statusMessage = "Cek selesai: ${summary.onlineCount}/${summary.totalChecked} kamera online"
                        )
                    }
                }
                is AppResult.Failure -> {
                    logger.warn(TAG, "Health check failed: ${result.error.message}", result.error.cause)
                    _uiState.update {
                        it.copy(
                            isCheckingHealth = false,
                            statusMessage = "Gagal memeriksa server: ${result.error.message}"
                        )
                    }
                }
            }
        }
    }

    private fun seedCatalogAndObserve() {
        viewModelScope.launch(dispatcherProvider.io) {
            when (val seedResult = cameraRepository.seedIfEmpty()) {
                is AppResult.Failure -> {
                    logger.warn(TAG, "Seed error: ${seedResult.error.message}", seedResult.error.cause)
                    _uiState.update { it.copy(statusMessage = seedResult.error.message) }
                }
                is AppResult.Success -> Unit
            }
        }

        viewModelScope.launch(dispatcherProvider.io) {
            cameraRepository.observeCameras().collect { allCameras ->
                harvester.enqueueCameras(allCameras, lastVisibleIds)
                _uiState.update { state ->
                    state.copy(
                        allCamerasCount = allCameras.size,
                        totalOnlineCount = allCameras.count { it.isOnline },
                        favoriteCameras = allCameras.filter { it.isFavorite }
                    )
                }
            }
        }

        viewModelScope.launch(dispatcherProvider.io) {
            filterCriteria
                .flatMapLatest { criteria ->
                    cameraRepository.observeCameras(
                        cityFilter = criteria.city,
                        searchQuery = criteria.query,
                        hideOffline = criteria.hideOffline
                    )
                }
                .collect { filtered ->
                    _uiState.update { it.copy(cameras = filtered) }
                }
        }

        viewModelScope.launch(dispatcherProvider.io) {
            combine(
                cameraRepository.observeRegions(),
                cameraRepository.observeWatchHistory(),
                harvester.thumbnails,
                powerGuard.policyState
            ) { regions, history, thumbs, power ->
                QuadState(regions, history, thumbs, power)
            }.collect { combined ->
                _uiState.update { state ->
                    state.copy(
                        regions = combined.regions,
                        watchHistory = combined.history,
                        thumbnails = combined.thumbnails,
                        powerPolicy = combined.powerPolicy
                    )
                }
            }
        }
    }

    private fun createInitialState(): DashboardUiState {
        val now = timeProvider()
        return DashboardUiState(
            greetingText = TimeLabelFormatter.formatGreetingUpper(now.hour),
            formattedClock = now.format(clockFormatter)
        )
    }

    private fun startClockTicker() {
        viewModelScope.launch(dispatcherProvider.default) {
            while (isActive) {
                val now = timeProvider()
                val formatted = now.format(clockFormatter)
                val greeting = TimeLabelFormatter.formatGreetingUpper(now.hour)
                _uiState.update { current ->
                    if (current.formattedClock == formatted && current.greetingText == greeting) {
                        current
                    } else {
                        current.copy(formattedClock = formatted, greetingText = greeting)
                    }
                }
                delay(1_000L)
            }
        }
    }

    private data class QuadState(
        val regions: List<com.pantau.cctv.domain.model.RegionSummary>,
        val history: List<Camera>,
        val thumbnails: Map<String, com.pantau.cctv.engine.thumbnail.ThumbnailEntry>,
        val powerPolicy: com.pantau.cctv.core.power.PowerPolicyState
    )

    companion object {
        private const val TAG = "DashboardViewModel"
    }
}
