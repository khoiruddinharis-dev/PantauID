package com.pantau.cctv.ui.shell

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.DispatcherProvider
import com.pantau.cctv.domain.repository.CameraRepository
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * UDF ViewModel controlling top-level shell navigation, live clock, greeting, and grid density.
 */
class AdaptiveShellViewModel(
    private val dispatcherProvider: DispatcherProvider,
    private val logger: AppLogger,
    private val cameraRepository: CameraRepository? = null,
    private val timeProvider: () -> LocalTime = { LocalTime.now() }
) : ViewModel() {

    private val clockFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

    private val _uiState = MutableStateFlow(createInitialState())
    val uiState: StateFlow<AdaptiveShellState> = _uiState.asStateFlow()

    init {
        startClockTicker()
        observeCatalogSummary()
    }

    fun onEvent(event: AdaptiveShellEvent) {
        when (event) {
            is AdaptiveShellEvent.SelectTab -> {
                logger.info(TAG, "Tab switched to ${event.tab.name}")
                _uiState.update { it.copy(selectedTab = event.tab) }
            }
            is AdaptiveShellEvent.SelectDensityMode -> {
                logger.info(TAG, "Grid density switched to ${event.mode.name}")
                _uiState.update { it.copy(densityMode = event.mode) }
            }
            is AdaptiveShellEvent.OpenShortcut -> {
                logger.info(TAG, "Quick shortcut opened: ${event.action.name}")
                _uiState.update { it.copy(activeShortcut = event.action) }
            }
            AdaptiveShellEvent.DismissShortcut -> {
                _uiState.update { it.copy(activeShortcut = null) }
            }
        }
    }

    private fun createInitialState(): AdaptiveShellState {
        val now = timeProvider()
        return AdaptiveShellState(
            greetingText = resolveGreeting(now.hour),
            formattedClock = now.format(clockFormatter)
        )
    }

    private fun observeCatalogSummary() {
        val repo = cameraRepository ?: return
        viewModelScope.launch(dispatcherProvider.io) {
            when (val seedResult = repo.seedIfEmpty()) {
                is AppResult.Failure -> {
                    logger.warn(TAG, "Seed failed: ${seedResult.error.message}", seedResult.error.cause)
                }
                is AppResult.Success -> {
                    if (seedResult.value > 0) {
                        logger.info(TAG, "Seeded ${seedResult.value} cameras on startup")
                    }
                }
            }
        }
        viewModelScope.launch(dispatcherProvider.io) {
            combine(repo.observeCameras(), repo.observeRegions()) { cameras, regions ->
                cameras.size to regions.size
            }.collect { (camerasCount, regionsCount) ->
                _uiState.update {
                    it.copy(cameraCount = camerasCount, regionCount = regionsCount)
                }
            }
        }
    }

    private fun startClockTicker() {
        viewModelScope.launch(dispatcherProvider.default) {
            while (isActive) {
                val now = timeProvider()
                val formatted = now.format(clockFormatter)
                val greeting = resolveGreeting(now.hour)
                _uiState.update { current ->
                    if (current.formattedClock == formatted && current.greetingText == greeting) {
                        current
                    } else {
                        current.copy(
                            formattedClock = formatted,
                            greetingText = greeting
                        )
                    }
                }
                delay(1_000L)
            }
        }
    }

    companion object {
        private const val TAG = "AdaptiveShellVM"

        fun resolveGreeting(hour: Int): String = when (hour) {
            in 4..10 -> "Selamat Pagi"
            in 11..14 -> "Selamat Siang"
            in 15..17 -> "Selamat Sore"
            else -> "Selamat Malam"
        }
    }
}
