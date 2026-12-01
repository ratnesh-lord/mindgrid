package com.mindgrid.engine.sudoku

import com.mindgrid.engine.core.Budget
import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.Progression
import com.mindgrid.engine.core.Rng

class SudokuPuzzle(
    val layout: SudokuLayout,
    val givens: IntArray,
    val solution: IntArray,
    val variantId: String,
    val variantLabel: String,
    val difficulty: Difficulty,
    val hardest: Technique,
    val logicSteps: Int,
    val rating: Int,
) {
    val emptyCount: Int get() = givens.count { it == 0 }
}

/** Generation targets for one board size and tier. */
internal data class SudokuTarget(
    val minEmpty: Int,
    val maxEmpty: Int,
    /** Hardest technique the puzzle may require (TRIAL = anything). */
    val maxTech: Technique,
    /** Prefer candidates that need at least this technique. */
    val preferTech: Technique,
    val attempts: Int,
    val symmetric: Boolean,
)

object SudokuGenerator {

    internal fun target(size: Int, tier: Difficulty, progress: Double): SudokuTarget {
        val t = progress
        fun range(a: Int, b: Int, c: Int, d: Int) = Progression.lerp(a, b, t) to Progression.lerp(c, d, t)
        return when (size) {
            4 -> {
                val (lo, hi) = when (tier) {
                    Difficulty.BEGINNER -> range(7, 8, 8, 9)
                    Difficulty.EASY -> range(8, 9, 9, 10)
                    Difficulty.NORMAL -> range(9, 10, 10, 11)
                    else -> range(10, 11, 11, 12)
                }
                SudokuTarget(lo, hi, Technique.HIDDEN_SINGLE, Technique.NAKED_SINGLE, 1, false)
            }
            6 -> when (tier) {
                Difficulty.BEGINNER -> range(12, 14, 14, 16).let { SudokuTarget(it.first, it.second, Technique.HIDDEN_SINGLE, Technique.NAKED_SINGLE, 1, false) }
                Difficulty.EASY -> range(16, 17, 18, 19).let { SudokuTarget(it.first, it.second, Technique.HIDDEN_SINGLE, Technique.NAKED_SINGLE, 2, false) }
                Difficulty.NORMAL -> range(19, 21, 21, 23).let { SudokuTarget(it.first, it.second, Technique.LOCKED_CANDIDATES, Technique.HIDDEN_SINGLE, 3, false) }
                Difficulty.MEDIUM -> range(23, 24, 25, 27).let { SudokuTarget(it.first, it.second, Technique.HIDDEN_PAIR, Technique.HIDDEN_SINGLE, 5, false) }
                else -> SudokuTarget(22, 28, Technique.TRIAL, Technique.NAKED_PAIR, 6, false)
            }
            else -> when (tier) {
                Difficulty.BEGINNER -> range(34, 38, 37, 40).let { SudokuTarget(it.first, it.second, Technique.HIDDEN_SINGLE, Technique.NAKED_SINGLE, 1, true) }
                Difficulty.EASY -> range(40, 43, 43, 46).let { SudokuTarget(it.first, it.second, Technique.HIDDEN_SINGLE, Technique.HIDDEN_SINGLE, 2, true) }
                Difficulty.NORMAL -> range(45, 47, 48, 50).let { SudokuTarget(it.first, it.second, Technique.LOCKED_CANDIDATES, Technique.HIDDEN_SINGLE, 3, true) }
                Difficulty.MEDIUM -> range(48, 50, 51, 54).let { SudokuTarget(it.first, it.second, Technique.HIDDEN_PAIR, Technique.LOCKED_CANDIDATES, 4, true) }
                Difficulty.HARD -> range(51, 53, 55, 58).let { SudokuTarget(it.first, it.second, Technique.NAKED_TRIPLE, Technique.NAKED_PAIR, 6, true) }
                Difficulty.EXPERT -> SudokuTarget(53, 64, Technique.XY_WING, Technique.X_WING, 8, true)
                Difficulty.MASTER -> SudokuTarget(54, 64, Technique.XY_WING, Technique.XY_WING, 12, true)
                Difficulty.INSANE -> SudokuTarget(55, 64, Technique.TRIAL, Technique.TRIAL, 12, false)
            }
        }
    }

