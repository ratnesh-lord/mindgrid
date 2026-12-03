package com.mindgrid.app

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.core.content.IntentCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mindgrid.app.game.CareerPlay
import com.mindgrid.app.ui.screens.GameScreen
import com.mindgrid.app.ui.share.ShareCardRenderer
import com.mindgrid.engine.catalog.GameCatalog
import com.mindgrid.engine.dotconnect.DotPuzzle
import com.mindgrid.engine.numbertrail.TrailPuzzle
import com.mindgrid.engine.queens.QueensPuzzle
import com.mindgrid.engine.sudoku.SudokuPuzzle
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

/**
 * Drives real boards with touch input: drags along paths, taps cells and keypad buttons, and checks that
 * each puzzle reaches the completion screen.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class TouchInteractionTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun open(modeId: String, level: Int): Any {
        val container = TestEnv.container()
        rule.setContent { TestHost(container) { GameScreen(CareerPlay(modeId, level)) } }
        rule.waitUntil(30_000) { rule.onAllNodes(hasTestTag("board")).fetchSemanticsNodes().isNotEmpty() }
        // A fresh database has seen no puzzles, so the session shows exactly the career puzzle.
        return GameCatalog.generate(GameCatalog.careerSpec(modeId, level)).puzzle
    }

    @Test
    fun hintsAreLimitedToTwoPerPuzzle() {
        open("mini_sudoku", 1)
        rule.onNodeWithContentDescription("Hint 2").performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Hint 1").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Hint 1").performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Hint 0").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Hint 0").assertIsNotEnabled()
    }

    private fun awaitWin() {
        rule.waitUntil(15_000) {
            rule.onAllNodes(hasText("Next level")).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun dotConnectIsSolvedByDragging() {
        solveDotConnect()
        awaitWin()
    }

    @Test
    fun resultsCardCanBePutAsideToReviewTheBoard() {
        solveDotConnect()
        awaitWin()
        // The card scrolls on small screens.
        rule.onNodeWithTag("view-board").performScrollTo().performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("review-next")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("board").assertIsDisplayed()
        rule.onNodeWithTag("review-next").assertTextEquals("Next level")
        rule.onNodeWithTag("review-back").assertIsDisplayed()
        // The results come back on request.
        rule.onNodeWithTag("review-results").performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("view-board")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun shareSendsAPictureOfTheFinishedBoard() {
        solveDotConnect()
        awaitWin()
        // Robolectric draws the window only when asked to; draw it once so the board's drawing is recorded.
        rule.onRoot().captureToImage()
        rule.onNodeWithTag("share-result").performScrollTo().performClick()
        var started: Intent? = null
        rule.waitUntil(20_000) {
            started = shadowOf(rule.activity).nextStartedActivity
            started != null
        }
        val chooser = started!!
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val send = IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java)!!
        // The text carries the code so it can be copied; the picture shows the board, result and code.
        val code = GameCatalog.shareCode(GameCatalog.careerSpec("dot_connect", 1))
        assertTrue(send.getStringExtra(Intent.EXTRA_TEXT)!!.contains(code))
        // Robolectric may not be able to snapshot the board's graphics layer; the emulator test checks the
        // picture on real Android. The app's log line in the test output says why it's missing here.
        assumeTrue("no board picture under Robolectric", send.type == "image/png")
        val uri = IntentCompat.getParcelableExtra(send, Intent.EXTRA_STREAM, Uri::class.java)!!
        assertEquals("${rule.activity.packageName}.fileprovider", uri.authority)
        val file = File(File(rule.activity.cacheDir, "shared"), uri.lastPathSegment!!)
        val picture = BitmapFactory.decodeFile(file.path)
        assertEquals(ShareCardRenderer.WIDTH, picture.width)
        assertTrue(picture.height > picture.width)
        // Kept with the screenshots for a visual check.
        val out = File(System.getProperty("user.dir"), "build/screenshots").apply { mkdirs() }
        file.copyTo(File(out, "share_flow_dot_connect.png"), overwrite = true)
    }

    private fun solveDotConnect() {
        val p = open("dot_connect", 1) as DotPuzzle
        for (path in p.solution) {
            rule.onNodeWithTag("board").performTouchInput {
                val cw = width / p.w.toFloat()
                val ch = height / p.h.toFloat()
                fun center(c: Int) = Offset((c % p.w) * cw + cw / 2, (c / p.w) * ch + ch / 2)
                down(center(path[0]))
                for (cell in path.drop(1)) {
                    moveTo(center(cell))
                }
                up()
            }
            rule.waitForIdle()
        }
    }

    @Test
    fun numberTrailIsSolvedWithDiagonalDrags() {
        val p = open("number_trail", 1) as TrailPuzzle
        rule.onNodeWithTag("board").performTouchInput {
            val cw = width / p.size.toFloat()
            fun center(c: Int) = Offset((c % p.size) * cw + cw / 2, (c / p.size) * cw + cw / 2)
            down(center(p.trail[0]))
            for (cell in p.trail.drop(1)) moveTo(center(cell))
            up()
        }
        awaitWin()
    }

    @Test
    fun queensAreSolvedByTapping() {
        val p = open("n_queens", 2) as QueensPuzzle
        val cells = p.solutionCells() - p.fixed
        for (cell in cells) {
            rule.onNodeWithTag("board").performTouchInput {
                val cw = width / p.n.toFloat()
                click(Offset((cell % p.n) * cw + cw / 2, (cell / p.n) * cw + cw / 2))
                if (p.variant == com.mindgrid.engine.queens.QueensVariant.REGIONS) {
                    advanceEventTime(400)
                    click(Offset((cell % p.n) * cw + cw / 2, (cell / p.n) * cw + cw / 2))
                }
            }
            rule.waitForIdle()
        }
        awaitWin()
    }

    @Test
    fun miniSudokuIsSolvedWithTheKeypad() {
        val p = open("mini_sudoku", 1) as SudokuPuzzle
        val n = p.layout.size
        for (cell in 0 until n * n) {
            if (p.givens[cell] != 0) continue
            rule.onNodeWithTag("board").performTouchInput {
                val cw = width / n.toFloat()
                click(Offset((cell % n) * cw + cw / 2, (cell / n) * cw + cw / 2))
            }
            rule.onNodeWithTag("digit-${p.solution[cell]}").performClick()
            rule.waitForIdle()
        }
        awaitWin()
    }
}
