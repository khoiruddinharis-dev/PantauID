package com.pantau.cctv.ui.shell

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pantau.cctv.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AdaptiveShellLaunchTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun mainActivityLaunchesAndDisplaysAdaptiveNavigationAndControls() {
        composeRule.onNodeWithTag("top_bar_brand").assertIsDisplayed()
        composeRule.onNodeWithTag("top_bar_capsule").assertIsDisplayed()
        composeRule.onNodeWithTag("pantau_title").assertIsDisplayed()
        composeRule.onNodeWithTag("live_clock").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_region_summary").assertIsDisplayed()
        composeRule.onNodeWithTag("density_pill_group").assertIsDisplayed()

        val screenWidthDp = composeRule.activity.resources.configuration.screenWidthDp
        if (screenWidthDp >= 840) {
            composeRule.onNodeWithTag("nav_rail").assertIsDisplayed()
            composeRule.onNodeWithTag("nav_bottom_bar").assertDoesNotExist()
        } else {
            composeRule.onNodeWithTag("nav_bottom_bar").assertIsDisplayed()
            composeRule.onNodeWithTag("nav_rail").assertDoesNotExist()
        }

        // Toggle grid layout density options and verify live metrics update
        composeRule.onNodeWithTag("density_option_compact").performClick()
        composeRule.onNodeWithTag("grid_metrics_label").assertTextContains("kolom", substring = true)

        composeRule.onNodeWithTag("density_option_comfortable").performClick()
        composeRule.onNodeWithTag("grid_metrics_label").assertTextContains("kolom", substring = true)

        composeRule.onNodeWithTag("density_option_auto").performClick()

        // Navigate across Beranda, Daftar, Lainnya and return cleanly to Monitor tab
        composeRule.onNodeWithTag("nav_tab_home").performClick()
        composeRule.onNodeWithTag("home_screen").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_tab_list").performClick()
        composeRule.onNodeWithTag("directory_list_screen").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_tab_more").performClick()
        composeRule.onNodeWithTag("tab_foundation_more").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_tab_monitor").performClick()
        composeRule.onNodeWithTag("pantau_title").assertIsDisplayed()
    }

    @Test
    fun topBarShortcutOpensAndClosesMapRouteScreen() {
        composeRule.onNodeWithTag("shortcut_route_map").performClick()
        composeRule.onNodeWithTag("map_route_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("map_route_btn_back").performClick()
        composeRule.onNodeWithTag("pantau_title").assertIsDisplayed()
    }
}
