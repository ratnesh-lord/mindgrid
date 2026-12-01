package com.mindgrid.engine.colorsort

import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.LevelSpec
import com.mindgrid.engine.core.Seeds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorSortEngineTest {
    private val engine = ColorSortEngine()

    @Test
    fun everyRackIsSolvable() {
        for (tier in Difficulty.entries) repeat(if (tier >= Difficulty.MASTER) 6 else 15) { i ->
            val p = engine.generate(LevelSpec("color_sort", tier, Seeds.combine(141, tier.ordinal.toLong(), i.toLong())))
            assertTrue("$tier #$i verifies", engine.verify(p))
        }
    }

    @Test
    fun pourRules() {
        val p = SortPuzzle(listOf(intArrayOf(0, 1, 1), intArrayOf(1), IntArray(0), intArrayOf(0, 0, 2, 2)), 4, 3, emptyList(), Difficulty.EASY, 1)
        var s = SortRules.initialState(p)
        // The whole top run (two 1s) moves onto the matching 1.
        s = SortRules.pour(p, s, 0, 1)
        assertEquals(listOf(1, 1, 1), s.tubes[1].toList())
        assertEquals(listOf(0), s.tubes[0].toList())
        // Pouring onto a different colour is refused.
        val refused = SortRules.pour(p, s, 3, 1)
        assertEquals(1, refused.invalid)
        val restored = SortRules.decode(p, SortRules.encode(s))!!
        assertEquals(s.tubes.map { it.toList() }, restored.tubes.map { it.toList() })
    }

    @Test
    fun hintsSolveARack() {
        val p = engine.generate(LevelSpec("color_sort", Difficulty.HARD, 5))
        var s = SortRules.initialState(p)
        var guard = 0
        while (!SortRules.isSolved(p, s) && guard++ < 300) s = SortRules.hint(p, s)!!.state
        assertTrue(SortRules.isSolved(p, s))
    }
}
