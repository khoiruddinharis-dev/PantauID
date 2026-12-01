package com.pantau.cctv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import com.pantau.cctv.di.PantauViewModelFactory
import com.pantau.cctv.ui.dashboard.DashboardViewModel
import com.pantau.cctv.ui.shell.PantauApp
import com.pantau.cctv.ui.theme.PantauTheme

/**
 * Single Activity entry point computing [WindowSizeClass] for adaptive tablet/phone layouts.
 */
class MainActivity : ComponentActivity() {

    private val dashboardViewModel: DashboardViewModel by viewModels {
        val app = application as PantauApplication
        PantauViewModelFactory(app.appContainer)
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            PantauTheme {
                PantauApp(
                    windowSizeClass = windowSizeClass,
                    viewModel = dashboardViewModel
                )
            }
        }
    }
}
