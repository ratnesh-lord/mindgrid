package com.mindgrid.app

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Launches the real activity and walks through the main navigation flow. */
@RunWith(AndroidJUnit4::class)
class NavigationTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun waitFor(text: String, timeout: Long = 20_000) =
        rule.waitUntil(timeout) { rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun splashHomeLibraryModeGameAndBack() {
        // Splash hands over to the home dashboard.
        waitFor("Today's challenge")
        rule.onNodeWithText("See all").performScrollTo().performClick()
        waitFor("16 games · endless levels")
        rule.onNodeWithText("Waypoints").performClick()
        waitFor("Play level 1")
        rule.onNodeWithText("Play level 1").performClick()
        rule.waitUntil(30_000) { rule.onAllNodes(hasTestTag("board")).fetchSemanticsNodes().isNotEmpty() }
        // First time in a mode the tutorial opens.
        waitFor("Let's play")
        rule.onNodeWithText("Let's play").performClick()
        rule.waitForIdle()
        // System back returns to the mode screen.
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        waitFor("Career")
    }
}
