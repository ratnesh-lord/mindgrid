package com.mindgrid.engine.core

/** Everything needed to (re)generate one puzzle. A puzzle is a pure function of its spec. */
data class LevelSpec(
    val modeId: String,
    val difficulty: Difficulty,
    val seed: Long,
    /** Variant id, or null to let the engine choose one from the seed and tier. */
    val variant: String? = null,
    /** Position inside the tier, 0..1; engines use it to ramp board size and density. */
    val progress: Double = 0.5,
)

/** Metadata shown in the UI and stored with game records. */
data class PuzzleInfo(
    /** Canonical hash; equal for puzzles that are rotations/reflections/relabellings of each other. */
    val fingerprint: String,
    /** Complexity score 0..100 measured from the generated instance (solver work, size, clue density). */
    val rating: Int,
    val sizeLabel: String,
    val variantId: String,
    val variantLabel: String,
    /** Mechanics present in this puzzle, e.g. "walls", "fill". Used to announce new mechanics. */
    val mechanics: List<String> = emptyList(),
    val timeLimitSeconds: Int? = null,
    val moveLimit: Int? = null,
)

data class Variant(
    val id: String,
    val label: String,
    val description: String,
    val minTier: Difficulty = Difficulty.BEGINNER,
)

/** A hint: the new state after applying it, a message for the player, and cells to highlight. */
data class Hint<S>(val state: S, val message: String, val cells: List<Int> = emptyList())

/**
 * The rules of a game, as pure functions over an immutable state. The app keeps the state in a
 * ViewModel, pushes previous states on an undo stack and saves [encode]d states for resuming.
 */
interface GameRules<P : Any, S : Any> {
    fun initialState(puzzle: P): S
    fun isSolved(puzzle: P, state: S): Boolean
    /** Rule-based failure (lives used up, move limit exceeded, no moves left). Timeouts are handled by the app. */
    fun isFailed(puzzle: P, state: S): Boolean = false
    /** 0..1 completion estimate for the progress bar. */
    fun progress(puzzle: P, state: S): Float
    fun moves(state: S): Int
    fun mistakes(state: S): Int
    fun hint(puzzle: P, state: S): Hint<S>?
    /** Maximum undos per level, or null for unlimited. */
    fun undoLimit(puzzle: P): Int? = null
    fun encode(state: S): String
    fun decode(puzzle: P, data: String): S?
}

/** A puzzle generator plus its rules. Implemented once per game module. */
interface PuzzleEngine<P : Any, S : Any> {
    val modeId: String
    val rules: GameRules<P, S>
    val variants: List<Variant>

    /** Generates a puzzle that is guaranteed solvable (the generator constructs or certifies a solution). */
    fun generate(spec: LevelSpec): P

    fun info(puzzle: P): PuzzleInfo

    /**
     * Independent re-check used by tests: the stored solution satisfies every rule, and the solution is
     * unique when the engine claims uniqueness for that puzzle.
     */
    fun verify(puzzle: P): Boolean
}

/** Counts search work and stops runaway solvers. */
class Budget(private var remaining: Long) {
    var used: Long = 0
        private set

    /** Spends one unit; returns false once the budget is exhausted. */
    fun tick(): Boolean {
        used++
        return --remaining >= 0
    }

    val exhausted: Boolean get() = remaining < 0
}
