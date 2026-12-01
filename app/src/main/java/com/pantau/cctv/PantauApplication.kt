package com.pantau.cctv

import android.app.Application
import com.pantau.cctv.di.AppContainer
import com.pantau.cctv.di.DefaultAppContainer

/**
 * Application entry point holding the shared [AppContainer] and starting power monitoring.
 */
class PantauApplication : Application() {
    lateinit var appContainer: AppContainer

    override fun onCreate() {
        super.onCreate()
        appContainer = DefaultAppContainer(this).also { container ->
            container.powerMonitor.start()
            container.settingsCoordinator.start()
        }
    }

    override fun onTerminate() {
        if (::appContainer.isInitialized) {
            appContainer.settingsCoordinator.shutdown()
            appContainer.playerController.closeSession()
            appContainer.thumbnailHarvester.shutdown()
            appContainer.powerMonitor.stop()
        }
        super.onTerminate()
    }
}
