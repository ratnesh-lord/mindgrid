package com.mindgrid.engine.pattern

import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.LevelSpec
import com.mindgrid.engine.core.Seeds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PatternLogicEngineTest {
    private val engine = PatternLogicEngine()

    @Test
    fun questionsHaveExactlyOneAnswer() {
        for (variant in listOf("matrix", "sequence", "mixed")) for (tier in Difficulty.entries) repeat(40) { i ->
            val p = engine.generate(LevelSpec("pattern_logic", tier, Seeds.combine(151, tier.ordinal.toLong(), i.toLong(), variant.length.toLong()), variant = variant))
            assertTrue("$variant $tier #$i verifies", engine.verify(p))
            if (variant != "mixed") assertEquals(variant, p.kind)
        }
    }

    @Test
    fun predictionsRecogniseRules() {
        // Rows are permutations of {0,1,2}: the last cell must be the missing value.
        assertEquals(setOf(1), PatternGenerator.predictions(intArrayOf(0, 1, 2, 1, 2, 0, 2, 0, 1), Attr.SHAPE))
        // Progressions along rows.
        assertEquals(setOf(3), PatternGenerator.predictions(intArrayOf(0, 1, 2, 1, 2, 3, 1, 2, 3), Attr.SHAPE))
        // Count arithmetic: items 1+1=2, 1+2=3, 2+2=4 (values are items - 1).
        assertEquals(setOf(3), PatternGenerator.predictions(intArrayOf(0, 0, 1, 0, 1, 2, 1, 1, 3), Attr.COUNT))
    }

    @Test
    fun choosingAndLives() {
        val p = engine.generate(LevelSpec("pattern_logic", Difficulty.HARD, 3, variant = "matrix"))
        var s = PatternRules.initialState(p)
        val wrong = (0 until p.optionCount).first { it != p.answer }
        s = PatternRules.choose(p, s, wrong)
        assertEquals(1, s.wrong.size)
        assertFalse(PatternRules.isSolved(p, s))
        val hinted = PatternRules.hint(p, s)!!.state
        assertEquals(1, hinted.eliminated.size)
        s = PatternRules.choose(p, hinted, p.answer)
        assertTrue(PatternRules.isSolved(p, s))
        val restored = PatternRules.decode(p, PatternRules.encode(s))!!
        assertEquals(s, restored)
    }
}