    /**
     * Generates a puzzle with exactly one solution. Each attempt fills a random grid and removes clues one by
     * one, keeping a removal only if the solution stays unique (and, for easier tiers, still solvable with the
     * allowed techniques). The best of several attempts is chosen by the hardest technique it needs.
     */
    fun generate(
        layout: SudokuLayout,
        tier: Difficulty,
        progress: Double,
        rng: Rng,
        variantId: String,
        variantLabel: String,
    ): SudokuPuzzle {
        val target = target(layout.size, tier, progress)
        val logic = LogicSolver(layout)
        var best: SudokuPuzzle? = null
        var bestScore = Int.MIN_VALUE
        repeat(target.attempts) { attempt ->
            val solution = SudokuSolver.randomFull(layout, rng)
            val givens = removeClues(layout, solution, target, logic, rng)
            val result = logic.solve(givens, Technique.XY_WING)
            val hardest = if (result.solved) result.hardest else Technique.TRIAL
            val empty = givens.count { it == 0 }
            val puzzle = SudokuPuzzle(
                layout, givens, solution, variantId, variantLabel, tier, hardest, result.stepCount,
                rating(layout, empty, hardest, result.advancedSteps),
            )
            var score = 0
            if (hardest.weight >= target.preferTech.weight) score += 1000
            if (hardest.weight <= target.maxTech.weight) score += 2000
            if (empty in target.minEmpty..target.maxEmpty) score += 500
            score += hardest.weight * 10 + result.advancedSteps - attempt
            if (score > bestScore) {
                bestScore = score
                best = puzzle
            }
            if (hardest.weight >= target.preferTech.weight && hardest.weight <= target.maxTech.weight && empty >= target.minEmpty) {
                return puzzle
            }
        }
        return best!!
    }

    private fun removeClues(layout: SudokuLayout, solution: IntArray, target: SudokuTarget, logic: LogicSolver, rng: Rng): IntArray {
        val n = layout.cellCount
        val grid = solution.copyOf()
        val order = IntArray(n) { it }
        rng.shuffle(order)
        val goal = rng.between(target.minEmpty, target.maxEmpty)
        var empty = 0
        val visited = BooleanArray(n)
        // Logic checks are only needed once the puzzle gets sparse.
        val logicFrom = when (layout.size) {
            9 -> 30
            6 -> 10
            else -> 0
        }
        for (cell in order) {
            if (empty >= goal) break
            if (visited[cell]) continue
            val group = if (target.symmetric) listOf(cell, n - 1 - cell).distinct() else listOf(cell)
            group.forEach { visited[it] = true }
            if (empty + group.size > target.maxEmpty) continue
            val saved = group.map { grid[it] }
            group.forEach { grid[it] = 0 }
            var ok = SudokuSolver.count(layout, grid, 2, Budget(400_000)) == 1
            if (ok && target.maxTech != Technique.TRIAL && empty + group.size > logicFrom) {
                val r = logic.solve(grid, target.maxTech)
                ok = r.solved
            }
            if (ok) empty += group.size else group.forEachIndexed { i, c -> grid[c] = saved[i] }
        }
        return grid
    }

    private fun rating(layout: SudokuLayout, empty: Int, hardest: Technique, advanced: Int): Int {
        val emptyShare = empty.toDouble() / layout.cellCount
        val sizeFactor = when (layout.size) {
            4 -> 0.25
            6 -> 0.55
            else -> 1.0
        }
        val score = sizeFactor * (25 * emptyShare + 4.2 * hardest.weight + minOf(advanced, 20) * 0.6) + if (layout.diagonals) 4 else 0
        return score.toInt().coerceIn(1, 100)
    }
}
