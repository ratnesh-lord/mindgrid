package com.mindgrid.engine.numberpath

import com.mindgrid.engine.core.Budget
import com.mindgrid.engine.core.Codec
import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.Fingerprint
import com.mindgrid.engine.core.GameRules
import com.mindgrid.engine.core.Grid
import com.mindgrid.engine.core.Hint
import com.mindgrid.engine.core.LevelSpec
import com.mindgrid.engine.core.Progression
import com.mindgrid.engine.core.PuzzleEngine
import com.mindgrid.engine.core.PuzzleInfo
import com.mindgrid.engine.core.Rng
import com.mindgrid.engine.core.Variant
import kotlin.math.ln

/**
 * Number Path (sum path): draw a path from the start cell to the goal cell through orthogonally adjacent
 * cells, never revisiting a cell, so that the numbers on the path (both ends included) add up exactly to the
 * target. Later boards add blocked cells and star cells the path must pass through, on bigger boards with
 * longer paths and fewer alternative routes.
 */
class SumPathPuzzle(
    val w: Int,
    val h: Int,
    val values: IntArray,
    val blocked: BooleanArray,
    val start: Int,
    val end: Int,
    val target: Int,
    val stars: Set<Int>,
    val solution: IntArray,
    /** Number of different valid paths (capped at [SumPathGenerator.CAP]). */
    val solutionCount: Int,
    val difficulty: Difficulty,
    val rating: Int,
) {
    val grid = Grid.of(w, h)
}

object SumPathSolver {
    /** Counts valid paths up to [cap]; returns -1 if the budget ran out first. */
    fun count(p: SumPathPuzzle, cap: Int, budget: Budget = Budget(400_000)): Int =
        count(p.w, p.h, p.values, p.blocked, p.start, p.end, p.target, p.stars, cap, budget)

    fun count(w: Int, h: Int, values: IntArray, blocked: BooleanArray, start: Int, end: Int, target: Int, stars: Set<Int>, cap: Int, budget: Budget): Int {
        val grid = Grid.of(w, h)
        val allPositive = values.indices.all { blocked[it] || values[it] > 0 }
        val visited = BooleanArray(w * h)
        var found = 0
        fun dfs(cell: Int, sum: Int, starsSeen: Int): Boolean {
            if (!budget.tick()) return true
            if (cell == end) {
                if (sum == target && starsSeen == stars.size) {
                    found++
                    return found >= cap
                }
                return false
            }
            // With positive numbers every further cell adds at least 1: prune on the shortest remaining distance.
            if (allPositive && sum + (grid.manhattan(cell, end) - 1) + values[end] > target) return false
            for (nb in grid.n4[cell]) {
                if (blocked[nb] || visited[nb]) continue
                visited[nb] = true
                val stop = dfs(nb, sum + values[nb], starsSeen + if (nb in stars) 1 else 0)
                visited[nb] = false
                if (stop) return true
            }
            return false
        }
        visited[start] = true
        dfs(start, values[start], if (start in stars) 1 else 0)
        return if (found < cap && budget.exhausted) -1 else found
    }
}

object SumPathGenerator {
    const val CAP = 40

    private class Params(val w: Int, val h: Int, val minLen: Int, val maxLen: Int, val blocked: Int, val negatives: Boolean, val stars: Int, val maxSolutions: Int)

    private fun params(tier: Difficulty, t: Double): Params = when (tier) {
        Difficulty.BEGINNER -> Params(4, 4, 5, 7, 0, false, 0, 30)
        Difficulty.EASY -> Params(5, 5, 7, 9, 0, false, 0, 16)
        Difficulty.NORMAL -> Params(5, 5, 9, 11, 2, false, 0, 10)
        Difficulty.MEDIUM -> Params(6, 6, 10, 13, 3, false, 1, 8)
        Difficulty.HARD -> Params(6, 6, 12, 15, 3, false, 2, 6)
        Difficulty.EXPERT -> Params(7, 7, 14, 17, 4, false, 2, 5)
        Difficulty.MASTER -> Params(7, 7, 15, 19, 4, false, 3, 4)
        Difficulty.INSANE -> Progression.lerp(7, 8, t).let { Params(it, it, 17, 22, 5, false, 3, 3) }
    }

