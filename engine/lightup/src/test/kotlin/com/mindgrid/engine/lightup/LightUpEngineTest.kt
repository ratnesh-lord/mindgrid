package com.mindgrid.engine.lightup

import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.LevelSpec
import com.mindgrid.engine.core.Seeds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LightUpEngineTest {
    private val engine = LightUpEngine()

    @Test
    fun everyTierGeneratesUniquePuzzles() {
        for (tier in Difficulty.entries) {
            repeat(if (tier >= Difficulty.MASTER) 4 else 10) { i ->
                val p = engine.generate(LevelSpec("light_up", tier, Seeds.combine(41, tier.ordinal.toLong(), i.toLong()), progress = i / 10.0))
                assertTrue("$tier #$i verifies", engine.verify(p))
            }
        }
    }

    @Test
    fun rulesDetectClashesAndNumbers() {
        val p = engine.generate(LevelSpec("light_up", Difficulty.EASY, 3))
        var s = LightUpRules.initialState(p)
        for (i in p.solution.indices) if (p.solution[i]) s = LightUpRules.setBulb(p, s, i, true)
        assertTrue(LightUpRules.isSolved(p, s))
        // An extra bulb in a lit cell clashes with the bulb lighting it.
        val extra = (p.cells.indices).first { p.isWhite(it) && !p.solution[it] }
        val broken = LightUpRules.setBulb(p, s, extra, true)
        assertFalse(LightUpRules.isSolved(p, broken))
        assertTrue(LightUpRules.clashingBulbs(p, broken)[extra] || (0 until p.w * p.h).any { LightUpRules.numberStatus(p, broken, it) == 1 })
        val cycled = LightUpRules.cycle(p, LightUpRules.cycle(p, LightUpRules.initialState(p), extra), extra)
        assertTrue(cycled.marks[extra])
        assertFalse(cycled.bulbs[extra])
        val restored = LightUpRules.decode(p, LightUpRules.encode(s))!!
        assertTrue(restored.bulbs.contentEquals(s.bulbs))
    }

    @Test
    fun hintsReachTheSolution() {
        val p = engine.generate(LevelSpec("light_up", Difficulty.HARD, 8))
        var s = LightUpRules.initialState(p)
        val wrongCell = p.cells.indices.first { p.isWhite(it) && !p.solution[it] }
        s = LightUpRules.setBulb(p, s, wrongCell, true)
        var guard = 0
        while (!LightUpRules.isSolved(p, s) && guard++ < 300) s = LightUpRules.hint(p, s)!!.state
        assertTrue(LightUpRules.isSolved(p, s))
        assertEquals(0, LightUpRules.mistakes(s))
    }
}
