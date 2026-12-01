package com.pantau.cctv.di

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.room.Room
import com.pantau.cctv.core.AndroidAppLogger
import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.DefaultDispatcherProvider
import com.pantau.cctv.core.DispatcherProvider
import com.pantau.cctv.core.power.AndroidDevicePowerMonitor
import com.pantau.cctv.core.power.DevicePowerGuard
import com.pantau.cctv.data.local.PantauDatabase
import com.pantau.cctv.data.remote.CameraCatalogParser
import com.pantau.cctv.data.remote.CameraHealthChecker
import com.pantau.cctv.data.repository.CatalogSyncRepository
import com.pantau.cctv.domain.repository.CameraRepository
import com.pantau.cctv.engine.thumbnail.SingleFrameExtractor
import com.pantau.cctv.engine.thumbnail.StaggeredSequentialHarvester
import com.pantau.cctv.engine.thumbnail.ThumbnailDiskCache
import com.pantau.cctv.ui.shell.AdaptiveShellViewModel
import java.io.File
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

/**
 * Lightweight manual dependency container for PantauID.
 */
interface AppContainer {
    val dispatcherProvider: DispatcherProvider
    val logger: AppLogger
    val okHttpClient: OkHttpClient
    val database: PantauDatabase
    val cameraRepository: CameraRepository
    val devicePowerGuard: DevicePowerGuard
    val powerMonitor: AndroidDevicePowerMonitor
    val thumbnailDiskCache: ThumbnailDiskCache
    val thumbnailHarvester: StaggeredSequentialHarvester
}

/**
 * Default production dependency graph bound to [PantauApplication].
 */
class DefaultAppContainer(
    context: Context,
    override val dispatcherProvider: DispatcherProvider = DefaultDispatcherProvider(),
    override val logger: AppLogger = AndroidAppLogger()
) : AppContainer {

    private val appContext = context.applicationContext

    override val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    override val database: PantauDatabase by lazy {
        Room.databaseBuilder(
            appContext,
            PantauDatabase::class.java,
            PantauDatabase.DATABASE_NAME
        ).build()
    }

    private val catalogParser by lazy {
        CameraCatalogParser(logger = logger)
    }

    private val healthChecker by lazy {
        CameraHealthChecker(
            okHttpClient = okHttpClient,
            dispatcherProvider = dispatcherProvider,
            logger = logger
        )
    }

    override val cameraRepository: CameraRepository by lazy {
        CatalogSyncRepository(
            cameraDao = database.cameraDao(),
            catalogParser = catalogParser,
            healthChecker = healthChecker,
            okHttpClient = okHttpClient,
            seedJsonProvider = {
                appContext.assets.open("catalog_seed.json")
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
            },
            dispatcherProvider = dispatcherProvider,
            logger = logger
        )
    }

    override val devicePowerGuard: DevicePowerGuard by lazy {
        DevicePowerGuard(logger = logger)
    }

    override val powerMonitor: AndroidDevicePowerMonitor by lazy {
        AndroidDevicePowerMonitor(
            context = appContext,
            powerGuard = devicePowerGuard,
            logger = logger
        )
    }

    override val thumbnailDiskCache: ThumbnailDiskCache by lazy {
        ThumbnailDiskCache(
            baseCacheDir = appContext.cacheDir,
            logger = logger
        )
    }

    private val frameExtractor by lazy {
        SingleFrameExtractor(
            okHttpClient = okHttpClient,
            tempDir = File(appContext.cacheDir, "hls_temp"),
            dispatcherProvider = dispatcherProvider,
            logger = logger
        )
    }

    override val thumbnailHarvester: StaggeredSequentialHarvester by lazy {
        StaggeredSequentialHarvester(
            diskCache = thumbnailDiskCache,
            frameExtractor = frameExtractor,
            powerGuard = devicePowerGuard,
            dispatcherProvider = dispatcherProvider,
            logger = logger
        )
    }
}

/**
 * ViewModel factory wired through [AppContainer] for deterministic testability.
 */
class PantauViewModelFactory(
    private val container: AppContainer
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(AdaptiveShellViewModel::class.java) -> {
                AdaptiveShellViewModel(
                    dispatcherProvider = container.dispatcherProvider,
                    logger = container.logger,
                    cameraRepository = container.cameraRepository
                ) as T
            }
            modelClass.isAssignableFrom(com.pantau.cctv.ui.dashboard.DashboardViewModel::class.java) -> {
                com.pantau.cctv.ui.dashboard.DashboardViewModel(
                    cameraRepository = container.cameraRepository,
                    harvester = container.thumbnailHarvester,
                    powerGuard = container.devicePowerGuard,
                    dispatcherProvider = container.dispatcherProvider,
                    logger = container.logger
                ) as T
            }
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
