package com.mindgrid.engine.sudoku

import com.mindgrid.engine.core.Budget
import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.Fingerprint
import com.mindgrid.engine.core.LevelSpec
import com.mindgrid.engine.core.PuzzleEngine
import com.mindgrid.engine.core.PuzzleInfo
import com.mindgrid.engine.core.Rng
import com.mindgrid.engine.core.Variant

/**
 * Sudoku engine shared by two library modes:
 *  - Mini Sudoku: 4×4 (Beginner), 6×6 (Easy–Medium), 9×9 (Hard+), with diagonal (X) boards at Master+.
 *  - Classic Sudoku: standard 9×9 at every tier, with an optional diagonal variant.
 * Every puzzle has exactly one solution (checked by the exact solver during clue removal).
 */
class SudokuEngine(override val modeId: String, private val mini: Boolean) : PuzzleEngine<SudokuPuzzle, SudokuState> {

    override val rules = SudokuRules

    override val variants: List<Variant> = if (mini) listOf(
        Variant("auto", "Auto", "Board size follows the tier: 4×4, then 6×6, then 9×9."),
        Variant("4x4", "4×4", "Digits 1–4 in 2×2 boxes."),
        Variant("6x6", "6×6", "Digits 1–6 in 2×3 boxes."),
        Variant("9x9", "9×9", "Classic digits 1–9 in 3×3 boxes.", Difficulty.NORMAL),
        Variant("9x9x", "9×9 X", "Both long diagonals must also contain 1–9.", Difficulty.HARD),
    ) else listOf(
        Variant("standard", "Standard", "Classic 9×9 Sudoku."),
        Variant("diagonal", "Diagonal", "X-Sudoku: both long diagonals must also contain 1–9.", Difficulty.MEDIUM),
    )

    private fun resolveVariant(spec: LevelSpec, rng: Rng): String {
        spec.variant?.let { v -> if (variants.any { it.id == v }) return v }
        if (!mini) return if (spec.difficulty >= Difficulty.EXPERT && rng.chance(0.2)) "diagonal" else "standard"
        return "auto"
    }

    override fun generate(spec: LevelSpec): SudokuPuzzle {
        val rng = Rng(spec.seed)
        val variant = resolveVariant(spec, rng)
        val (size, diagonals) = when (variant) {
            "4x4" -> 4 to false
            "6x6" -> 6 to false
            "9x9" -> 9 to false
            "9x9x", "diagonal" -> 9 to true
            "standard" -> 9 to false
            else -> when (spec.difficulty) { // auto
                Difficulty.BEGINNER -> 4 to false
                Difficulty.EASY, Difficulty.NORMAL, Difficulty.MEDIUM -> 6 to false
                Difficulty.HARD, Difficulty.EXPERT -> 9 to false
                Difficulty.MASTER, Difficulty.INSANE -> 9 to true
            }
        }
        val layout = SudokuLayout.of(size, diagonals)
        val label = variants.firstOrNull { it.id == variant }?.label ?: layout.label
        return SudokuGenerator.generate(layout, spec.difficulty, spec.progress, rng, variant, label)
    }

    override fun info(puzzle: SudokuPuzzle) = PuzzleInfo(
        fingerprint = Fingerprint.grid(puzzle.layout.size, puzzle.layout.size, puzzle.givens, relabel = true, extra = "sudoku/${puzzle.layout.diagonals}"),
        rating = puzzle.rating,
        sizeLabel = puzzle.layout.label,
        variantId = puzzle.variantId,
        variantLabel = puzzle.variantLabel,
        mechanics = buildList {
            add("size${puzzle.layout.size}")
            if (puzzle.layout.diagonals) add("diagonals")
            if (puzzle.hardest.weight >= Technique.LOCKED_CANDIDATES.weight) add("advanced-logic")
        },
    )

    override fun verify(puzzle: SudokuPuzzle): Boolean {
        val layout = puzzle.layout
        if (!layout.isCompleteSolution(puzzle.solution)) return false
        for (i in 0 until layout.cellCount) if (puzzle.givens[i] != 0 && puzzle.givens[i] != puzzle.solution[i]) return false
        val found = IntArray(layout.cellCount)
        return SudokuSolver.count(layout, puzzle.givens, 2, Budget(20_000_000), found) == 1 && found.contentEquals(puzzle.solution)
    }
}
