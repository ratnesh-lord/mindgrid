package com.mindgrid.engine.colorsort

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
import kotlin.math.ln

/**
 * Color Sort: pour the top run of same-coloured blocks from one tube onto another tube that is empty or whose
 * top block has the same colour, as far as there is room. Finish with every tube empty or full of one colour.
 * Every level is solved by the generator's search before it is shown.
 */
class SortPuzzle(
    /** Tubes listed bottom → top. */
    val tubes: List<IntArray>,
    val capacity: Int,
    val colors: Int,
    /** A winning sequence of pours (from, to). */
    val solution: List<IntArray>,
    val difficulty: Difficulty,
    val rating: Int,
)

data class SortState(val tubes: List<IntArray>, val moves: Int = 0, val invalid: Int = 0)

object SortLogic {
    fun pour(tubes: List<IntArray>, capacity: Int, from: Int, to: Int): List<IntArray>? {
        if (from == to) return null
        val a = tubes[from]
        val b = tubes[to]
        if (a.isEmpty() || b.size >= capacity) return null
        val color = a.last()
        if (b.isNotEmpty() && b.last() != color) return null
        var run = 0
        while (run < a.size && a[a.size - 1 - run] == color) run++
        val amount = minOf(run, capacity - b.size)
        val out = tubes.toMutableList()
        out[from] = a.copyOf(a.size - amount)
        out[to] = b + IntArray(amount) { color }
        return out
    }

    fun solved(tubes: List<IntArray>, capacity: Int) = tubes.all { t -> t.isEmpty() || (t.size == capacity && t.all { it == t[0] }) }

    private fun key(tubes: List<IntArray>) = tubes.map { it.joinToString(",") }.sorted().joinToString("|")

    /** Depth-first search with memoised positions. Returns a winning list of pours, or null. */
    fun solve(start: List<IntArray>, capacity: Int, budget: Budget = Budget(60_000)): List<IntArray>? {
        val seen = HashSet<String>()
        val moves = ArrayList<IntArray>()
        fun dfs(tubes: List<IntArray>): Boolean {
            if (solved(tubes, capacity)) return true
            if (!budget.tick()) return false
            if (!seen.add(key(tubes))) return false
            val candidates = ArrayList<Pair<IntArray, List<IntArray>>>()
            for (from in tubes.indices) {
                val a = tubes[from]
                if (a.isEmpty()) continue
                if (a.size == capacity && a.all { it == a[0] }) continue
                val uniform = a.all { it == a[0] }
                var emptyTried = false
                for (to in tubes.indices) {
                    if (to == from) continue
                    val b = tubes[to]
                    if (b.isEmpty()) {
                        if (uniform || emptyTried) continue // pointless or symmetric
                        emptyTried = true
                    }
                    val next = pour(tubes, capacity, from, to) ?: continue
                    candidates += intArrayOf(from, to) to next
                }
            }
            // Prefer pours onto matching colours over pours into empty tubes.
            candidates.sortBy { (m, _) -> if (tubes[m[1]].isEmpty()) 1 else 0 }
            for ((m, next) in candidates) {
                moves += m
                if (dfs(next)) return true
                moves.removeAt(moves.size - 1)
            }
            return false
        }
        return if (dfs(start)) moves.toList() else null
    }
}

