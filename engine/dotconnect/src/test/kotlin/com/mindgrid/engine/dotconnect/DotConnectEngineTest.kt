package com.mindgrid.engine.dotconnect

import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.LevelSpec
import com.mindgrid.engine.core.Seeds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DotConnectEngineTest {
    private val engine = DotConnectEngine()

    @Test
    fun thousandsOfPuzzlesHaveFullCoverageSolutions() {
        for (tier in Difficulty.entries) repeat(150) { i ->
            val p = engine.generate(LevelSpec("dot_connect", tier, Seeds.combine(71, tier.ordinal.toLong(), i.toLong()), progress = i / 150.0))
            assertTrue("$tier #$i verifies", engine.verify(p))
            assertTrue(p.colors in 3..16)
        }
    }

    @Test
    fun drawingPathsWithTheFingerModel() {
        val p = engine.generate(LevelSpec("dot_connect", Difficulty.NORMAL, 5))
        var s = DotRules.initialState(p)
        for ((k, sol) in p.solution.withIndex()) {
            s = DotRules.begin(p, s, sol[0])
            for (c in sol.drop(1)) s = DotRules.extend(p, s, c)
            s = DotRules.end(s)
            assertTrue(DotRules.isComplete(p, s.paths[k], k))
        }
        assertTrue(DotRules.isSolved(p, s))
        assertEquals(p.colors, s.moves) // one stroke per colour = perfect
        val restored = DotRules.decode(p, DotRules.encode(s))!!
        assertTrue(DotRules.isSolved(p, restored))
    }

    @Test
    fun pathsCannotCrossDotsAndCutOtherColours() {
        val p = engine.generate(LevelSpec("dot_connect", Difficulty.MEDIUM, 9))
        var s = DotRules.initialState(p)
        // Draw colour 0 completely, then route colour 1 through one of its cells (if adjacent).
        val sol0 = p.solution[0]
        s = DotRules.begin(p, s, sol0[0])
        for (c in sol0.drop(1)) s = DotRules.extend(p, s, c)
        s = DotRules.end(s)
        val sol1 = p.solution[1]
        s = DotRules.begin(p, s, sol1[0])
        val target = p.grid.n4[sol1[0]].firstOrNull { it in sol0 && p.dotColor[it] < 0 }
        if (target != null) {
            s = DotRules.extend(p, s, target)
            assertTrue(target in s.paths[1])
            assertFalse(target in s.paths[0])
            assertFalse(DotRules.isComplete(p, s.paths[0], 0))
        }
        // Entering a dot of another colour is refused.
        val foreignDot = p.grid.n4[s.paths[1].last()].firstOrNull { p.dotColor[it] >= 0 && p.dotColor[it] != 1 }
        if (foreignDot != null) assertEquals(s, DotRules.extend(p, s, foreignDot))
    }

    @Test
    fun fillBoardsRejectGaps() {
        val p = engine.generate(LevelSpec("dot_connect", Difficulty.HARD, 3))
        assertTrue(p.fillRequired)
        val shortcut = p.solution.toMutableList()
        // Removing a solution path leaves cells uncovered and the colour incomplete.
        shortcut[0] = intArrayOf(p.endpoints[0][0])
        assertFalse(DotRules.validate(p, shortcut))
    }

    @Test
    fun hintsFinishThePuzzle() {
        val p = engine.generate(LevelSpec("dot_connect", Difficulty.EXPERT, 13))
        var s = DotRules.initialState(p)
        var guard = 0
        while (!DotRules.isSolved(p, s) && guard++ < 40) s = DotRules.hint(p, s)!!.state
        assertTrue(DotRules.isSolved(p, s))
    }
}
