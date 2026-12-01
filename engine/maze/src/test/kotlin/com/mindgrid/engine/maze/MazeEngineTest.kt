package com.mindgrid.engine.maze

import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.LevelSpec
import com.mindgrid.engine.core.Seeds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MazeEngineTest {
    private val engine = MazeEngine()

    @Test
    fun mazesAreSolvableAtEveryTier() {
        for (tier in Difficulty.entries) repeat(60) { i ->
            val p = engine.generate(LevelSpec("maze", tier, Seeds.combine(101, tier.ordinal.toLong(), i.toLong())))
            assertTrue("$tier #$i verifies", engine.verify(p))
        }
    }

    @Test
    fun doorsNeedTheirKey() {
        val p = (0 until 50).map { engine.generate(LevelSpec("maze", Difficulty.EXPERT, it.toLong())) }.first { it.doors.isNotEmpty() }
        val (edge, color) = p.doors.entries.first()
        val a = edge / 4096
        val b = edge % 4096
        val noKey = MazeState(intArrayOf(p.start, a), keyMask = 0)
        assertFalse(MazeRules.canMove(p, noKey, b))
        val withKey = noKey.copy(keyMask = 1 shl color)
        assertTrue(MazeRules.canMove(p, withKey, b))
    }

    @Test
    fun walkingAndRetracting() {
        val p = engine.generate(LevelSpec("maze", Difficulty.EASY, 2))
        var s = MazeRules.initialState(p)
        val first = p.solution[0]
        s = MazeRules.step(p, s, first)
        assertEquals(2, s.trail.size)
        s = MazeRules.step(p, s, p.start)
        assertEquals(1, s.trail.size)
        val wall = p.grid.n4[p.start].firstOrNull { !p.open(p.start, it) }
        if (wall != null) assertEquals(1, MazeRules.step(p, s, wall).bumps)
        var guard = 0
        while (!MazeRules.isSolved(p, s) && guard++ < 200) s = MazeRules.hint(p, s)!!.state
        assertTrue(MazeRules.isSolved(p, s))
        assertTrue(MazeRules.decode(p, MazeRules.encode(s))!!.trail.contentEquals(s.trail))
    }
}