object SortGenerator {
    fun generate(tier: Difficulty, rng: Rng): SortPuzzle {
        val (colors, empties) = when (tier) {
            Difficulty.BEGINNER -> 3 to 2
            Difficulty.EASY -> 4 to 2
            Difficulty.NORMAL -> 5 to 2
            Difficulty.MEDIUM -> 6 to 2
            Difficulty.HARD -> 7 to 2
            Difficulty.EXPERT -> 8 to 2
            Difficulty.MASTER -> 9 to 2
            Difficulty.INSANE -> 11 to 2
        }
        val capacity = 4
        repeat(60) {
            val balls = (0 until colors).flatMap { c -> List(capacity) { c } }.toMutableList()
            rng.shuffle(balls)
            val tubes = (0 until colors).map { t -> balls.subList(t * capacity, (t + 1) * capacity).toIntArray() } + List(empties) { IntArray(0) }
            if (SortLogic.solved(tubes, capacity)) return@repeat
            val budget = Budget(80_000)
            val solution = SortLogic.solve(tubes, capacity, budget) ?: return@repeat
            val score = 18 * ln(colors.toDouble()) - 10 + 0.6 * solution.size + 2 * ln(1.0 + budget.used)
            return SortPuzzle(tubes, capacity, colors, solution, tier, score.toInt().coerceIn(1, 100))
        }
        // Fallback: a nearly sorted rack (always solvable by construction).
        val tubes = (0 until colors).map { IntArray(capacity) { _ -> it } }.toMutableList<IntArray>()
        tubes[0] = intArrayOf(0, 0, 0, 1)
        tubes[1] = intArrayOf(1, 1, 1, 0)
        val all = tubes + List(empties) { IntArray(0) }
        return SortPuzzle(all, capacity, colors, SortLogic.solve(all, capacity)!!, tier, 5)
    }
}

object SortRules : GameRules<SortPuzzle, SortState> {
    override fun initialState(puzzle: SortPuzzle) = SortState(puzzle.tubes)

    fun pour(p: SortPuzzle, s: SortState, from: Int, to: Int): SortState {
        val next = SortLogic.pour(s.tubes, p.capacity, from, to) ?: return s.copy(invalid = s.invalid + 1)
        return s.copy(tubes = next, moves = s.moves + 1)
    }

    override fun isSolved(puzzle: SortPuzzle, state: SortState) = SortLogic.solved(state.tubes, puzzle.capacity)
    override fun progress(puzzle: SortPuzzle, state: SortState): Float =
        state.tubes.count { t -> t.size == puzzle.capacity && t.all { it == t[0] } }.toFloat() / puzzle.colors
    override fun moves(state: SortState) = state.moves
    override fun mistakes(state: SortState) = state.invalid

    override fun hint(puzzle: SortPuzzle, state: SortState): Hint<SortState>? {
        if (isSolved(puzzle, state)) return null
        val plan = SortLogic.solve(state.tubes, puzzle.capacity, Budget(120_000))
            ?: return Hint(state, "This position is stuck. Undo a few pours and try another order.")
        val (from, to) = plan[0].let { it[0] to it[1] }
        return Hint(pour(puzzle, state, from, to), "Pour tube ${from + 1} into tube ${to + 1}.", listOf(from, to))
    }

    override fun encode(state: SortState) = Codec.encode(mapOf("t" to Codec.intLists(state.tubes), "m" to "${state.moves}", "e" to "${state.invalid}"))

    override fun decode(puzzle: SortPuzzle, data: String): SortState? {
        val f = Codec.decode(data)
        val tubes = Codec.intLists(f["t"]) ?: return null
        if (tubes.size != puzzle.tubes.size || tubes.any { it.size > puzzle.capacity }) return null
        return SortState(tubes, f["m"]?.toIntOrNull() ?: 0, f["e"]?.toIntOrNull() ?: 0)
    }
}

class ColorSortEngine : PuzzleEngine<SortPuzzle, SortState> {
    override val modeId = "color_sort"
    override val rules = SortRules
    override val variants = listOf(Variant("classic", "Classic", "Sort every colour into its own tube."))

    override fun generate(spec: LevelSpec) = SortGenerator.generate(spec.difficulty, Rng(spec.seed))

    override fun info(puzzle: SortPuzzle) = PuzzleInfo(
        fingerprint = Fingerprint.text("sort/" + puzzle.tubes.map { t -> t.joinToString(",") }.sorted().joinToString("|")),
        rating = puzzle.rating,
        sizeLabel = "${puzzle.colors} colours",
        variantId = "classic",
        variantLabel = "Classic",
    )

    override fun verify(puzzle: SortPuzzle): Boolean {
        var tubes = puzzle.tubes
        for (m in puzzle.solution) tubes = SortLogic.pour(tubes, puzzle.capacity, m[0], m[1]) ?: return false
        return SortLogic.solved(tubes, puzzle.capacity) && puzzle.tubes.flatMap { it.toList() }.groupingBy { it }.eachCount().values.all { it == puzzle.capacity }
    }
}
