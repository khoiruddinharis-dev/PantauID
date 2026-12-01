package com.pantau.cctv.feature.snapshots

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.DispatcherProvider
import com.pantau.cctv.domain.model.SnapshotRecord
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SnapshotsUiState(
    val snapshots: List<SnapshotRecord> = emptyList(),
    val selectedPreview: SnapshotRecord? = null,
    val isDeleting: Boolean = false,
    val statusMessage: String? = null
)

sealed interface SnapshotsEvent {
    data class OpenPreview(val record: SnapshotRecord) : SnapshotsEvent
    data object DismissPreview : SnapshotsEvent
    data class DeleteSnapshot(val record: SnapshotRecord) : SnapshotsEvent
    data object DismissStatusMessage : SnapshotsEvent
}

/**
 * UDF ViewModel powering the Jepretan gallery tab.
 */
class SnapshotsViewModel(
    private val snapshotRepository: SnapshotRepository,
    private val dispatcherProvider: DispatcherProvider,
    private val logger: AppLogger
) : ViewModel() {

    private val _uiState = MutableStateFlow(SnapshotsUiState())
    val uiState: StateFlow<SnapshotsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch(dispatcherProvider.io) {
            snapshotRepository.observeSnapshots().collect { list ->
                _uiState.update { it.copy(snapshots = list) }
            }
        }
    }

    fun onEvent(event: SnapshotsEvent) {
        when (event) {
            is SnapshotsEvent.OpenPreview -> {
                _uiState.update { it.copy(selectedPreview = event.record) }
            }
            SnapshotsEvent.DismissPreview -> {
                _uiState.update { it.copy(selectedPreview = null) }
            }
            is SnapshotsEvent.DeleteSnapshot -> {
                deleteSnapshot(event.record)
            }
            SnapshotsEvent.DismissStatusMessage -> {
                _uiState.update { it.copy(statusMessage = null) }
            }
        }
    }

    private fun deleteSnapshot(record: SnapshotRecord) {
        if (_uiState.value.isDeleting) return
        _uiState.update { it.copy(isDeleting = true) }
        viewModelScope.launch(dispatcherProvider.io) {
            when (val res = snapshotRepository.deleteSnapshot(record)) {
                is AppResult.Success -> {
                    _uiState.update { state ->
                        val nextPreview = if (state.selectedPreview?.id == record.id) null else state.selectedPreview
                        state.copy(
                            isDeleting = false,
                            selectedPreview = nextPreview,
                            statusMessage = "Jepretan dihapus"
                        )
                    }
                }
                is AppResult.Failure -> {
                    logger.warn(TAG, "Delete snapshot failed: ${res.error.message}", res.error.cause)
                    _uiState.update {
                        it.copy(isDeleting = false, statusMessage = res.error.message)
                    }
                }
            }
        }
    }

    companion object {
        private const val TAG = "SnapshotsViewModel"
    }
}
