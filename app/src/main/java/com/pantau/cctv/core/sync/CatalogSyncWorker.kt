package com.pantau.cctv.core.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.pantau.cctv.PantauApplication
import com.pantau.cctv.core.AppResult
import com.pantau.cctv.di.AppContainer
import com.pantau.cctv.di.DefaultAppContainer
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/**
 * WorkManager worker fetching updated Indonesian CCTV catalog JSON under unmetered Wi-Fi + healthy battery.
 */
class CatalogSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container: AppContainer = (applicationContext as? PantauApplication)?.appContainer
            ?: DefaultAppContainer(applicationContext)
        val logger = container.logger
        val settings = container.appSettingsRepository.settings.first()
        val url = settings.remoteCatalogUrl.trim()

        if (!settings.autoSyncCatalogEnabled || !CatalogSyncScheduler.isAutoSyncEligibleUrl(url)) {
            logger.info(TAG, "Skipping background catalog sync (disabled or non-HTTPS URL)")
            return Result.success()
        }

        return try {
            when (val res = container.cameraRepository.syncFromRemoteUrl(url)) {
                is AppResult.Success -> {
                    val countFormatted = NumberFormat.getIntegerInstance(Locale.forLanguageTag("id-ID")).format(res.value)
                    val summary = "$countFormatted kamera aktif · Berhasil"
                    container.appSettingsRepository.recordCatalogSyncStatus(System.currentTimeMillis(), summary)
                    logger.info(TAG, "Daily WorkManager catalog sync completed: $summary")
                    Result.success()
                }
                is AppResult.Failure -> {
                    val summary = "Gagal: ${res.error.message}"
                    container.appSettingsRepository.recordCatalogSyncStatus(System.currentTimeMillis(), summary)
                    logger.warn(
                        TAG,
                        "Daily WorkManager catalog sync failed (attempt=$runAttemptCount): ${res.error.message}",
                        res.error.cause
                    )
                    if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.failure()
                }
            }
        } catch (ce: CancellationException) {
            logger.info(TAG, "Daily WorkManager catalog sync cancelled")
            throw ce
        }
    }

    companion object {
        private const val TAG = "CatalogSyncWorker"
        private const val MAX_RETRIES = 3
    }
}
