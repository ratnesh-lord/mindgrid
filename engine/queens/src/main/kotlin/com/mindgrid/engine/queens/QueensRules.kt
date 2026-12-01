package com.mindgrid.engine.queens

import com.mindgrid.engine.core.Budget
import com.mindgrid.engine.core.Codec
import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.Fingerprint
import com.mindgrid.engine.core.GameRules
import com.mindgrid.engine.core.Hint
import com.mindgrid.engine.core.LevelSpec
import com.mindgrid.engine.core.PuzzleEngine
import com.mindgrid.engine.core.PuzzleInfo
import com.mindgrid.engine.core.Rng
import com.mindgrid.engine.core.Variant

data class QueensState(
    val queens: Set<Int> = emptySet(),
    /** Cells the player marked as "no queen here". */
    val marks: Set<Int> = emptySet(),
    val moves: Int = 0,
    val mistakes: Int = 0,
)

object QueensRules : GameRules<QueensPuzzle, QueensState> {
    override fun initialState(puzzle: QueensPuzzle) = QueensState()

    fun allQueens(p: QueensPuzzle, s: QueensState): Set<Int> = s.queens + p.fixed

    /** Places or removes a queen. Placing one on an attacked square counts as a mistake. */
    fun toggleQueen(p: QueensPuzzle, s: QueensState, cell: Int): QueensState {
        if (cell in p.fixed || p.blocked[cell]) return s
        if (cell in s.queens) return s.copy(queens = s.queens - cell, moves = s.moves + 1)
        val attacked = allQueens(p, s).any { QueensLogic.attacks(p, it, cell) }
        return s.copy(queens = s.queens + cell, marks = s.marks - cell, moves = s.moves + 1, mistakes = s.mistakes + if (attacked) 1 else 0)
    }

    fun toggleMark(p: QueensPuzzle, s: QueensState, cell: Int): QueensState {
        if (cell in p.fixed || p.blocked[cell] || cell in s.queens) return s
        return s.copy(marks = if (cell in s.marks) s.marks - cell else s.marks + cell)
    }

    fun setMarks(p: QueensPuzzle, s: QueensState, cells: Collection<Int>, on: Boolean): QueensState {
        val valid = cells.filter { it !in p.fixed && !p.blocked[it] && it !in s.queens }
        return s.copy(marks = if (on) s.marks + valid else s.marks - valid.toSet())
    }

    /** LinkedIn-style tap cycle for region boards: empty → mark → queen → empty. Classic boards: empty ↔ queen. */
    fun cycle(p: QueensPuzzle, s: QueensState, cell: Int): QueensState = when {
        cell in p.fixed || p.blocked[cell] -> s
        cell in s.queens -> s.copy(queens = s.queens - cell, moves = s.moves + 1)
        p.variant == QueensVariant.REGIONS && cell !in s.marks -> toggleMark(p, s, cell)
        else -> toggleQueen(p, s, cell)
    }

    /** Squares attacked by at least one queen. */
    fun attacked(p: QueensPuzzle, s: QueensState): BooleanArray {
        val queens = allQueens(p, s)
        return BooleanArray(p.cellCount) { x -> x !in queens && queens.any { QueensLogic.attacks(p, it, x) } }
    }

    /** Queens attacking another queen. */
    fun conflicts(p: QueensPuzzle, s: QueensState): Set<Int> {
        val queens = allQueens(p, s).toList()
        val out = HashSet<Int>()
        for (i in queens.indices) for (j in i + 1 until queens.size) {
            if (QueensLogic.attacks(p, queens[i], queens[j])) {
                out += queens[i]
                out += queens[j]
            }
        }
        return out
    }

    override fun isSolved(puzzle: QueensPuzzle, state: QueensState): Boolean {
        val queens = allQueens(puzzle, state)
        return queens.size == puzzle.n && queens.none { puzzle.blocked[it] && it !in puzzle.fixed } && conflicts(puzzle, state).isEmpty()
    }

