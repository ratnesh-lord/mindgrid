package com.mindgrid.engine.oneline

import com.mindgrid.engine.core.Budget
import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.LevelSpec
import com.mindgrid.engine.core.Seeds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OneLineEngineTest {
    private val engine = OneLineEngine()

    @Test
    fun figuresAlwaysHaveAStroke() {
        for (tier in Difficulty.entries) repeat(100) { i ->
            val p = engine.generate(LevelSpec("one_line", tier, Seeds.combine(91, tier.ordinal.toLong(), i.toLong()), progress = i / 100.0))
            assertTrue("$tier #$i verifies", engine.verify(p))
            // Euler condition: at most two odd nodes for undirected figures.
            if (p.edges.none { it.directed }) assertTrue(p.oddNodes.size == 0 || p.oddNodes.size == 2)
        }
    }

    @Test
    fun tracingRules() {
        val p = engine.generate(LevelSpec("one_line", Difficulty.HARD, 3))
        var s = OneLineRules.initialState(p)
        for (node in p.solution) s = OneLineRules.moveTo(p, s, node)
        assertTrue(OneLineRules.isSolved(p, s))
        assertEquals(0, s.mistakes)
        val restored = OneLineRules.decode(p, OneLineRules.encode(s))!!
        assertTrue(OneLineRules.isSolved(p, restored))
    }

    @Test
    fun reusingALineIsRefused() {
        val p = engine.generate(LevelSpec("one_line", Difficulty.EASY, 6))
        val single = p.edges.first { it.times == 1 && !it.directed }
        var s = OneLineRules.moveTo(p, OneLineRules.initialState(p), single.a)
        s = OneLineRules.moveTo(p, s, single.b)
        assertEquals(2, s.trail.size)
        // Going back over the same line undoes it rather than reusing it.
        s = OneLineRules.moveTo(p, s, single.a)
        assertEquals(1, s.trail.size)
    }

    @Test
    fun hintsRecoverFromDeadEnds() {
        val p = engine.generate(LevelSpec("one_line", Difficulty.MASTER, 17))
        var s = OneLineRules.initialState(p)
        var guard = 0
        while (!OneLineRules.isSolved(p, s) && guard++ < 300) s = OneLineRules.hint(p, s)!!.state
        assertTrue(OneLineRules.isSolved(p, s))
        assertNotNull(OneLineRules.complete(p, p.solution.copyOf(1), Budget(1_000_000)))
        assertFalse(OneLineRules.validate(p, p.solution.copyOf(p.solution.size - 1)))
    }
}
