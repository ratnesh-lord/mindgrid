package com.mindgrid.engine.memory

import com.mindgrid.engine.core.Codec
import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.Fingerprint
import com.mindgrid.engine.core.GameRules
import com.mindgrid.engine.core.Hint
import com.mindgrid.engine.core.LevelSpec
import com.mindgrid.engine.core.Progression
import com.mindgrid.engine.core.PuzzleEngine
import com.mindgrid.engine.core.PuzzleInfo
import com.mindgrid.engine.core.Rng
import com.mindgrid.engine.core.Variant
import kotlin.math.ln

/**
 * Memory Grid: some cells light up for a moment, then go dark. Tap every lit cell from memory. In the
 * sequence variation they light up one after another and must be tapped in the same order. Wrong taps cost
 * a life.
 */
class MemoryPuzzle(
    val size: Int,
    /** Lit cells, in display order. */
    val pattern: IntArray,
    val ordered: Boolean,
    /** How long the whole pattern stays visible (or, for sequences, the time per cell). */
    val showMillis: Int,
    val lives: Int,
    val difficulty: Difficulty,
    val rating: Int,
)

data class MemoryState(
    val found: IntArray = IntArray(0),
    val wrong: IntArray = IntArray(0),
    /** False while the pattern is being shown. */
    val recalling: Boolean = false,
    val moves: Int = 0,
)

object MemoryGenerator {
    fun generate(tier: Difficulty, progress: Double, variant: String, rng: Rng): MemoryPuzzle {
        val ordered = when (variant) {
            "sequence" -> true
            "pattern" -> false
            else -> tier >= Difficulty.HARD && rng.chance(0.4)
        }
        val (size, count, show) = when (tier) {
            Difficulty.BEGINNER -> Triple(3, Progression.lerp(3, 4, progress), 3000)
            Difficulty.EASY -> Triple(4, Progression.lerp(4, 5, progress), 2800)
            Difficulty.NORMAL -> Triple(4, Progression.lerp(6, 7, progress), 2600)
            Difficulty.MEDIUM -> Triple(5, Progression.lerp(7, 9, progress), 2500)
            Difficulty.HARD -> Triple(5, Progression.lerp(9, 10, progress), 2400)
            Difficulty.EXPERT -> Triple(6, Progression.lerp(11, 12, progress), 2300)
            Difficulty.MASTER -> Triple(6, Progression.lerp(13, 14, progress), 2200)
            Difficulty.INSANE -> Triple(7, Progression.lerp(15, 18, progress), 2000)
        }
        val n = if (ordered) maxOf(3, (count * 0.6).toInt()) else count
        val cells = rng.shuffled((0 until size * size).toList()).take(n).toIntArray()
        val perCell = if (ordered) (850 - 25 * tier.ordinal).coerceAtLeast(550) else show
        val lives = if (tier >= Difficulty.INSANE) 2 else 3
        val score = 22 * ln(n.toDouble()) - 18 + 4 * size + (if (ordered) 14 else 0) - (perCell - 2000) / 200.0
        return MemoryPuzzle(size, cells, ordered, perCell, lives, tier, score.toInt().coerceIn(1, 100))
    }
}

object MemoryRules : GameRules<MemoryPuzzle, MemoryState> {
    override fun initialState(puzzle: MemoryPuzzle) = MemoryState()

    fun startRecall(s: MemoryState) = s.copy(recalling = true)

    fun tap(p: MemoryPuzzle, s: MemoryState, cell: Int): MemoryState {
        if (!s.recalling || cell in s.found || isSolved(p, s) || isFailed(p, s)) return s
        val correct = if (p.ordered) p.pattern[s.found.size] == cell else cell in p.pattern
        return if (correct) s.copy(found = s.found + cell, moves = s.moves + 1)
        else s.copy(wrong = s.wrong + cell, moves = s.moves + 1)
    }

    override fun isSolved(puzzle: MemoryPuzzle, state: MemoryState) = state.found.size == puzzle.pattern.size
    override fun isFailed(puzzle: MemoryPuzzle, state: MemoryState) = !isSolved(puzzle, state) && state.wrong.size >= puzzle.lives
    override fun progress(puzzle: MemoryPuzzle, state: MemoryState) = state.found.size.toFloat() / puzzle.pattern.size
    override fun moves(state: MemoryState) = state.moves
    override fun mistakes(state: MemoryState) = state.wrong.size

    override fun hint(puzzle: MemoryPuzzle, state: MemoryState): Hint<MemoryState>? {
        if (isSolved(puzzle, state)) return null
        val next = if (puzzle.ordered) puzzle.pattern[state.found.size] else puzzle.pattern.first { it !in state.found }
        return Hint(state.copy(found = state.found + next, recalling = true), "Here is one of the cells.", listOf(next))
    }

    override fun encode(state: MemoryState) = Codec.encode(
        mapOf("f" to Codec.ints(state.found), "w" to Codec.ints(state.wrong), "r" to if (state.recalling) "1" else "0", "m" to "${state.moves}"),
    )

    override fun decode(puzzle: MemoryPuzzle, data: String): MemoryState? {
        val f = Codec.decode(data)
        val found = Codec.ints(f["f"]) ?: return null
        val wrong = Codec.ints(f["w"]) ?: return null
        // Resuming shows the pattern again unless recall had started with progress.
        return MemoryState(found, wrong, f["r"] == "1" && found.isNotEmpty(), f["m"]?.toIntOrNull() ?: 0)
    }
}

class MemoryGridEngine : PuzzleEngine<MemoryPuzzle, MemoryState> {
    override val modeId = "memory_grid"
    override val rules = MemoryRules
    override val variants = listOf(
        Variant("mixed", "Mixed", "Patterns, with sequences mixed in from Hard."),
        Variant("pattern", "Pattern", "Remember which cells lit up."),
        Variant("sequence", "Sequence", "Remember the order the cells lit up in.", Difficulty.NORMAL),
    )

    override fun generate(spec: LevelSpec) = MemoryGenerator.generate(spec.difficulty, spec.progress, spec.variant ?: "mixed", Rng(spec.seed))

    override fun info(puzzle: MemoryPuzzle) = PuzzleInfo(
        fingerprint = Fingerprint.text("memory/${puzzle.size}/${puzzle.ordered}/${if (puzzle.ordered) puzzle.pattern.toList() else puzzle.pattern.sorted()}"),
        rating = puzzle.rating,
        sizeLabel = "${puzzle.size}×${puzzle.size}",
        variantId = if (puzzle.ordered) "sequence" else "pattern",
        variantLabel = if (puzzle.ordered) "Sequence" else "Pattern",
        mechanics = listOf(if (puzzle.ordered) "sequence" else "pattern"),
    )

    override fun verify(puzzle: MemoryPuzzle) =
        puzzle.pattern.isNotEmpty() && puzzle.pattern.toSet().size == puzzle.pattern.size && puzzle.pattern.all { it in 0 until puzzle.size * puzzle.size }
}
