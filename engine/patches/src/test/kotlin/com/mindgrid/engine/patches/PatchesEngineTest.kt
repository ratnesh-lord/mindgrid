package com.mindgrid.engine.patches

import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.LevelSpec
import com.mindgrid.engine.core.Seeds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PatchesEngineTest {
    private val engine = PatchesEngine()

    @Test
    fun everyTierGeneratesUniquePuzzles() {
        for (tier in Difficulty.entries) {
            repeat(if (tier >= Difficulty.MASTER) 5 else 12) { i ->
                val p = engine.generate(LevelSpec("patches", tier, Seeds.combine(31, tier.ordinal.toLong(), i.toLong()), progress = i / 12.0))
                assertTrue("$tier #$i verifies", engine.verify(p))
                assertEquals("one solution patch per clue", p.clues.size, p.solution.size)
            }
        }
    }

    @Test
    fun clueRulesMatchLinkedInFormat() {
        // A numberless clue always constrains the shape; an "any shape" clue always shows its size.
        repeat(20) { i ->
            val p = engine.generate(LevelSpec("patches", Difficulty.INSANE, i.toLong()))
            for (c in p.clues) {
                assertFalse(c.area == null && c.shape == PatchShape.ANY)
            }
        }
    }

    @Test
    fun drawingRules() {
        val p = engine.generate(LevelSpec("patches", Difficulty.BEGINNER, 7))
        var s = PatchesRules.initialState(p)
        for (rect in p.solution) s = PatchesRules.draw(p, s, rect.top * p.w + rect.left, rect.bottom * p.w + rect.right)
        assertTrue(PatchesRules.isSolved(p, s))
        // Drawing over existing patches replaces them.
        val replaced = PatchesRules.draw(p, s, 0, p.w * p.h - 1)
        assertEquals(1, replaced.patches.size)
        assertFalse(PatchesRules.isSolved(p, replaced))
        assertEquals(PatchStatus.MANY_CLUES, PatchesRules.status(p, replaced.patches[0]))
        val removed = PatchesRules.removeAt(p, replaced, 3)
        assertTrue(removed.patches.isEmpty())
        val restored = PatchesRules.decode(p, PatchesRules.encode(s))!!
        assertEquals(s.patches, restored.patches)
    }

    @Test
    fun hintsSolveThePuzzle() {
        val p = engine.generate(LevelSpec("patches", Difficulty.HARD, 12))
        var s = PatchesRules.initialState(p)
        s = PatchesRules.draw(p, s, 0, p.w + 1) // probably wrong patch; hints must clean it up
        var guard = 0
        while (!PatchesRules.isSolved(p, s) && guard++ < 200) s = PatchesRules.hint(p, s)!!.state
        assertTrue(PatchesRules.isSolved(p, s))
    }
}
