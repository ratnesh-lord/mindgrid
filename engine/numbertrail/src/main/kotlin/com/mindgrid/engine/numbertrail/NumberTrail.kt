package com.mindgrid.engine.numbertrail

import com.mindgrid.engine.core.Budget
import com.mindgrid.engine.core.Codec
import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.Fingerprint
import com.mindgrid.engine.core.GameRules
import com.mindgrid.engine.core.Grid
import com.mindgrid.engine.core.Hint
import com.mindgrid.engine.core.LevelSpec
import com.mindgrid.engine.core.Paths
import com.mindgrid.engine.core.Progression
import com.mindgrid.engine.core.PuzzleEngine
import com.mindgrid.engine.core.PuzzleInfo
import com.mindgrid.engine.core.Rng
import com.mindgrid.engine.core.Variant
import kotlin.math.ln

/**
 * Number Trail. The square board is filled with numbers. Starting on the first number of the sequence, drag
 * through neighbouring cells (diagonals count) visiting the sequence in order: 1→2→3… (ascending), only odd
 * or only even numbers, or counting down. Every step must land on the next number; the trail cannot cross
 * itself. Variations add obstacles, a move limit, a countdown, memorising the board, or hidden numbers
 * (a Hidato-style deduction puzzle with a unique solution).
 */
class TrailPuzzle(
    val size: Int,
    /** True number of every cell (0 for blocked cells). */
    val numbers: IntArray,
    val blocked: BooleanArray,
    /** The solution: the cells of the trail in order. */
    val trail: IntArray,
    /** The numbers the player must visit, in order. */
    val sequence: IntArray,
    val variant: String,
    /** Cells whose number is not shown (hidden-numbers variant). */
    val hidden: BooleanArray,
    val moveLimit: Int?,
    val timeLimitSeconds: Int?,
    val memorizeSeconds: Int?,
    val lives: Int?,
    val difficulty: Difficulty,
    val rating: Int,
) {
    val grid = Grid.of(size, size)
    val length get() = sequence.size
    val startCell get() = trail[0]
}

/** Hidato solver: counts king-move paths that place every number consistently with the visible ones. */
internal class HidatoSolver(private val size: Int, private val blocked: BooleanArray, private val visibleNumber: IntArray, private val total: Int) {
    private val grid = Grid.of(size, size)
    private val posOf = IntArray(total + 2) { -1 }
    private val nextVisible = IntArray(total + 2)
    private val visited = BooleanArray(size * size)
    private var found = 0
    private var limit = 2
    private lateinit var budget: Budget

    init {
        for (i in visibleNumber.indices) if (visibleNumber[i] > 0) posOf[visibleNumber[i]] = i
        var next = total + 1
        for (k in total downTo 1) {
            nextVisible[k] = next
            if (posOf[k] >= 0) next = k
        }
    }

    fun count(limit: Int = 2, budget: Budget = Budget(400_000)): Int {
        this.limit = limit
        this.budget = budget
        found = 0
        val start = posOf[1]
        if (start < 0) return 0
        visited.fill(false)
        visited[start] = true
        dfs(start, 1)
        return if (found < limit && budget.exhausted) -1 else found
    }

    private fun dfs(cell: Int, k: Int): Boolean {
        if (!budget.tick()) return true
        if (k == total) {
            found++
            return found >= limit
        }
        val next = k + 1
        val fixed = posOf[next]
        if (fixed >= 0) {
            if (visited[fixed] || !grid.adjacent8(cell, fixed)) return false
            visited[fixed] = true
            val stop = dfs(fixed, next)
            visited[fixed] = false
            return stop
        }
        val m = nextVisible[k + 1]
        for (nb in grid.n8[cell]) {
            if (blocked[nb] || visited[nb] || visibleNumber[nb] > 0) continue
            if (m <= total && grid.chebyshev(nb, posOf[m]) > m - next) continue
            visited[nb] = true
            if (dfs(nb, next)) return true
            visited[nb] = false
        }
        return false
    }
}

object TrailGenerator {
    fun sizeFor(tier: Difficulty, t: Double): Int = when (tier) {
        Difficulty.BEGINNER -> 4
        Difficulty.EASY -> 5
        Difficulty.NORMAL -> Progression.lerp(5, 6, t)
        Difficulty.MEDIUM -> 6
        Difficulty.HARD -> Progression.lerp(6, 7, t)
        Difficulty.EXPERT -> 7
        Difficulty.MASTER -> Progression.lerp(7, 8, t)
        Difficulty.INSANE -> 8
    }

