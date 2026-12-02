package com.pantau.cctv.data.remote

import com.pantau.cctv.domain.model.Camera
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Executes batch health probes with strict per-host concurrency limits (<= 3, <= 2 on Jasa Marga)
 * so probing 1,298+ cameras never floods upstreams or triggers HTTP 502 rate-limiting.
 */
class BatchHealthCheckRunner(
    private val healthChecker: CameraHealthChecker,
    private val globalConcurrency: Int = 8,
    private val batchSize: Int = 24
) {
    suspend fun checkInBatches(
        cameras: List<Camera>,
        onBatchCompleted: suspend (batchResults: List<HealthCheckResult>, checkedCount: Int, total: Int) -> Unit
    ): List<HealthCheckResult> {
        if (cameras.isEmpty()) return emptyList()

        val globalSem = Semaphore(globalConcurrency)
        val perHostSemaphores = ConcurrentHashMap<String, Semaphore>()
        val results = mutableListOf<HealthCheckResult>()
        val interleaved = interleaveByHost(cameras)

        for (chunk in interleaved.chunked(batchSize)) {
            currentCoroutineContext().ensureActive()
            val batchResults = coroutineScope {
                chunk.map { camera ->
                    async {
                        val host = extractHost(camera.streamUrl)
                        val hostLimit = if (host.contains("jasamarga")) 2 else MAX_PER_HOST_CONCURRENCY
                        val hostSem = perHostSemaphores.computeIfAbsent(host) { Semaphore(hostLimit) }
                        globalSem.withPermit {
                            hostSem.withPermit {
                                healthChecker.check(camera)
                            }
                        }
                    }
                }.awaitAll()
            }
            results.addAll(batchResults)
            onBatchCompleted(batchResults, results.size, cameras.size)
        }
        return results
    }

    private fun interleaveByHost(cameras: List<Camera>): List<Camera> {
        val queues = LinkedHashMap<String, ArrayDeque<Camera>>()
        cameras.forEach { cam ->
            val host = extractHost(cam.streamUrl)
            queues.getOrPut(host) { ArrayDeque() }.addLast(cam)
        }
        val output = ArrayList<Camera>(cameras.size)
        while (output.size < cameras.size) {
            var progressed = false
            queues.values.forEach { queue ->
                if (queue.isNotEmpty()) {
                    output.add(queue.removeFirst())
                    progressed = true
                }
            }
            if (!progressed) break
        }
        return output
    }

    private fun extractHost(url: String): String {
        return try {
            URI(url).host?.lowercase().orEmpty().ifBlank { "default" }
        } catch (_: Exception) {
            "default"
        }
    }

    companion object {
        const val MAX_PER_HOST_CONCURRENCY = 3
    }
}
