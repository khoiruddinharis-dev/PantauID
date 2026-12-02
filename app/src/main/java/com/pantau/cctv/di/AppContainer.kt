package com.pantau.cctv.di

import android.content.Context
import androidx.compose.ui.graphics.ImageBitmap
import androidx.media3.ui.PlayerView
import androidx.room.Room
import kotlinx.coroutines.flow.StateFlow
import com.pantau.cctv.core.AndroidAppLogger
import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.DefaultDispatcherProvider
import com.pantau.cctv.core.DispatcherProvider
import com.pantau.cctv.core.location.DataStoreManualCityPreferences
import com.pantau.cctv.core.location.FusedLocationCoordinateFetcher
import com.pantau.cctv.core.location.LocationRegionProvider
import com.pantau.cctv.core.power.AndroidDevicePowerMonitor
import com.pantau.cctv.core.power.DevicePowerGuard
import com.pantau.cctv.core.sync.CatalogSyncScheduler
import com.pantau.cctv.core.sync.WorkManagerCatalogSyncScheduler
import com.pantau.cctv.data.local.PantauDatabase
import com.pantau.cctv.data.local.PantauDatabaseMigrations
import com.pantau.cctv.data.remote.CameraCatalogParser
import com.pantau.cctv.data.remote.CameraHealthChecker
import com.pantau.cctv.data.repository.CatalogSyncRepository
import com.pantau.cctv.data.repository.DataStoreAppSettingsRepository
import com.pantau.cctv.data.repository.SharedPrefsCatalogSeedSignatureStore
import com.pantau.cctv.domain.repository.CameraRepository
import com.pantau.cctv.domain.settings.AppSettingsRepository
import com.pantau.cctv.engine.player.SingleActivePlayerController
import com.pantau.cctv.engine.thumbnail.SingleFrameExtractor
import com.pantau.cctv.engine.thumbnail.StaggeredSequentialHarvester
import com.pantau.cctv.engine.thumbnail.ThumbnailDiskCache
import com.pantau.cctv.feature.maproute.OsmRoutingRepository
import com.pantau.cctv.feature.maproute.RoutingRepository
import com.pantau.cctv.feature.player.PlayerSurfaceHost
import com.pantau.cctv.feature.settings.SettingsRuntimeCoordinator
import com.pantau.cctv.feature.snapshots.ActiveFrameSnapshotCapturer
import com.pantau.cctv.feature.snapshots.MediaStoreImageStorage
import com.pantau.cctv.feature.snapshots.RoomMediaStoreSnapshotRepository
import com.pantau.cctv.feature.snapshots.SnapshotCaptureEngine
import com.pantau.cctv.feature.snapshots.SnapshotRepository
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
    val healthChecker: CameraHealthChecker
    val cameraRepository: CameraRepository
    val appSettingsRepository: AppSettingsRepository
    val catalogSyncScheduler: CatalogSyncScheduler
    val settingsCoordinator: SettingsRuntimeCoordinator
    val devicePowerGuard: DevicePowerGuard
    val powerMonitor: AndroidDevicePowerMonitor
    val thumbnailDiskCache: ThumbnailDiskCache
    val thumbnailHarvester: StaggeredSequentialHarvester
    val playerController: SingleActivePlayerController
    val playerSurfaceHost: PlayerSurfaceHost
    val snapshotRepository: SnapshotRepository
    val snapshotCapturer: ActiveFrameSnapshotCapturer
    val locationRegionProvider: LocationRegionProvider
    val routingRepository: RoutingRepository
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
        )
            .addMigrations(PantauDatabaseMigrations.MIGRATION_1_2)
            .build()
    }

    private val catalogParser by lazy {
        CameraCatalogParser(logger = logger)
    }

    override val healthChecker: CameraHealthChecker by lazy {
        CameraHealthChecker(
            okHttpClient = okHttpClient,
            dispatcherProvider = dispatcherProvider,
            logger = logger
        )
    }

    override val appSettingsRepository: AppSettingsRepository by lazy {
        DataStoreAppSettingsRepository(appContext)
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
            logger = logger,
            seedSignatureStore = SharedPrefsCatalogSeedSignatureStore(appContext)
        )
    }

    override val devicePowerGuard: DevicePowerGuard by lazy {
        DevicePowerGuard(logger = logger)
    }

    override val catalogSyncScheduler: CatalogSyncScheduler by lazy {
        WorkManagerCatalogSyncScheduler(
            context = appContext,
            logger = logger
        )
    }

    override val settingsCoordinator: SettingsRuntimeCoordinator by lazy {
        SettingsRuntimeCoordinator(
            settingsRepository = appSettingsRepository,
            powerGuard = devicePowerGuard,
            thumbnailDiskCache = thumbnailDiskCache,
            thumbnailHarvester = thumbnailHarvester,
            dispatcherProvider = dispatcherProvider,
            catalogSyncScheduler = catalogSyncScheduler
        )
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

    override val playerController: SingleActivePlayerController by lazy {
        SingleActivePlayerController(
            context = appContext,
            baseOkHttpClient = okHttpClient,
            harvester = thumbnailHarvester,
            dispatcherProvider = dispatcherProvider,
            logger = logger
        )
    }

    override val playerSurfaceHost: PlayerSurfaceHost by lazy {
        object : PlayerSurfaceHost {
            override val stillFrame: StateFlow<ImageBitmap?> get() = playerController.stillImageFrame
            override fun bindView(playerView: PlayerView) = playerController.bindPlayerView(playerView)
            override fun unbindView(playerView: PlayerView) = playerController.unbindPlayerView(playerView)
        }
    }

    override val snapshotRepository: SnapshotRepository by lazy {
        RoomMediaStoreSnapshotRepository(
            snapshotRecordDao = database.snapshotRecordDao(),
            imageStorage = MediaStoreImageStorage(
                contentResolver = appContext.contentResolver,
                dispatcherProvider = dispatcherProvider,
                logger = logger
            ),
            dispatcherProvider = dispatcherProvider,
            logger = logger
        )
    }

    override val snapshotCapturer: ActiveFrameSnapshotCapturer by lazy {
        SnapshotCaptureEngine(
            playerController = playerController,
            snapshotRepository = snapshotRepository,
            dispatcherProvider = dispatcherProvider,
            logger = logger
        )
    }

    override val locationRegionProvider: LocationRegionProvider by lazy {
        LocationRegionProvider(
            coordinateFetcher = FusedLocationCoordinateFetcher(
                context = appContext,
                dispatcherProvider = dispatcherProvider,
                logger = logger
            ),
            manualCityPreferences = DataStoreManualCityPreferences(appContext),
            dispatcherProvider = dispatcherProvider,
            logger = logger
        )
    }

    override val routingRepository: RoutingRepository by lazy {
        OsmRoutingRepository(
            okHttpClient = okHttpClient,
            savedRouteDao = database.savedRouteDao(),
            dispatcherProvider = dispatcherProvider,
            logger = logger
        )
    }
}
