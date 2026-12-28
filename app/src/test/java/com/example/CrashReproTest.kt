package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = RootSmbApp::class)
class CrashReproTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun launchesAndNavigatesAllTabsWithoutCrash() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("grant_root_button").assertIsDisplayed()

        // Tap grant root button
        composeTestRule.onNodeWithTag("grant_root_button").performClick()
        composeTestRule.waitForIdle()

        // Switch to Config tab
        composeTestRule.onNodeWithTag("nav_config").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("config_smb_user").assertIsDisplayed()

        // Switch to Editor tab
        composeTestRule.onNodeWithTag("nav_editor").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("script_code_editor").assertIsDisplayed()

        // Switch to Console tab
        composeTestRule.onNodeWithTag("nav_console").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("console_command_input").assertIsDisplayed()
    }
}
