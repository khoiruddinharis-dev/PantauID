package com.pantau.cctv.engine.thumbnail

import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.core.DispatcherProvider
import com.pantau.cctv.core.power.DevicePowerGuard
import com.pantau.cctv.domain.model.Camera
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Serialized single-worker thumbnail harvester guaranteeing strict Concurrency = 1,
 * viewport prioritization, >=1000ms inter-item cooldown, instant player yield, and power guarding.
 */
class StaggeredSequentialHarvester(
    private val diskCache: ThumbnailDiskCache,
    private val frameExtractor: FrameExtractor,
    private val powerGuard: DevicePowerGuard,
    private val dispatcherProvider: DispatcherProvider,
    private val logger: AppLogger,
    private val cooldownMs: Long = DEFAULT_COOLDOWN_MS,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcherProvider.io)
    private val queueLock = Any()
    private val extractionMutex = Mutex()
    private val wakeSignal = Channel<Unit>(Channel.CONFLATED)

    private val pendingCameras = LinkedHashMap<String, Camera>()
    private var prioritizedIds: List<String> = emptyList()
    private val failedBackoffUntilMs = HashMap<String, Long>()

    private val isPlayerSuspended = MutableStateFlow(false)
    val playerSuspended: StateFlow<Boolean> = isPlayerSuspended.asStateFlow()

    @Volatile
    private var activeExtractionJob: Job? = null

    private val _thumbnails = MutableStateFlow<Map<String, ThumbnailEntry>>(emptyMap())
    val thumbnails: StateFlow<Map<String, ThumbnailEntry>> = _thumbnails.asStateFlow()

    init {
        startPowerAndYieldWatcher()
        startWorkerLoop()
    }

    fun enqueueCameras(cameras: List<Camera>, visibleCameraIds: List<String> = emptyList()) {
        val initialEntries = mutableMapOf<String, ThumbnailEntry>()
        synchronized(queueLock) {
            pendingCameras.clear()
            cameras.forEach { cam ->
                pendingCameras[cam.id] = cam
                val existing = diskCache.getAnyExisting(cam.id)
                if (existing != null) {
                    initialEntries[cam.id] = ThumbnailEntry(
                        cameraId = cam.id,
                        filePath = existing.file.absolutePath,
                        updatedAtEpochMs = existing.updatedAtEpochMs,
                        status = ThumbnailStatus.READY
                    )
                }
            }
            if (visibleCameraIds.isNotEmpty()) {
                prioritizedIds = visibleCameraIds
            }
        }
        if (initialEntries.isNotEmpty()) {
            _thumbnails.update { current ->
                val next = current.toMutableMap()
                initialEntries.forEach { (id, entry) -> if (!next.containsKey(id)) next[id] = entry }
                next
            }
        }
        wakeSignal.trySend(Unit)
    }

    fun updateVisiblePriorities(visibleCameraIds: List<String>) {
        synchronized(queueLock) { prioritizedIds = visibleCameraIds }
        wakeSignal.trySend(Unit)
    }

    fun suspendForPlayer() {
        val wasSuspended = isPlayerSuspended.value
        isPlayerSuspended.value = true
        activeExtractionJob?.cancel(CancellationException("Suspended for active video player"))
        if (!wasSuspended) logger.info(TAG, "Harvester suspended immediately for active player")
    }

    fun resumeAfterPlayer() {
        val wasSuspended = isPlayerSuspended.value
        isPlayerSuspended.value = false
        if (wasSuspended) logger.info(TAG, "Harvester resumed after player closed")
        wakeSignal.trySend(Unit)
    }

    fun requestWake() {
        wakeSignal.trySend(Unit)
    }

    fun clearDiskCache() {
        diskCache.clearCache()
        _thumbnails.value = emptyMap()
        logger.info(TAG, "Thumbnail disk cache cleared by user")
    }

    fun shutdown() {
        activeExtractionJob?.cancel(CancellationException("Harvester shutdown"))
        scope.cancel()
        wakeSignal.close()
    }

    private fun startPowerAndYieldWatcher() {
        scope.launch {
            combine(isPlayerSuspended, powerGuard.policyState) { suspended, policy ->
                !suspended && policy.canHarvest
            }.collect { permitted ->
                if (!permitted) {
                    activeExtractionJob?.cancel(CancellationException("Paused by power or player guard"))
                } else {
                    wakeSignal.trySend(Unit)
                }
            }
        }
    }

    private fun startWorkerLoop() {
        scope.launch {
            while (isActive) {
                awaitPermitted()
                val nextCamera = pickNextDueCamera()
                if (nextCamera == null) {
                    wakeSignal.receive()
                    continue
                }

                processSingleCamera(nextCamera)

                if (cooldownMs > 0L && isPermittedNow()) {
                    delay(cooldownMs)
                }
            }
        }
    }

    private suspend fun awaitPermitted() {
        combine(isPlayerSuspended, powerGuard.policyState) { suspended, policy ->
            !suspended && policy.canHarvest
        }.first { it }
    }

    private fun isPermittedNow(): Boolean {
        return !isPlayerSuspended.value && powerGuard.policyState.value.canHarvest
    }

    private fun pickNextDueCamera(): Camera? {
        val effectiveTtlMs = powerGuard.policyState.value.effectiveTtlMs(diskCache.getDefaultTtlMs())
        val now = clockMs()
        val orderedCandidates = synchronized(queueLock) {
            if (pendingCameras.isEmpty()) return@synchronized emptyList()
            val ordered = LinkedHashMap<String, Camera>(pendingCameras.size)
            prioritizedIds.forEach { id ->
                pendingCameras[id]?.let { ordered[id] = it }
            }
            pendingCameras.values.forEach { cam ->
                if (!ordered.containsKey(cam.id)) {
                    ordered[cam.id] = cam
                }
            }
            ordered.values.toList()
        }

        for (camera in orderedCandidates) {
            val backoffUntil = synchronized(queueLock) { failedBackoffUntilMs[camera.id] ?: 0L }
            if (now < backoffUntil) {
                continue
            }
            val fresh = diskCache.getIfFresh(
                cameraId = camera.id,
                effectiveTtlMs = effectiveTtlMs,
                nowMs = now
            )
            if (fresh != null) {
                updateEntry(camera.id) { prev ->
                    ThumbnailEntry(
                        cameraId = camera.id,
                        filePath = fresh.file.absolutePath,
                        updatedAtEpochMs = fresh.updatedAtEpochMs,
                        status = ThumbnailStatus.READY,
                        errorMessage = null
                    )
                }
            } else {
                return camera
            }
        }
        return null
    }

    private suspend fun processSingleCamera(camera: Camera) {
        extractionMutex.withLock {
            if (!isPermittedNow()) return@withLock

            updateEntry(camera.id) { prev ->
                (prev ?: ThumbnailEntry(cameraId = camera.id)).copy(
                    status = ThumbnailStatus.REFRESHING,
                    errorMessage = null
                )
            }

            val targetFile = diskCache.getTargetFile(camera.id)
            var result: AppResult<ThumbnailExtractionOutcome>? = null
            val job = scope.launch {
                result = frameExtractor.extractToWebp(camera, targetFile)
            }
            activeExtractionJob = job

            try {
                job.join()
            } finally {
                if (activeExtractionJob === job) {
                    activeExtractionJob = null
                }
            }

            if (job.isCancelled || !isPermittedNow()) {
                updateEntry(camera.id) { prev ->
                    val fallbackStatus = if (prev?.filePath != null) ThumbnailStatus.READY else ThumbnailStatus.IDLE
                    (prev ?: ThumbnailEntry(cameraId = camera.id)).copy(status = fallbackStatus)
                }
                return@withLock
            }

            when (val outcome = result) {
                is AppResult.Success -> {
                    val data = outcome.value
                    synchronized(queueLock) { failedBackoffUntilMs.remove(camera.id) }
                    diskCache.commitFile(camera.id, targetFile, data.updatedAtEpochMs)
                    updateEntry(camera.id) {
                        ThumbnailEntry(
                            cameraId = camera.id,
                            filePath = data.filePath,
                            updatedAtEpochMs = data.updatedAtEpochMs,
                            status = ThumbnailStatus.READY,
                            errorMessage = null
                        )
                    }
                }
                is AppResult.Failure -> {
                    val effectiveTtlMs = powerGuard.policyState.value.effectiveTtlMs(diskCache.getDefaultTtlMs())
                    synchronized(queueLock) {
                        failedBackoffUntilMs[camera.id] = clockMs() + effectiveTtlMs
                    }
                    logger.warn(TAG, "Thumbnail failed for ${camera.id}: ${outcome.error.message}")
                    updateEntry(camera.id) { prev ->
                        (prev ?: ThumbnailEntry(cameraId = camera.id)).copy(
                            status = ThumbnailStatus.ERROR,
                            errorMessage = outcome.error.message
                        )
                    }
                }
                null -> {
                    logger.warn(TAG, "Thumbnail job ended without result for ${camera.id}")
                }
            }
        }
    }

    private inline fun updateEntry(
        cameraId: String,
        crossinline transform: (ThumbnailEntry?) -> ThumbnailEntry
    ) {
        _thumbnails.update { current ->
            val next = current.toMutableMap()
            next[cameraId] = transform(current[cameraId])
            next
        }
    }

    companion object {
        private const val TAG = "StaggeredHarvester"
        const val DEFAULT_COOLDOWN_MS = 1_000L
    }
}
