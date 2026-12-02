package com.mindgrid.app

import android.app.Activity
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mindgrid.app.billing.Store
import com.mindgrid.app.ui.screens.SettingsScreen
import com.mindgrid.app.ui.theme.AccentTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The one-time Plus upgrade in Settings, with a fake Google Play store. */
@RunWith(AndroidJUnit4::class)
class PlusTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private class FakeStore(price: String?) : Store {
        override val price = MutableStateFlow(price)
        var purchasesStarted = 0
        override fun buy(activity: Activity) {
            purchasesStarted++
        }
        override fun refresh() = Unit
    }

    @Test
    fun upgradeShowsThePlayPriceAndUnlocksEveryThemeOnceOwned() {
        val store = FakeStore("₹199")
        val container = TestEnv.container(store)
        rule.setContent { TestHost(container) { SettingsScreen() } }
        rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("buy-plus")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("buy-plus").performScrollTo().assertTextEquals("Get Plus · ₹199").performClick()
        assertEquals(1, store.purchasesStarted)
        // Before buying, the exclusive themes are locked.
        assertTrue(rule.onAllNodes(hasText("Plus")).fetchSemanticsNodes().isNotEmpty())

        runBlocking { container.settings.setPlusOwned(true) }
        rule.waitUntil(10_000) { rule.onAllNodes(hasText("Plus is active")).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(rule.onAllNodes(hasTestTag("buy-plus")).fetchSemanticsNodes().isEmpty())
        // No theme shows a "Plus" or "Level" lock caption any more.
        assertTrue(rule.onAllNodes(hasText("Plus")).fetchSemanticsNodes().isEmpty())
        assertTrue(AccentTheme.entries.all { it.available(level = 1, plus = true) })
        assertFalse(AccentTheme.ROYAL.available(level = 99, plus = false))
    }

    @Test
    fun noUpgradeWithoutGooglePlay() {
        val container = TestEnv.container(FakeStore(price = null))
        rule.setContent { TestHost(container) { SettingsScreen() } }
        rule.waitForIdle()
        assertTrue(rule.onAllNodes(hasTestTag("buy-plus")).fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodes(hasText("Grid Gym Plus")).fetchSemanticsNodes().isEmpty())
        // Themes that can't be bought here aren't shown at all.
        assertTrue(rule.onAllNodes(hasText("Royal")).fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodes(hasText("Ocean")).fetchSemanticsNodes().isNotEmpty())
    }
}
