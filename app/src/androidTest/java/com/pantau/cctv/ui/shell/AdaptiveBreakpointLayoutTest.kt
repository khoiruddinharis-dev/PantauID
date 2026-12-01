package com.pantau.cctv.ui.shell

import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pantau.cctv.core.AndroidAppLogger
import com.pantau.cctv.core.DefaultDispatcherProvider
import com.pantau.cctv.ui.theme.PantauTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AdaptiveBreakpointLayoutTest {

    @get:Rule
    val composeRule = createComposeRule()

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    @Test
    fun mediumPortraitWidthShowsFloatingBottomNavBar() {
        val viewModel = AdaptiveShellViewModel(
            dispatcherProvider = DefaultDispatcherProvider(),
            logger = AndroidAppLogger()
        )
        val portraitWindowSize = WindowSizeClass.calculateFromSize(DpSize(768.dp, 1200.dp))

        composeRule.setContent {
            PantauTheme {
                PantauApp(
                    windowSizeClass = portraitWindowSize,
                    viewModel = viewModel
                )
            }
        }

        composeRule.onNodeWithTag("nav_bottom_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_rail").assertDoesNotExist()
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    @Test
    fun expandedLandscapeWidthShowsNavigationRail() {
        val viewModel = AdaptiveShellViewModel(
            dispatcherProvider = DefaultDispatcherProvider(),
            logger = AndroidAppLogger()
        )
        val landscapeWindowSize = WindowSizeClass.calculateFromSize(DpSize(1280.dp, 800.dp))

        composeRule.setContent {
            PantauTheme {
                PantauApp(
                    windowSizeClass = landscapeWindowSize,
                    viewModel = viewModel
                )
            }
        }

        composeRule.onNodeWithTag("nav_rail").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_bottom_bar").assertDoesNotExist()
    }
}
