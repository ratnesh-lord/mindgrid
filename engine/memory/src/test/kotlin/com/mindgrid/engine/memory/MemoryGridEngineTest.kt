package com.mindgrid.engine.memory

import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.LevelSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryGridEngineTest {
    private val engine = MemoryGridEngine()

    @Test
    fun patternsAreValidAndGrow() {
        var last = 0
        for (tier in Difficulty.entries) {
            val sizes = (0 until 30).map { engine.generate(LevelSpec("memory_grid", tier, it.toLong(), variant = "pattern")) }
            sizes.forEach { assertTrue(engine.verify(it)) }
            val avg = sizes.sumOf { it.pattern.size } / sizes.size
            assertTrue("pattern length grows with tier", avg >= last)
            last = avg
        }
    }

    @Test
    fun orderedRecallRequiresOrder() {
        val p = engine.generate(LevelSpec("memory_grid", Difficulty.HARD, 3, variant = "sequence"))
        var s = MemoryRules.startRecall(MemoryRules.initialState(p))
        s = MemoryRules.tap(p, s, p.pattern[1])
        assertEquals(1, s.wrong.size)
        for (c in p.pattern) s = MemoryRules.tap(p, s, c)
        assertTrue(MemoryRules.isSolved(p, s))
    }

    @Test
    fun livesRunOut() {
        val p = engine.generate(LevelSpec("memory_grid", Difficulty.NORMAL, 4, variant = "pattern"))
        var s = MemoryRules.startRecall(MemoryRules.initialState(p))
        val misses = (0 until p.size * p.size).filter { it !in p.pattern }
        for (c in misses.take(p.lives)) s = MemoryRules.tap(p, s, c)
        assertTrue(MemoryRules.isFailed(p, s))
        assertFalse(MemoryRules.isSolved(p, s))
        // Taps before the pattern hides are ignored.
        val fresh = MemoryRules.initialState(p)
        assertTrue(fresh === MemoryRules.tap(p, fresh, p.pattern[0]))
    }
}
