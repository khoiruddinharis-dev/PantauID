package com.pantau.cctv.core.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.pantau.cctv.core.AppLogger
import java.util.concurrent.TimeUnit

/**
 * Abstracts scheduling/cancelling daily background catalog updates so ViewModels stay unit-testable on JVM.
 */
interface CatalogSyncScheduler {
    fun syncSchedule(autoSyncEnabled: Boolean, remoteCatalogUrl: String)

    companion object {
        const val UNIQUE_WORK_NAME = "pantau_daily_catalog_sync"

        fun isAutoSyncEligibleUrl(url: String): Boolean {
            val trimmed = url.trim()
            return trimmed.startsWith("https://", ignoreCase = true) && trimmed.length > 8
        }
    }
}

class WorkManagerCatalogSyncScheduler(
    context: Context,
    private val logger: AppLogger,
    private val workManagerProvider: () -> WorkManager = { WorkManager.getInstance(context.applicationContext) }
) : CatalogSyncScheduler {

    override fun syncSchedule(autoSyncEnabled: Boolean, remoteCatalogUrl: String) {
        val wm = runCatching { workManagerProvider() }.getOrElse { err ->
            logger.warn(TAG, "WorkManager unavailable while managing catalog sync schedule", err)
            return
        }
        if (!autoSyncEnabled || !CatalogSyncScheduler.isAutoSyncEligibleUrl(remoteCatalogUrl)) {
            wm.cancelUniqueWork(CatalogSyncScheduler.UNIQUE_WORK_NAME)
            logger.info(TAG, "Cancelled daily catalog sync work (enabled=$autoSyncEnabled)")
            return
        }

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.UNMETERED)
            .setRequiresBatteryNotLow(true)
            .build()

        val request = PeriodicWorkRequestBuilder<CatalogSyncWorker>(24L, TimeUnit.HOURS)
            .setConstraints(constraints)
            .addTag(CatalogSyncScheduler.UNIQUE_WORK_NAME)
            .build()

        wm.enqueueUniquePeriodicWork(
            CatalogSyncScheduler.UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
        logger.info(TAG, "Scheduled daily Wi-Fi catalog sync (24h, UNMETERED, batteryNotLow)")
    }

    companion object {
        private const val TAG = "CatalogSyncScheduler"
    }
}
