package com.mindgrid.engine.zip

import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.LevelSpec
import com.mindgrid.engine.core.Seeds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZipEngineTest {
    private val engine = ZipEngine()

    @Test
    fun everyTierAndVariantVerifies() {
        for (variant in listOf("mixed", "classic", "mandatory", "timed")) for (tier in Difficulty.entries) {
            repeat(if (tier >= Difficulty.MASTER) 3 else 6) { i ->
                val p = engine.generate(LevelSpec("zip", tier, Seeds.combine(61, tier.ordinal.toLong(), i.toLong(), variant.length.toLong()), variant = variant, progress = i / 6.0))
                assertTrue("$variant $tier #$i verifies", engine.verify(p))
                if (variant == "timed") assertTrue(p.timeLimitSeconds != null)
                if (variant == "mandatory") assertEquals(ZipCoverage.MANDATORY, p.coverage)
            }
        }
    }

    @Test
    fun dragFollowsTheRules() {
        val p = engine.generate(LevelSpec("zip", Difficulty.EASY, 4, variant = "classic"))
        var s = ZipRules.initialState(p)
        s = ZipRules.dragTo(p, s, p.solution[1]) // must start on 1
        assertEquals(0, s.path.size)
        for (c in p.solution) s = ZipRules.dragTo(p, s, c)
        assertTrue(ZipRules.isSolved(p, s))
        // Dragging back onto an earlier cell cuts the path there.
        val cut = ZipRules.dragTo(p, s, p.solution[3])
        assertEquals(4, cut.path.size)
        assertFalse(ZipRules.isSolved(p, cut))
        // Skipping a number is refused and counted as a mistake.
        val k2 = p.checkpoints[2]
        val start = ZipRules.dragTo(p, ZipRules.initialState(p), p.checkpoints[0])
        val nb = p.neighbours[p.checkpoints[0]].firstOrNull { p.numberAt[it] > 2 }
        if (nb != null) {
            val after = ZipRules.dragTo(p, start, nb)
            assertEquals(1, after.path.size)
            assertEquals(1, after.mistakes)
        }
        assertTrue(k2 >= 0)
        val restored = ZipRules.decode(p, ZipRules.encode(s))!!
        assertTrue(restored.path.contentEquals(s.path))
    }

    @Test
    fun wallsBlockMovement() {
        repeat(10) { i ->
            val p = engine.generate(LevelSpec("zip", Difficulty.HARD, 200L + i, variant = "classic"))
            for (e in p.walls) {
                val a = e / 4096
                val b = e % 4096
                assertFalse(p.canStep(a, b))
            }
        }
    }

    @Test
    fun hintsCompleteThePath() {
        val p = engine.generate(LevelSpec("zip", Difficulty.MEDIUM, 77, variant = "classic"))
        var s = ZipRules.initialState(p)
        var guard = 0
        while (!ZipRules.isSolved(p, s) && guard++ < 100) s = ZipRules.hint(p, s)!!.state
        assertTrue(ZipRules.isSolved(p, s))
    }
}
