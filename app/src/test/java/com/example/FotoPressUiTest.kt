package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.example.ui.FotoPressScreen
import com.example.ui.theme.FotoPressTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FotoPressUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `verify no top mode header, target kb, watermark sliders, and settings tab`() {
        composeRule.setContent {
            FotoPressTheme {
                FotoPressScreen()
            }
        }
        composeRule.waitForIdle()

        // Verify top Satuan / Batch Folder header was removed
        assertTrue(composeRule.onAllNodesWithTag("mode_single").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("mode_batch").fetchSemanticsNodes().isEmpty())

        // Verify both photo and folder pickers are directly accessible
        composeRule.onNodeWithTag("pick_single_photo_button").assertIsDisplayed()
        composeRule.onNodeWithTag("pick_folder_button").assertIsDisplayed()

        // Verify compact workflow preset picker button opens dialog without stacking inline presets
        composeRule.onNodeWithTag("open_workflow_presets_button").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("workflow_preset_marketplace").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Target ≤ 300 KB").assertIsDisplayed()
        // Dismiss transient preset-applied snackbar so it doesn't intercept taps near the bottom edge
        composeRule.mainClock.advanceTimeBy(4500L)
        composeRule.waitForIdle()

        // Verify Target KB switch and enter 150 KB + skip already small switch
        composeRule.onNodeWithTag("target_kb_input").performScrollTo().performTextReplacement("150")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Target ≤ 150 KB").assertIsDisplayed()
        composeRule.onNodeWithTag("skip_already_small_switch").performScrollTo().assertIsDisplayed()

        // Verify longest edge controls on Compression tab
        composeRule.onNodeWithTag("longest_edge_slider").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("longest_edge_input").performScrollTo().assertIsDisplayed()

        // Switch to Watermark tab, enable watermark, verify live canvas, style presets button, 3 sub-tabs, auto-readable switch & 3x3 snap grid
        composeRule.onNodeWithTag("tab_watermark").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("watermark_enabled_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("watermark_live_canvas").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("wm_open_style_presets_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("wm_subtab_style").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("watermark_readable_auto_switch").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("wm_subtab_position").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("wm_grid_1_1").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("X 50% • Y 50%").assertIsDisplayed()

        // Verify date format selector chips were removed from Watermark
        assertTrue(composeRule.onAllNodesWithTag("wm_exif_format_classic_slash").fetchSemanticsNodes().isEmpty())

        // Switch to Settings tab, verify theme chips, preserve name badge, and conditional gallery folder field
        composeRule.onNodeWithTag("tab_settings").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("theme_chip_emerald_cyberpunk").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("preserve_original_name_badge").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("custom_folder_name_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("save_dest_custom_folder").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("custom_folder_name_input").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("pick_output_folder_button").performScrollTo().assertIsDisplayed()
        composeRule.waitForIdle()
    }
}