    fun unlocked(tier: Difficulty): List<String> = buildList {
        add("asc")
        if (tier >= Difficulty.EASY) addAll(listOf("odd", "even"))
        if (tier >= Difficulty.NORMAL) add("desc")
        if (tier >= Difficulty.MEDIUM) addAll(listOf("obstacles", "moves"))
        if (tier >= Difficulty.HARD) addAll(listOf("timer", "memory"))
        if (tier >= Difficulty.EXPERT) add("hidden")
    }

    fun generate(tier: Difficulty, progress: Double, requested: String?, rng: Rng): TrailPuzzle {
        val pool = unlocked(tier)
        // Harder variations become more common as the tiers climb.
        val weights = DoubleArray(pool.size) { i ->
            when (pool[i]) {
                "asc" -> if (tier >= Difficulty.NORMAL) 0.3 else 1.0
                "odd", "even", "desc" -> if (tier >= Difficulty.EXPERT) 0.5 else 1.0
                "hidden", "memory" -> if (tier >= Difficulty.MASTER) 2.5 else 1.2
                else -> 1.0
            }
        }
        val variant = requested?.takeIf { it != "mixed" } ?: pool[rng.weightedIndex(weights)]
        val size = sizeFor(tier, progress)
        val n = size * size
        val grid = Grid.of(size, size)
        val blocked = BooleanArray(n)
        val path: IntArray = if (variant == "obstacles") {
            var found: IntArray? = null
            repeat(20) {
                if (found != null) return@repeat
                blocked.fill(false)
                repeat(maxOf(2, n / 9)) { blocked[rng.nextInt(n)] = true }
                val active = BooleanArray(n) { !blocked[it] }
                if (!grid.isConnected(active, grid.n8)) return@repeat
                val nbs = grid.restricted(grid.n8, active)
                found = Paths.findHamiltonian(active, nbs, rng, 40_000)?.let { Paths.backbite(it, nbs, rng, 20 * n) }
            }
            found ?: run {
                blocked.fill(false)
                Paths.backbite(Paths.snake(size, size), grid.n8, rng, 30 * n)
            }
        } else {
            Paths.backbite(if (rng.nextBoolean()) Paths.snake(size, size) else Paths.snakeVertical(size, size), grid.n8, rng, 30 * n)
        }
        val numbers = IntArray(n)
        val sequence: IntArray
        val trail: IntArray
        when (variant) {
            "odd", "even" -> {
                val odd = variant == "odd"
                val count = if (odd) (n + 1) / 2 else n / 2
                trail = path.copyOf(count)
                sequence = IntArray(count) { if (odd) 2 * it + 1 else 2 * it + 2 }
                trail.forEachIndexed { i, c -> numbers[c] = sequence[i] }
                val others = (1..n).filter { (it % 2 == 1) != odd }.toMutableList()
                rng.shuffle(others)
                var k = 0
                for (c in 0 until n) if (numbers[c] == 0) numbers[c] = others[k++]
            }
            else -> {
                val count = path.size
                path.forEachIndexed { i, c -> numbers[c] = i + 1 }
                if (variant == "desc") {
                    trail = path.reversedArray()
                    sequence = IntArray(count) { count - it }
                } else {
                    trail = path
                    sequence = IntArray(count) { it + 1 }
                }
            }
        }
        val hidden = BooleanArray(n)
        var solverNodes = 0L
        if (variant == "hidden") {
            val share = when (tier) {
                Difficulty.EXPERT -> 0.35
                Difficulty.MASTER -> 0.45
                else -> 0.55
            }
            val total = path.size
            val visible = numbers.copyOf()
            val goal = (share * total).toInt()
            var removed = 0
            for (c in rng.shuffled(path.toList())) {
                if (removed >= goal) break
                val v = visible[c]
                if (v == 1 || v == total) continue
                visible[c] = 0
                if (HidatoSolver(size, blocked, visible, total).count(2, Budget(200_000)) == 1) {
                    hidden[c] = true
                    removed++
                } else {
                    visible[c] = v
                }
            }
            val b = Budget(2_000_000)
            HidatoSolver(size, blocked, visible, total).count(2, b)
            solverNodes = b.used
        }
        val len = sequence.size
        val moveLimit = if (variant == "moves") len - 1 + when (tier) {
            Difficulty.MEDIUM -> 8
            Difficulty.HARD -> 6
            Difficulty.EXPERT -> 5
            Difficulty.MASTER -> 4
            else -> 3
        } else null
        val perStep = when (tier) {
            Difficulty.BEGINNER, Difficulty.EASY -> 2.2
            Difficulty.NORMAL, Difficulty.MEDIUM -> 1.8
            Difficulty.HARD, Difficulty.EXPERT -> 1.5
            else -> 1.2
        }
        val timeLimit = if (variant == "timer") (len * perStep + 5).toInt() else null
        val memorize = if (variant == "memory") (len * 0.3).toInt().coerceIn(4, 16) else null
        val lives = if (variant == "memory") 3 else null
        val variantBonus = when (variant) {
            "asc" -> 0.0
            "odd", "even", "desc" -> 6.0
            "obstacles", "moves" -> 9.0
            "timer" -> 12.0
            "memory" -> 22.0
            else -> 18.0 + 3 * ln(1.0 + solverNodes)
        }
        val rating = (16 * ln(len.toDouble()) - 22 + variantBonus).toInt().coerceIn(1, 100)
        return TrailPuzzle(size, numbers, blocked, trail, sequence, variant, hidden, moveLimit, timeLimit, memorize, lives, tier, rating)
    }
}

