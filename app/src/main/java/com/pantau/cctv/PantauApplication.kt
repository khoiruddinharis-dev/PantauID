package com.pantau.cctv

import android.app.Application
import com.pantau.cctv.di.AppContainer
import com.pantau.cctv.di.DefaultAppContainer

/**
 * Application entry point holding the shared [AppContainer].
 */
class PantauApplication : Application() {
    lateinit var appContainer: AppContainer

    override fun onCreate() {
        super.onCreate()
        appContainer = DefaultAppContainer(this)
    }
}