    fun generate(tier: Difficulty, progress: Double, rng: Rng): SumPathPuzzle {
        val p = params(tier, progress)
        val n = p.w * p.h
        val grid = Grid.of(p.w, p.h)
        var best: SumPathPuzzle? = null
        repeat(24) { attempt ->
            val len = rng.between(p.minLen, p.maxLen)
            val path = randomPath(grid, len, rng) ?: return@repeat
            val onPath = path.toSet()
            val blocked = BooleanArray(n)
            for (c in rng.shuffled((0 until n).filter { it !in onPath }).take(p.blocked)) blocked[c] = true
            val values = IntArray(n) { if (blocked[it]) 0 else value(rng, p.negatives) }
            // Start and goal show positive numbers so the first and last steps read naturally.
            values[path.first()] = rng.between(1, 9)
            values[path.last()] = rng.between(1, 9)
            val stars = rng.shuffled(path.drop(2).dropLast(2)).take(p.stars).toSet()
            val target = path.sumOf { values[it] }
            val count = SumPathSolver.count(p.w, p.h, values, blocked, path.first(), path.last(), target, stars, CAP, Budget(300_000))
            if (count < 1) return@repeat
            val nodes = Budget(400_000).also { SumPathSolver.count(p.w, p.h, values, blocked, path.first(), path.last(), target, stars, CAP, it) }.used
            val score = 14 * ln(len.toDouble()) - 18 + 10 * ln(1.0 + nodes) / 3 - 4 * ln(count.toDouble()) +
                (if (p.negatives) 8 else 0) + 4 * stars.size
            val puzzle = SumPathPuzzle(p.w, p.h, values, blocked, path.first(), path.last(), target, stars, path, count, tier, score.toInt().coerceIn(1, 100))
            if (count <= p.maxSolutions) return puzzle
            if (best == null || count < best!!.solutionCount) best = puzzle
            if (attempt > 20 && best != null) return best!!
        }
        return best ?: generate(if (tier == Difficulty.BEGINNER) tier else Difficulty.entries[tier.ordinal - 1], progress, rng)
    }

    private fun value(rng: Rng, negatives: Boolean): Int =
        if (negatives && rng.chance(0.22)) -rng.between(1, 5) else rng.between(1, 9)

    /** Random self-avoiding walk of exactly [len] cells. */
    private fun randomPath(grid: Grid, len: Int, rng: Rng): IntArray? {
        repeat(40) {
            val path = ArrayList<Int>()
            val used = BooleanArray(grid.size)
            var cur = rng.nextInt(grid.size)
            path += cur
            used[cur] = true
            while (path.size < len) {
                val options = grid.n4[cur].filter { !used[it] }
                if (options.isEmpty()) break
                // Prefer cells with fewer free neighbours to avoid trapping the walk, with randomness.
                cur = options.minByOrNull { o -> grid.n4[o].count { !used[it] } + rng.nextDouble() * 2.5 }!!
                path += cur
                used[cur] = true
            }
            if (path.size == len && grid.manhattan(path.first(), path.last()) >= 2) return path.toIntArray()
        }
        return null
    }
}

data class SumPathState(val path: IntArray, val moves: Int = 0, val mistakes: Int = 0)

object SumPathRules : GameRules<SumPathPuzzle, SumPathState> {
    override fun initialState(puzzle: SumPathPuzzle) = SumPathState(IntArray(0))

    fun sum(p: SumPathPuzzle, path: IntArray) = path.sumOf { p.values[it] }

    fun enter(p: SumPathPuzzle, s: SumPathState, cell: Int): SumPathState {
        if (cell !in 0 until p.w * p.h || p.blocked[cell]) return s
        val t = s.path
        if (t.isEmpty()) return if (cell == p.start) s.copy(path = intArrayOf(cell), moves = s.moves + 1) else s
        val head = t.last()
        if (cell == head) return s
        val idx = t.indexOf(cell)
        if (idx >= 0) return s.copy(path = t.copyOf(idx + 1), moves = s.moves + 1)
        if (head == p.end || !p.grid.adjacent4(head, cell)) return s
        val next = t + cell
        val wrongFinish = cell == p.end && !validate(p, next)
        return s.copy(path = next, moves = s.moves + 1, mistakes = s.mistakes + if (wrongFinish) 1 else 0)
    }

