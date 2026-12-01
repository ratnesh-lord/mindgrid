package com.mindgrid.engine.queens

import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.LevelSpec
import com.mindgrid.engine.core.Seeds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QueensEngineTest {
    private val engine = QueensEngine()

    @Test
    fun everyVariantAndTierVerifies() {
        for (variant in listOf("mixed", "classic", "open", "regions")) {
            for (tier in Difficulty.entries) {
                repeat(if (tier >= Difficulty.MASTER) 3 else 6) { i ->
                    val p = engine.generate(LevelSpec("n_queens", tier, Seeds.combine(51, tier.ordinal.toLong(), i.toLong(), variant.hashCode().toLong()), variant = variant, progress = i / 6.0))
                    assertTrue("$variant $tier #$i verifies", engine.verify(p))
                    if (variant == "regions") assertEquals(QueensVariant.REGIONS, p.variant)
                }
            }
        }
    }

    @Test
    fun classicValidationRejectsDiagonalAttacks() {
        val p = QueensGenerator.open(8, Difficulty.MEDIUM, com.mindgrid.engine.core.Rng(1))
        var s = QueensRules.initialState(p)
        s = QueensRules.toggleQueen(p, s, 0) // A1
        s = QueensRules.toggleQueen(p, s, 9) // B2: same diagonal
        assertEquals(1, s.mistakes)
        assertEquals(setOf(0, 9), QueensRules.conflicts(p, s))
        assertTrue(QueensRules.attacked(p, s)[63]) // H8 on the long diagonal
        assertFalse(QueensRules.isSolved(p, s))
    }

    @Test
    fun regionRulesForbidTouchingQueens() {
        val p = engine.generate(LevelSpec("n_queens", Difficulty.NORMAL, 3, variant = "regions"))
        val a = p.solution[0]
        var s = QueensRules.toggleQueen(p, QueensRules.initialState(p), a)
        val touching = p.n + (if (a % p.n > 0) a % p.n - 1 else 1)
        s = QueensRules.toggleQueen(p, s, touching)
        assertTrue(touching in QueensRules.conflicts(p, s))
    }

    @Test
    fun solutionPlacementSolvesAndHintsConverge() {
        for (variant in listOf("classic", "open", "regions")) {
            val p = engine.generate(LevelSpec("n_queens", Difficulty.HARD, 11, variant = variant))
            var s = QueensRules.initialState(p)
            var guard = 0
            while (!QueensRules.isSolved(p, s) && guard++ < 200) s = QueensRules.hint(p, s)!!.state
            assertTrue("$variant solved by hints", QueensRules.isSolved(p, s))
            val restored = QueensRules.decode(p, QueensRules.encode(s))!!
            assertEquals(s.queens, restored.queens)
        }
    }

    @Test
    fun explanationsReachTheUniqueSolution() {
        repeat(6) { i ->
            val p = engine.generate(LevelSpec("n_queens", Difficulty.MEDIUM, 100L + i, variant = "regions"))
            val e = QueensExplainer.explain(p)
            assertTrue(e.steps.isNotEmpty())
            if (e.complete) {
                val placed = e.steps.mapNotNull { it.place }.toSet()
                assertEquals(p.solutionCells(), placed + p.fixed)
            }
        }
    }
}
