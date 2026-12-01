package com.mindgrid.engine.sudoku

import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.LevelSpec
import com.mindgrid.engine.core.Seeds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SudokuEngineTest {
    private val mini = SudokuEngine("mini_sudoku", mini = true)
    private val classic = SudokuEngine("classic_sudoku", mini = false)

    @Test
    fun everyTierGeneratesUniqueSolvablePuzzles() {
        for (engine in listOf(mini, classic)) {
            for (tier in Difficulty.entries) {
                val count = if (tier >= Difficulty.EXPERT) 4 else 8
                repeat(count) { i ->
                    val spec = LevelSpec(engine.modeId, tier, Seeds.combine(tier.ordinal.toLong(), i.toLong(), 77), progress = i / 8.0)
                    val p = engine.generate(spec)
                    assertTrue("${engine.modeId} $tier #$i must verify", engine.verify(p))
                }
            }
        }
    }

    @Test
    fun easyTiersNeedOnlySingles() {
        repeat(10) { i ->
            val p = classic.generate(LevelSpec("classic_sudoku", Difficulty.BEGINNER, 1000L + i))
            assertTrue(p.hardest.weight <= Technique.HIDDEN_SINGLE.weight)
            assertTrue("beginner keeps many givens", p.emptyCount in 30..45)
        }
    }

    @Test
    fun generationIsDeterministic() {
        val a = classic.generate(LevelSpec("classic_sudoku", Difficulty.HARD, 42))
        val b = classic.generate(LevelSpec("classic_sudoku", Difficulty.HARD, 42))
        assertTrue(a.givens.contentEquals(b.givens))
        assertEquals(classic.info(a).fingerprint, classic.info(b).fingerprint)
    }

    @Test
    fun fingerprintIgnoresRotationAndRelabel() {
        val p = classic.generate(LevelSpec("classic_sudoku", Difficulty.NORMAL, 5))
        val n = 9
        val rotated = IntArray(81) { i -> val r = i / n; val c = i % n; p.givens[(n - 1 - c) * n + r] }
        val relabeled = rotated.map { if (it == 0) 0 else (it % 9) + 1 }.toIntArray()
        val a = com.mindgrid.engine.core.Fingerprint.grid(9, 9, p.givens, relabel = true, extra = "sudoku/false")
        val b = com.mindgrid.engine.core.Fingerprint.grid(9, 9, relabeled, relabel = true, extra = "sudoku/false")
        assertEquals(a, b)
    }

    @Test
    fun rulesTrackMistakesConflictsAndCompletion() {
        val p = mini.generate(LevelSpec("mini_sudoku", Difficulty.BEGINNER, 9))
        var s = SudokuRules.initialState(p)
        val empty = (0 until p.layout.cellCount).first { p.givens[it] == 0 }
        val wrong = (1..4).first { it != p.solution[empty] }
        s = SudokuRules.place(p, s, empty, wrong)
        assertEquals(1, s.mistakes)
        // Hint first removes the wrong digit.
        val h = SudokuRules.hint(p, s)
        assertNotNull(h)
        assertEquals(0, h!!.state.entries[empty])
        s = h.state
        for (i in 0 until p.layout.cellCount) if (p.givens[i] == 0) s = SudokuRules.place(p, s, i, p.solution[i])
        assertTrue(SudokuRules.isSolved(p, s))
        assertFalse(SudokuRules.conflicts(p, s).any { it })
        val restored = SudokuRules.decode(p, SudokuRules.encode(s))!!
        assertTrue(restored.entries.contentEquals(s.entries))
        assertEquals(s.mistakes, restored.mistakes)
    }

    @Test
    fun hintsAlwaysProgressToTheSolution() {
        val p = classic.generate(LevelSpec("classic_sudoku", Difficulty.MEDIUM, 31))
        var s = SudokuRules.initialState(p)
        var guard = 0
        while (!SudokuRules.isSolved(p, s) && guard++ < 100) {
            s = SudokuRules.hint(p, s)!!.state
        }
        assertTrue(SudokuRules.isSolved(p, s))
    }
}
