package com.mindgrid.engine.numbertrail

import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.LevelSpec
import com.mindgrid.engine.core.Seeds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NumberTrailEngineTest {
    private val engine = NumberTrailEngine()

    @Test
    fun everyVariationGeneratesSolvableBoards() {
        for (v in engine.variants.map { it.id }) for (tier in Difficulty.entries) {
            if (v != "mixed" && engine.variants.first { it.id == v }.minTier > tier) continue
            repeat(8) { i ->
                val p = engine.generate(LevelSpec("number_trail", tier, Seeds.combine(81, tier.ordinal.toLong(), i.toLong(), v.length.toLong()), variant = v, progress = i / 8.0))
                assertTrue("$v $tier #$i verifies", engine.verify(p))
                if (v != "mixed") assertEquals(v, p.variant)
            }
        }
    }

    @Test
    fun sequenceValidationRejectsOutOfOrderSteps() {
        val p = engine.generate(LevelSpec("number_trail", Difficulty.NORMAL, 3, variant = "asc"))
        var s = TrailRules.initialState(p)
        s = TrailRules.enter(p, s, p.trail[0])
        val wrong = p.grid.n8[p.trail[0]].firstOrNull { it != p.trail[1] }
        if (wrong != null) {
            val after = TrailRules.enter(p, s, wrong)
            assertEquals(1, after.trail.size)
            assertEquals(1, after.mistakes)
        }
        for (c in p.trail.drop(1)) s = TrailRules.enter(p, s, c)
        assertTrue(TrailRules.isSolved(p, s))
        // Backtracking pops the last cell.
        val back = TrailRules.enter(p, s, p.trail[p.length - 2])
        assertEquals(p.length - 1, back.trail.size)
    }

    @Test
    fun oddAndEvenTrailsSkipTheOtherParity() {
        for (v in listOf("odd", "even")) {
            val p = engine.generate(LevelSpec("number_trail", Difficulty.MEDIUM, 21, variant = v))
            assertTrue(p.sequence.all { (it % 2 == 1) == (v == "odd") })
            assertTrue(TrailRules.validate(p, p.trail))
        }
    }

    @Test
    fun descendingStartsAtTheTop() {
        val p = engine.generate(LevelSpec("number_trail", Difficulty.NORMAL, 8, variant = "desc"))
        assertEquals(p.length, p.numbers[p.startCell])
        assertEquals(1, p.numbers[p.trail.last()])
    }

    @Test
    fun limitsFailTheLevel() {
        val p = engine.generate(LevelSpec("number_trail", Difficulty.MEDIUM, 4, variant = "moves"))
        var s = TrailRules.enter(p, TrailRules.initialState(p), p.trail[0])
        repeat(p.moveLimit!! + 1) { s = TrailRules.enter(p, TrailRules.enter(p, s, p.trail[1]), p.trail[0]) }
        assertTrue(TrailRules.isFailed(p, s))
        val m = engine.generate(LevelSpec("number_trail", Difficulty.HARD, 4, variant = "memory"))
        assertEquals(3, m.lives)
        assertFalse(TrailRules.isFailed(m, TrailRules.initialState(m)))
    }

    @Test
    fun hiddenNumbersAreUniqueAndHintsWork() {
        val p = engine.generate(LevelSpec("number_trail", Difficulty.INSANE, 5, variant = "hidden"))
        assertTrue(p.hidden.count { it } > 10)
        var s = TrailRules.initialState(p)
        var guard = 0
        while (!TrailRules.isSolved(p, s) && guard++ < 200) s = TrailRules.hint(p, s)!!.state
        assertTrue(TrailRules.isSolved(p, s))
        val r = TrailRules.decode(p, TrailRules.encode(s))!!
        assertTrue(r.trail.contentEquals(s.trail))
    }
}
