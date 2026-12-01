package com.mindgrid.engine.nonogram

import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.LevelSpec
import com.mindgrid.engine.core.Seeds
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NonogramEngineTest {
    private val engine = NonogramEngine()

    @Test
    fun everyTierHasAUniquePicture() {
        for (tier in Difficulty.entries) repeat(if (tier >= Difficulty.EXPERT) 4 else 10) { i ->
            val p = engine.generate(LevelSpec("nonogram", tier, Seeds.combine(131, tier.ordinal.toLong(), i.toLong())))
            assertTrue("$tier #$i verifies", engine.verify(p))
            if (tier <= Difficulty.EXPERT) assertTrue("$tier is line-solvable", p.lineSolvable)
        }
    }

    @Test
    fun lineSolverDeductions() {
        val u = NonogramLogic.UNKNOWN
        val f = NonogramLogic.FILLED
        val e = NonogramLogic.EMPTY
        // A 3-run in 5 cells always covers the middle cell.
        assertArrayEquals(intArrayOf(u, u, f, u, u), NonogramLogic.solveLine(intArrayOf(3), IntArray(5)))
        // 2,2 in 5 cells is fully determined.
        assertArrayEquals(intArrayOf(f, f, e, f, f), NonogramLogic.solveLine(intArrayOf(2, 2), IntArray(5)))
        // Empty clue empties the line; contradiction returns null.
        assertArrayEquals(intArrayOf(e, e, e), NonogramLogic.solveLine(IntArray(0), IntArray(3)))
        assertNull(NonogramLogic.solveLine(intArrayOf(4), intArrayOf(u, e, u, u, u, e)))
    }

    @Test
    fun paintingAndValidation() {
        val p = engine.generate(LevelSpec("nonogram", Difficulty.EASY, 4))
        var s = NonogramRules.initialState(p)
        s = NonogramRules.paint(p, s, p.solution.indices.filter { p.solution[it] }, NonogramLogic.FILLED)
        assertTrue(NonogramRules.isSolved(p, s))
        assertEquals(0, s.mistakes)
        val extra = p.solution.indices.first { !p.solution[it] }
        val wrong = NonogramRules.paint(p, s, listOf(extra), NonogramLogic.FILLED)
        assertEquals(1, wrong.mistakes)
        assertFalse(NonogramRules.isSolved(p, wrong))
        assertTrue(NonogramRules.decode(p, NonogramRules.encode(s))!!.cells.contentEquals(s.cells))
    }

    @Test
    fun hintsSolve() {
        val p = engine.generate(LevelSpec("nonogram", Difficulty.MASTER, 7))
        var s = NonogramRules.initialState(p)
        var guard = 0
        while (!NonogramRules.isSolved(p, s) && guard++ < 400) s = NonogramRules.hint(p, s)!!.state
        assertTrue(NonogramRules.isSolved(p, s))
    }
}