    override fun isSolved(puzzle: SumPathPuzzle, state: SumPathState) = validate(puzzle, state.path)

    fun validate(p: SumPathPuzzle, path: IntArray): Boolean {
        if (path.isEmpty() || path.first() != p.start || path.last() != p.end) return false
        val seen = HashSet<Int>()
        for (i in path.indices) {
            if (p.blocked[path[i]] || !seen.add(path[i])) return false
            if (i > 0 && !p.grid.adjacent4(path[i - 1], path[i])) return false
        }
        return sum(p, path) == p.target && p.stars.all { it in seen }
    }

    override fun progress(puzzle: SumPathPuzzle, state: SumPathState): Float =
        (sum(puzzle, state.path).toFloat() / puzzle.target.coerceAtLeast(1)).coerceIn(0f, 1f)

    override fun moves(state: SumPathState) = state.moves
    override fun mistakes(state: SumPathState) = state.mistakes

    override fun hint(puzzle: SumPathPuzzle, state: SumPathState): Hint<SumPathState>? {
        if (isSolved(puzzle, state)) return null
        val sol = puzzle.solution
        var k = 0
        while (k < state.path.size && k < sol.size && state.path[k] == sol[k]) k++
        val end = minOf(sol.size, maxOf(k, 1) + 2)
        val text = if (k < state.path.size) "That route can't make ${puzzle.target}; it has been trimmed back." else "This way keeps the total on track."
        return Hint(state.copy(path = sol.copyOf(end), moves = state.moves + 1), text, sol.copyOfRange(minOf(k, end), end).toList())
    }

    override fun encode(state: SumPathState) = Codec.encode(mapOf("p" to Codec.ints(state.path), "m" to "${state.moves}", "e" to "${state.mistakes}"))

    override fun decode(puzzle: SumPathPuzzle, data: String): SumPathState? {
        val f = Codec.decode(data)
        val path = Codec.ints(f["p"]) ?: return null
        if (path.any { it !in 0 until puzzle.w * puzzle.h }) return null
        return SumPathState(path, f["m"]?.toIntOrNull() ?: 0, f["e"]?.toIntOrNull() ?: 0)
    }
}

class NumberPathEngine : PuzzleEngine<SumPathPuzzle, SumPathState> {
    override val modeId = "number_path"
    override val rules = SumPathRules
    override val variants = listOf(Variant("classic", "Sum path", "Reach the goal with a path whose numbers add up to the target."))

    override fun generate(spec: LevelSpec) = SumPathGenerator.generate(spec.difficulty, spec.progress, Rng(spec.seed))

    override fun info(puzzle: SumPathPuzzle) = PuzzleInfo(
        fingerprint = Fingerprint.grid(puzzle.w, puzzle.h, IntArray(puzzle.w * puzzle.h) { i ->
            if (puzzle.blocked[i]) -99 else puzzle.values[i] * 4 + (if (i == puzzle.start) 1 else 0) + (if (i == puzzle.end) 2 else 0) + (if (i in puzzle.stars) 3 else 0)
        }, extra = "sum/${puzzle.target}"),
        rating = puzzle.rating,
        sizeLabel = "${puzzle.w}×${puzzle.h}",
        variantId = "classic",
        variantLabel = "Sum path",
        mechanics = buildList {
            if (puzzle.blocked.any { it }) add("blocked")
            if (puzzle.values.any { it < 0 }) add("negatives")
            if (puzzle.stars.isNotEmpty()) add("stars")
        },
    )

    override fun verify(puzzle: SumPathPuzzle): Boolean =
        SumPathRules.validate(puzzle, puzzle.solution) && SumPathSolver.count(puzzle, 1, Budget(5_000_000)) == 1
}
