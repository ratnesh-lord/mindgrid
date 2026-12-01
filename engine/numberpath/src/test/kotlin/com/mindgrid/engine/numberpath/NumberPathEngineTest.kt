package com.mindgrid.engine.numberpath

import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.LevelSpec
import com.mindgrid.engine.core.Seeds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NumberPathEngineTest {
    private val engine = NumberPathEngine()

    @Test
    fun everyTierHasAValidPath() {
        for (tier in Difficulty.entries) repeat(20) { i ->
            val p = engine.generate(LevelSpec("number_path", tier, Seeds.combine(111, tier.ordinal.toLong(), i.toLong()), progress = i / 20.0))
            assertTrue("$tier #$i verifies", engine.verify(p))
            assertEquals(p.target, p.solution.sumOf { p.values[it] })
        }
    }

    @Test
    fun wrongSumsDoNotSolve() {
        val p = engine.generate(LevelSpec("number_path", Difficulty.EASY, 2))
        var s = SumPathRules.initialState(p)
        for (c in p.solution) s = SumPathRules.enter(p, s, c)
        assertTrue(SumPathRules.isSolved(p, s))
        assertEquals(0, s.mistakes)
        val wrong = SumPathRules.validate(p, p.solution.copyOf(p.solution.size - 1))
        assertFalse(wrong)
        assertTrue(SumPathRules.decode(p, SumPathRules.encode(s))!!.path.contentEquals(s.path))
    }

    @Test
    fun hintsLeadToTheGoal() {
        val p = engine.generate(LevelSpec("number_path", Difficulty.MASTER, 9))
        var s = SumPathRules.initialState(p)
        var guard = 0
        while (!SumPathRules.isSolved(p, s) && guard++ < 50) s = SumPathRules.hint(p, s)!!.state
        assertTrue(SumPathRules.isSolved(p, s))
    }
}
