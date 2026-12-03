package com.mindgrid.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mindgrid.app.game.CareerPlay
import com.mindgrid.app.ui.screens.GameScreen
import com.mindgrid.app.ui.screens.HomeScreen
import com.mindgrid.app.ui.screens.LibraryScreen
import com.mindgrid.app.ui.screens.ModeScreen
import com.mindgrid.app.ui.screens.SplashScreen
import com.mindgrid.app.ui.share.ShareCard
import com.mindgrid.app.ui.share.ShareCardRenderer
import com.mindgrid.app.ui.share.ShareColors
import com.mindgrid.app.ui.share.shareColors
import com.mindgrid.engine.catalog.GameCatalog
import java.io.File
import java.io.FileOutputStream
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the main screens and every game board on a phone-sized display and writes PNGs to
 * app/build/screenshots, which CI publishes for visual review.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h860dp-xxhdpi")
class ScreenshotTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val out = File(System.getProperty("user.dir"), "build/screenshots").apply { mkdirs() }

    private fun shoot(name: String, dark: Boolean = false, waitForBoard: Boolean = false, content: @Composable () -> Unit) {
        val container = TestEnv.container()
        rule.setContent {
            TestHost(container, dark = dark) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
            }
        }
        if (waitForBoard) rule.waitUntil(30_000) { rule.onAllNodes(hasTestTag("board")).fetchSemanticsNodes().isNotEmpty() }
        settle()
        val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        FileOutputStream(File(out, "$name.png")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Lets database flows (which emit on background threads) reach the UI before capturing. */
    private fun settle() {
        repeat(6) {
            rule.mainClock.advanceTimeBy(300)
            rule.waitForIdle()
            Thread.sleep(150)
        }
        rule.waitForIdle()
    }

    @Test
    fun mainScreens() {
        shoot("01_home") { HomeScreen() }
    }

    @Test
    fun libraryScreen() {
        shoot("02_library") { LibraryScreen() }
    }

    @Test
    fun modeScreen() {
        shoot("03_mode_zip") { ModeScreen("zip") }
    }

    @Test
    fun splashScreen() {
        shoot("00_splash", dark = true) { SplashScreen() }
    }

    @Test
    fun homeDark() {
        shoot("01_home_dark", dark = true) { HomeScreen() }
    }

    @Test
    fun everyBoard() {
        // One composition that switches between games (setContent may only be called once per test).
        // A mid-career level shows each game's typical mechanics; every fourth board uses the dark theme.
        val container = TestEnv.container()
        val index = mutableIntStateOf(0)
        var colors: ShareColors? = null
        fun level(modeId: String) = if (modeId == "game_2048") 3 else 45
        rule.setContent {
            val i = index.intValue
            val mode = GameCatalog.modes[i]
            TestHost(container, dark = i % 4 == 3) {
                colors = shareColors()
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    key(mode.id) { GameScreen(CareerPlay(mode.id, level(mode.id))) }
                }
            }
        }
        GameCatalog.modes.forEachIndexed { i, mode ->
            index.intValue = i
            rule.waitForIdle()
            rule.waitUntil(30_000) { rule.onAllNodes(hasTestTag("board")).fetchSemanticsNodes().isNotEmpty() }
            settle()
            val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
            FileOutputStream(File(out, "board_%02d_%s.png".format(i + 1, mode.id))).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }

            // The share picture for this board, with made-up results (every fifth one a loss).
            val spec = GameCatalog.careerSpec(mode.id, level(mode.id))
            val solved = i % 5 != 4
            val card = ShareCard(
                mode = mode.title,
                subtitle = "Level ${level(mode.id)} · ${spec.difficulty.label}",
                solved = solved,
                stars = if (solved) 3 - i % 3 else 0,
                headline = if (solved) "Solved in 2:41" else "Out of time",
                stats = if (solved) "37 moves  ·  1 hint  ·  0 mistakes" else "3:00  ·  52 moves  ·  2 hints  ·  3 mistakes",
                code = GameCatalog.shareCode(spec),
            )
            val board = rule.onNodeWithTag("board").captureToImage().asAndroidBitmap()
            val picture = ShareCardRenderer.render(rule.activity, card, colors!!, board, rule.activity.resources.displayMetrics.density)
            FileOutputStream(File(out, "share_%02d_%s.png".format(i + 1, mode.id))).use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