    override fun progress(puzzle: QueensPuzzle, state: QueensState): Float {
        val ok = allQueens(puzzle, state) - conflicts(puzzle, state)
        return ok.size.toFloat() / puzzle.n
    }

    override fun moves(state: QueensState) = state.moves
    override fun mistakes(state: QueensState) = state.mistakes

    override fun hint(puzzle: QueensPuzzle, state: QueensState): Hint<QueensState>? {
        if (isSolved(puzzle, state)) return null
        val p = puzzle
        val conflicts = conflicts(p, state) - p.fixed
        if (conflicts.isNotEmpty()) {
            val q = conflicts.first()
            return Hint(state.copy(queens = state.queens - q), "The queen on ${QueensExplainer.cellName(p, q)} is attacked, so it has been removed.", listOf(q))
        }
        if (!p.unique) return openHint(p, state)
        val solution = p.solutionCells()
        state.queens.firstOrNull { it !in solution }?.let { q ->
            return Hint(state.copy(queens = state.queens - q), "The queen on ${QueensExplainer.cellName(p, q)} is not part of the solution.", listOf(q))
        }
        val cand = QueensExplainer.candidates(p, state.queens)
        // Player marks count as eliminations when they are correct (the solution is unique and known).
        for (m in state.marks) if (m !in solution) cand[m] = false
        val step = QueensExplainer.nextStep(p, state.queens, cand)
        if (step != null) {
            if (step.place != null) {
                return Hint(state.copy(queens = state.queens + step.place, marks = state.marks - step.place, moves = state.moves + 1), step.text, step.focus + step.place)
            }
            return Hint(state.copy(marks = state.marks + step.eliminate), step.text, step.focus)
        }
        val row = (0 until p.n).first { r -> allQueens(p, state).none { it / p.n == r } }
        val cell = row * p.n + p.solution[row]
        return Hint(state.copy(queens = state.queens + cell, moves = state.moves + 1), "Row ${row + 1}'s queen belongs on ${QueensExplainer.cellName(p, cell)}.", listOf(cell))
    }

    /** Open classic boards accept any valid arrangement, so hints complete the player's own position. */
    private fun openHint(p: QueensPuzzle, s: QueensState): Hint<QueensState>? {
        val sols = QueensLogic.solve(p, 1, Budget(3_000_000), s.queens)
        if (sols != null && sols.isNotEmpty()) {
            val sol = sols[0]
            val row = (0 until p.n).first { r -> s.queens.none { it / p.n == r } && p.fixed.none { it / p.n == r } }
            val cell = row * p.n + sol[row]
            return Hint(s.copy(queens = s.queens + cell, moves = s.moves + 1), "A queen on ${QueensExplainer.cellName(p, cell)} keeps your arrangement solvable.", listOf(cell))
        }
        for (q in s.queens) {
            val without = s.queens - q
            val ok = QueensLogic.solve(p, 1, Budget(1_000_000), without)
            if (ok != null && ok.isNotEmpty()) {
                return Hint(s.copy(queens = without), "No solution contains the queen on ${QueensExplainer.cellName(p, q)} together with your other queens.", listOf(q))
            }
        }
        return Hint(s.copy(queens = emptySet()), "This arrangement can't be completed. The board has been cleared so you can start again.")
    }

    override fun encode(state: QueensState): String = Codec.encode(
        mapOf(
            "q" to Codec.ints(state.queens.toIntArray()),
            "x" to Codec.ints(state.marks.toIntArray()),
            "m" to state.moves.toString(),
            "e" to state.mistakes.toString(),
        ),
    )

    override fun decode(puzzle: QueensPuzzle, data: String): QueensState? {
        val f = Codec.decode(data)
        val queens = Codec.ints(f["q"]) ?: return null
        val marks = Codec.ints(f["x"]) ?: return null
        if ((queens + marks).any { it !in 0 until puzzle.cellCount }) return null
        return QueensState(queens.toSet(), marks.toSet(), f["m"]?.toIntOrNull() ?: 0, f["e"]?.toIntOrNull() ?: 0)
    }
}