data class TrailState(val trail: IntArray, val moves: Int = 0, val mistakes: Int = 0)

object TrailRules : GameRules<TrailPuzzle, TrailState> {
    override fun initialState(puzzle: TrailPuzzle) = TrailState(IntArray(0))

    /** The finger enters [cell] (touch down or drag). */
    fun enter(p: TrailPuzzle, s: TrailState, cell: Int): TrailState {
        if (cell !in 0 until p.size * p.size || p.blocked[cell]) return s
        val t = s.trail
        if (t.isEmpty()) {
            return if (cell == p.startCell) s.copy(trail = intArrayOf(cell), moves = s.moves + 1)
            else s.copy(mistakes = s.mistakes + 1, moves = s.moves + 1)
        }
        val head = t.last()
        if (cell == head) return s
        if (t.size >= 2 && cell == t[t.size - 2]) return s.copy(trail = t.copyOf(t.size - 1), moves = s.moves + 1)
        val idx = t.indexOf(cell)
        if (idx >= 0) return s.copy(trail = t.copyOf(idx + 1), moves = s.moves + 1)
        if (!p.grid.adjacent8(head, cell) || t.size >= p.length) return s
        val expected = p.sequence[t.size]
        val accepted = if (p.hidden[cell]) true else p.numbers[cell] == expected
        // Hidden cells are tentative: they take the expected number and are checked at the end.
        return if (accepted) s.copy(trail = t + cell, moves = s.moves + 1) else s.copy(mistakes = s.mistakes + 1, moves = s.moves + 1)
    }

    /** Number the player sees on a trail cell (hidden cells show the number they were given). */
    fun shownNumber(p: TrailPuzzle, s: TrailState, cell: Int): Int? {
        val i = s.trail.indexOf(cell)
        if (i >= 0) return p.sequence[i]
        return if (p.hidden[cell]) null else p.numbers[cell]
    }

    override fun isSolved(puzzle: TrailPuzzle, state: TrailState): Boolean = validate(puzzle, state.trail)

    fun validate(p: TrailPuzzle, trail: IntArray): Boolean {
        if (trail.size != p.length) return false
        val seen = HashSet<Int>()
        for (i in trail.indices) {
            val c = trail[i]
            if (p.blocked[c] || !seen.add(c)) return false
            if (i > 0 && !p.grid.adjacent8(trail[i - 1], c)) return false
            if (p.numbers[c] != p.sequence[i]) return false
        }
        return true
    }

    override fun isFailed(puzzle: TrailPuzzle, state: TrailState): Boolean {
        if (isSolved(puzzle, state)) return false
        if (puzzle.moveLimit != null && state.moves > puzzle.moveLimit) return true
        if (puzzle.lives != null && state.mistakes >= puzzle.lives) return true
        return false
    }

