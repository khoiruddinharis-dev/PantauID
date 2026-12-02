package com.pantau.cctv.feature.player

import android.content.pm.ActivityInfo
import android.os.SystemClock
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pantau.cctv.MainActivity
import com.pantau.cctv.PantauApplication
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LivePlayerRedmiPadTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @After
    fun tearDown() {
        val app = composeRule.activity.application as PantauApplication
        app.appContainer.playerController.closeSession()
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    @Test
    fun liveMultiBitrateQualitySelectorPixelCopyAndSnapshotsTabWorkEndToEnd() {
        composeRule.waitUntil(8_000L) {
            composeRule.onAllNodesWithTag("chip_city_jakarta").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("chip_city_jakarta").performClick()
        composeRule.onNodeWithTag("search_camera_input").performTextInput("Big Buck Bunny")
        SystemClock.sleep(350L)
        composeRule.waitUntil(10_000L) {
            runCatching {
                composeRule.onNodeWithTag("monitor_grid")
                    .performScrollToNode(hasTestTag("camera_card_qa-mux-bbb"))
                composeRule.onAllNodesWithTag("camera_card_qa-mux-bbb").fetchSemanticsNodes().isNotEmpty()
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("camera_card_qa-mux-bbb").performClick()

        composeRule.waitUntil(8_000L) {
            composeRule.onAllNodesWithTag("player_screen").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("player_screen").assertIsDisplayed()
        val container = (composeRule.activity.application as PantauApplication).appContainer
        assertTrue(container.playerController.currentActiveInstanceCount() <= 1)

        // Wait for live Mux HLS tracks & first video dimensions to arrive
        composeRule.waitUntil(25_000L) {
            val nodes = composeRule.onAllNodesWithTag("player_detail_quality_line").fetchSemanticsNodes()
            val text = nodes.firstOrNull()?.config?.getOrElse(SemanticsProperties.Text) { emptyList() }
                ?.joinToString("") { it.text }.orEmpty()
            text.contains("p · Auto") || text.endsWith("p")
        }

        // Let SurfaceView render an active video frame before PixelCopy
        SystemClock.sleep(1_500L)

        ensurePlayerOverlayVisible()
        composeRule.onNodeWithTag("player_btn_quality").performClick()
        composeRule.onNodeWithTag("dialog_quality_selector").assertIsDisplayed()
        composeRule.onNodeWithText("Varian 720p tersedia", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Varian 1080p tersedia", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("quality_option_full_hd_1080").performClick()

        // Wait for active 1080p playback frame on SurfaceView after track switch
        composeRule.waitUntil(15_000L) {
            val s = container.playerController.state.value
            s.isPlaying && !s.isBuffering
        }
        SystemClock.sleep(1_500L)

        // Capture watermarked frame via PixelCopy into MediaStore Pictures/PantauID + Room
        ensurePlayerOverlayVisible()
        composeRule.onNodeWithTag("player_btn_snapshot").performClick()
        composeRule.waitUntil(8_000L) {
            composeRule.onAllNodesWithTag("player_status_banner").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Jepretan tersimpan di Pictures/PantauID")
            .assertIsDisplayed()

        // Close player -> ExoPlayer released -> verify snapshot rendered in Jepretan tab
        ensurePlayerOverlayVisible()
        composeRule.onNodeWithTag("player_btn_back").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("nav_tab_snapshots").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(0, container.playerController.currentActiveInstanceCount())

        composeRule.onNodeWithTag("nav_tab_snapshots").performClick()
        composeRule.onNodeWithTag("snapshots_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("snapshots_empty_card").assertDoesNotExist()
        assertTrue(
            composeRule.onAllNodesWithText("Big Buck Bunny", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        )
    }

    @Test
    fun playerSurvivesOrientationChangesWithoutCrashOrLeakedPlayerInstances() {
        composeRule.waitUntil(8_000L) {
            composeRule.onAllNodesWithTag("chip_city_jakarta").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("chip_city_jakarta").performClick()
        composeRule.onNodeWithTag("search_camera_input").performTextInput("Big Buck Bunny")
        SystemClock.sleep(350L)
        composeRule.waitUntil(10_000L) {
            runCatching {
                composeRule.onNodeWithTag("monitor_grid")
                    .performScrollToNode(hasTestTag("camera_card_qa-mux-bbb"))
                composeRule.onAllNodesWithTag("camera_card_qa-mux-bbb").fetchSemanticsNodes().isNotEmpty()
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("camera_card_qa-mux-bbb").performClick()
        composeRule.waitUntil(8_000L) {
            composeRule.onAllNodesWithTag("player_screen").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("player_screen").assertIsDisplayed()

        composeRule.activityRule.scenario.onActivity { activity ->
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        composeRule.waitUntil(8_000L) {
            composeRule.onAllNodesWithTag("player_layout_twopane").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.activityRule.scenario.onActivity { activity ->
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        composeRule.waitUntil(8_000L) {
            composeRule.onAllNodesWithTag("player_layout_stacked").fetchSemanticsNodes().isNotEmpty()
        }

        val container = (composeRule.activity.application as PantauApplication).appContainer
        assertEquals(1, container.playerController.currentActiveInstanceCount())

        ensurePlayerOverlayVisible()
        composeRule.onNodeWithTag("player_btn_back").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("monitor_grid").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(0, container.playerController.currentActiveInstanceCount())
    }

    private fun ensurePlayerOverlayVisible() {
        if (composeRule.onAllNodesWithTag("player_btn_back").fetchSemanticsNodes().isEmpty()) {
            composeRule.onNodeWithTag("player_video_stage").performClick()
            composeRule.waitUntil(3_000L) {
                composeRule.onAllNodesWithTag("player_btn_back").fetchSemanticsNodes().isNotEmpty()
            }
        }
    }
}