class QueensEngine : PuzzleEngine<QueensPuzzle, QueensState> {
    override val modeId = "n_queens"
    override val rules = QueensRules
    override val variants = listOf(
        Variant("mixed", "Mixed", "Alternates classic, open and region boards as you progress."),
        Variant("classic", "Classic", "No two queens on a row, column or diagonal. Some squares are pre-set or restricted."),
        Variant("open", "Open board", "The pure N-Queens problem: any valid arrangement wins."),
        Variant("regions", "Regions", "One queen per row, column and colour region; queens may not touch.", Difficulty.EASY),
    )

    override fun generate(spec: LevelSpec): QueensPuzzle {
        val rng = Rng(spec.seed)
        val tier = spec.difficulty
        val variant = spec.variant?.takeIf { v -> variants.any { it.id == v } } ?: "mixed"
        val pick = when (variant) {
            "mixed" -> {
                val roll = rng.nextDouble()
                when {
                    tier == Difficulty.BEGINNER -> if (roll < 0.5) "open" else "classic"
                    tier == Difficulty.EASY -> if (roll < 0.3) "regions" else if (roll < 0.4) "open" else "classic"
                    else -> if (roll < 0.45) "regions" else if (roll < 0.52) "open" else "classic"
                }
            }
            else -> variant
        }
        return when (pick) {
            "open" -> QueensGenerator.open(QueensGenerator.size(tier, spec.progress, QueensVariant.CLASSIC), tier, rng)
            "regions" -> {
                val n = QueensGenerator.size(tier, spec.progress, QueensVariant.REGIONS)
                var result: QueensPuzzle? = null
                var attempt = 0
                while (result == null && attempt < 40) {
                    result = QueensGenerator.regions(n, tier, rng)
                    attempt++
                }
                result ?: QueensGenerator.constrained(QueensGenerator.size(tier, spec.progress, QueensVariant.CLASSIC), tier, rng)
            }
            else -> QueensGenerator.constrained(QueensGenerator.size(tier, spec.progress, QueensVariant.CLASSIC), tier, rng)
        }
    }

    override fun info(puzzle: QueensPuzzle): PuzzleInfo {
        val grid = IntArray(puzzle.cellCount) { i ->
            when {
                i in puzzle.fixed -> 1000
                puzzle.blocked[i] -> 999
                puzzle.regions != null -> puzzle.regions[i] + 1
                else -> 0
            }
        }
        val variantId = when {
            puzzle.variant == QueensVariant.REGIONS -> "regions"
            !puzzle.unique -> "open"
            else -> "classic"
        }
        return PuzzleInfo(
            fingerprint = Fingerprint.grid(puzzle.n, puzzle.n, grid, relabel = puzzle.regions != null, extra = "queens/$variantId"),
            rating = puzzle.rating,
            sizeLabel = "${puzzle.n}×${puzzle.n}",
            variantId = variantId,
            variantLabel = variants.first { it.id == variantId }.label,
            mechanics = buildList {
                add(variantId)
                if (puzzle.fixed.isNotEmpty()) add("pre-placed")
                if (puzzle.blocked.any { it }) add("restricted")
            },
        )
    }

    override fun verify(puzzle: QueensPuzzle): Boolean {
        val n = puzzle.n
        val state = QueensState(puzzle.solutionCells() - puzzle.fixed)
        if (!QueensRules.isSolved(puzzle, state)) return false
        if (!puzzle.fixed.all { it in puzzle.solutionCells() }) return false
        if (puzzle.variant == QueensVariant.REGIONS && puzzle.regions!!.toSet().size != n) return false
        if (!puzzle.unique) return true
        val sols = QueensLogic.solve(puzzle, 2, Budget(50_000_000)) ?: return false
        return sols.size == 1 && sols[0].contentEquals(puzzle.solution)
    }
}