    override fun progress(puzzle: TrailPuzzle, state: TrailState) = state.trail.size.toFloat() / puzzle.length
    override fun moves(state: TrailState) = state.moves
    override fun mistakes(state: TrailState) = state.mistakes

    override fun hint(puzzle: TrailPuzzle, state: TrailState): Hint<TrailState>? {
        if (isSolved(puzzle, state)) return null
        var k = 0
        while (k < state.trail.size && state.trail[k] == puzzle.trail[k]) k++
        val end = minOf(puzzle.length, maxOf(k, 1) + 2)
        val text = if (k < state.trail.size) "The trail went wrong after ${puzzle.sequence[maxOf(k - 1, 0)]}; it has been corrected." else "The next numbers are here."
        return Hint(state.copy(trail = puzzle.trail.copyOf(end)), text, puzzle.trail.copyOfRange(minOf(k, end), end).toList())
    }

    override fun encode(state: TrailState) = Codec.encode(mapOf("t" to Codec.ints(state.trail), "m" to "${state.moves}", "e" to "${state.mistakes}"))

    override fun decode(puzzle: TrailPuzzle, data: String): TrailState? {
        val f = Codec.decode(data)
        val trail = Codec.ints(f["t"]) ?: return null
        if (trail.any { it !in 0 until puzzle.size * puzzle.size }) return null
        return TrailState(trail, f["m"]?.toIntOrNull() ?: 0, f["e"]?.toIntOrNull() ?: 0)
    }
}

class NumberTrailEngine : PuzzleEngine<TrailPuzzle, TrailState> {
    override val modeId = "number_trail"
    override val rules = TrailRules
    override val variants = listOf(
        Variant("mixed", "Mixed", "The career mix: new variations unlock as you climb."),
        Variant("asc", "Ascending", "1, 2, 3 … every number in order."),
        Variant("odd", "Odd only", "1, 3, 5 … step only on odd numbers.", Difficulty.EASY),
        Variant("even", "Even only", "2, 4, 6 … step only on even numbers.", Difficulty.EASY),
        Variant("desc", "Descending", "Count down from the largest number to 1.", Difficulty.NORMAL),
        Variant("obstacles", "Obstacles", "Rocks block some cells; the trail goes around them.", Difficulty.MEDIUM),
        Variant("moves", "Move limit", "Every cell you enter costs a move, including mistakes and backtracking.", Difficulty.MEDIUM),
        Variant("timer", "Countdown", "Finish the trail before the clock runs out.", Difficulty.HARD),
        Variant("memory", "Memory", "Memorise the board; the numbers disappear before you start. Three lives.", Difficulty.HARD),
        Variant("hidden", "Hidden numbers", "Some numbers are blank. Deduce the only trail that fits.", Difficulty.EXPERT),
    )

    override fun generate(spec: LevelSpec) = TrailGenerator.generate(spec.difficulty, spec.progress, spec.variant, Rng(spec.seed))

    override fun info(puzzle: TrailPuzzle) = PuzzleInfo(
        fingerprint = Fingerprint.grid(puzzle.size, puzzle.size, IntArray(puzzle.size * puzzle.size) { if (puzzle.hidden[it]) -2 else puzzle.numbers[it] }, extra = "trail/${puzzle.variant}"),
        rating = puzzle.rating,
        sizeLabel = "${puzzle.size}×${puzzle.size}",
        variantId = puzzle.variant,
        variantLabel = variants.firstOrNull { it.id == puzzle.variant }?.label ?: puzzle.variant,
        mechanics = listOf(puzzle.variant),
        timeLimitSeconds = puzzle.timeLimitSeconds,
        moveLimit = puzzle.moveLimit,
    )

    override fun verify(puzzle: TrailPuzzle): Boolean {
        if (!TrailRules.validate(puzzle, puzzle.trail)) return false
        // Every number appears exactly once on the open cells.
        val shown = puzzle.numbers.filterIndexed { i, _ -> !puzzle.blocked[i] }.sorted()
        if (shown != (1..shown.size).toList()) return false
        if (puzzle.variant == "hidden") {
            val visible = IntArray(puzzle.numbers.size) { if (puzzle.hidden[it]) 0 else puzzle.numbers[it] }
            return HidatoSolver(puzzle.size, puzzle.blocked, visible, puzzle.length).count(2, Budget(20_000_000)) == 1
        }
        return true
    }
}
