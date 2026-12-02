package com.mindgrid.engine.zip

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
 * Zip: draw one path from 1 through 2, 3 … to the last number, moving between orthogonally adjacent cells,
 * never crossing a wall and never visiting a cell twice.
 *  - ALL_CELLS (the LinkedIn rule): the path must also fill every cell.
 *  - CHECKPOINTS: only the numbers matter (beginner boards).
 *  - MANDATORY: every dotted cell must be visited as well.
 */
enum class ZipCoverage { CHECKPOINTS, ALL_CELLS, MANDATORY }

class ZipPuzzle(
    val w: Int,
    val h: Int,
    /** Board shape: false marks a hole that is not part of the board. */
    val active: BooleanArray,
    /** Walls as edge keys, see [edge]. */
    val walls: Set<Int>,
    /** checkpoints[k] is the cell holding number k + 1. */
    val checkpoints: IntArray,
    val mandatory: BooleanArray,
    val coverage: ZipCoverage,
    /** A full solution path through every active cell. */
    val solution: IntArray,
    val timeLimitSeconds: Int?,
    val unique: Boolean,
    val difficulty: Difficulty,
    val rating: Int,
) {
    val grid = Grid.of(w, h)
    val numberAt = IntArray(w * h).also { arr -> checkpoints.forEachIndexed { k, c -> arr[c] = k + 1 } }
    val activeCount = active.count { it }
    val last get() = checkpoints.size

    /** Passable neighbours: active, adjacent and not separated by a wall. */
    val neighbours: Array<IntArray> = Array(w * h) { i ->
        if (!active[i]) IntArray(0) else grid.n4[i].filter { active[it] && edge(i, it) !in walls }.toIntArray()
    }

    fun canStep(a: Int, b: Int) = b in neighbours[a]

    companion object {
        fun edge(a: Int, b: Int): Int = if (a < b) a * 4096 + b else b * 4096 + a
    }
}

/** Exact solver for full-coverage boards (counts Hamiltonian paths that respect the numbers). */
class ZipSolver(private val p: ZipPuzzle) {
    private val n = p.w * p.h
    private val visited = BooleanArray(n)
    private val path = IntArray(p.activeCount)
    private val end = p.checkpoints.last()
    private var found = 0
    private var limit = 2
    private lateinit var budget: Budget
    val solutions = ArrayList<IntArray>()
    private val stack = IntArray(n)
    private val seen = BooleanArray(n)

    fun count(limit: Int = 2, budget: Budget = Budget(300_000)): Int {
        this.limit = limit
        this.budget = budget
        found = 0
        solutions.clear()
        visited.fill(false)
        val start = p.checkpoints[0]
        visited[start] = true
        path[0] = start
        dfs(start, 1, 2)
        return if (found < limit && budget.exhausted) -1 else found
    }

    private fun dfs(head: Int, depth: Int, next: Int): Boolean {
        if (!budget.tick()) return true
        if (depth == p.activeCount) {
            if (head == end && next == p.last + 1) {
                found++
                solutions += path.copyOf()
                return found >= limit
            }
            return false
        }
        if (head == end) return false
        if (!feasible(head)) return false
        for (nb in p.neighbours[head]) {
            if (visited[nb]) continue
            val num = p.numberAt[nb]
            if (num != 0 && num != next) continue
            visited[nb] = true
            path[depth] = nb
            if (dfs(nb, depth + 1, if (num != 0) next + 1 else next)) return true
            visited[nb] = false
        }
        return false
    }

    /** Unvisited cells must stay connected to the head, and only the end cell may be a dead end. */
    private fun feasible(head: Int): Boolean {
        var remaining = 0
        for (i in 0 until n) {
            if (!p.active[i] || visited[i]) continue
            remaining++
            var free = 0
            for (m in p.neighbours[i]) if (!visited[m] || m == head) free++
            if (i == end) {
                if (free < 1) return false
            } else if (free < 2) return false
        }
        if (remaining == 0) return true
        seen.fill(false)
        var top = 0
        var reached = 0
        for (m in p.neighbours[head]) if (!visited[m] && !seen[m]) {
            seen[m] = true
            stack[top++] = m
        }
        while (top > 0) {
            val v = stack[--top]
            reached++
            for (m in p.neighbours[v]) if (!visited[m] && !seen[m]) {
                seen[m] = true
                stack[top++] = m
            }
        }
        return reached == remaining
    }
}

object ZipGenerator {
    private class Params(
        val w: Int, val h: Int, val coverage: ZipCoverage, val checkpoints: Int, val walls: Int,
        val shapeChance: Double, val timed: Boolean,
    )

    private fun params(tier: Difficulty, t: Double, variant: String, rng: Rng): Params {
        val timed = variant == "timed" || (variant == "mixed" && tier >= Difficulty.EXPERT && rng.chance(0.25))
        val mandatory = variant == "mandatory" || (variant == "mixed" && tier >= Difficulty.HARD && rng.chance(0.25))
        val classic = variant == "classic"
        fun cov(default: ZipCoverage) = when {
            mandatory -> ZipCoverage.MANDATORY
            classic -> ZipCoverage.ALL_CELLS
            else -> default
        }
        return when (tier) {
            Difficulty.BEGINNER -> Params(5, 5, cov(ZipCoverage.CHECKPOINTS), Progression.lerp(7, 6, t), 0, 0.0, timed)
            Difficulty.EASY -> Params(6, 6, cov(ZipCoverage.ALL_CELLS), Progression.lerp(11, 9, t), 0, 0.0, timed)
            Difficulty.NORMAL -> Params(6, 6, cov(ZipCoverage.ALL_CELLS), Progression.lerp(9, 7, t), 2, 0.1, timed)
            Difficulty.MEDIUM -> Params(7, 7, cov(ZipCoverage.ALL_CELLS), Progression.lerp(10, 8, t), 3, 0.25, timed)
            Difficulty.HARD -> Params(7, 7, cov(ZipCoverage.ALL_CELLS), Progression.lerp(8, 7, t), 4, 0.3, timed)
            Difficulty.EXPERT -> Params(8, 8, cov(ZipCoverage.ALL_CELLS), Progression.lerp(10, 8, t), 5, 0.35, timed)
            Difficulty.MASTER -> Params(8, 8, cov(ZipCoverage.ALL_CELLS), Progression.lerp(8, 7, t), 6, 0.4, timed)
            Difficulty.INSANE -> Params(9, 9, cov(ZipCoverage.ALL_CELLS), Progression.lerp(10, 8, t), 8, 0.45, timed)
        }
    }

    fun generate(tier: Difficulty, progress: Double, variant: String, rng: Rng): ZipPuzzle {
        val p = params(tier, progress, variant, rng)
        val n = p.w * p.h
        val grid = Grid.of(p.w, p.h)
        var active = BooleanArray(n) { true }
        var path: IntArray? = null
        if (rng.chance(p.shapeChance)) {
            val shaped = shapeMask(p.w, p.h, rng)
            if (shaped != null) {
                val nbs = grid.restricted(grid.n4, shaped)
                path = Paths.findHamiltonian(shaped, nbs, rng, 60_000)?.let { Paths.backbite(it, nbs, rng, 25 * n) }
                if (path != null) active = shaped
            }
        }
        if (path == null) {
            active = BooleanArray(n) { true }
            val start = if (rng.nextBoolean()) Paths.snake(p.w, p.h) else Paths.snakeVertical(p.w, p.h)
            path = Paths.backbite(start, grid.n4, rng, 30 * n)
        }
        val solution = path
        val count = solution.size
        val positions = sortedSetOf(0, count - 1)
        while (positions.size < p.checkpoints.coerceAtMost(count)) positions += spreadPosition(positions, count, rng)
        val walls = HashSet<Int>()
        val solutionEdges = HashSet<Int>()
        for (i in 1 until count) solutionEdges += ZipPuzzle.edge(solution[i - 1], solution[i])
        val candidateWalls = (0 until n).filter { active[it] }.flatMap { a -> grid.n4[a].filter { b -> b > a && active[b] }.map { b -> ZipPuzzle.edge(a, b) } }
            .filter { it !in solutionEdges }
        for (e in rng.shuffled(candidateWalls).take(p.walls)) walls += e
        val mandatory = BooleanArray(n)
        if (p.coverage == ZipCoverage.MANDATORY) {
            for (i in rng.shuffled(solution.indices.filter { it !in positions }).take(count / 6)) mandatory[solution[i]] = true
        }
        fun build(rating: Int, unique: Boolean) = ZipPuzzle(
            p.w, p.h, active, walls.toSet(), positions.map { solution[it] }.toIntArray(), mandatory, p.coverage, solution,
            if (p.timed) (count * timePerCell(tier)).toInt() else null, unique, tier, rating,
        )
        if (p.coverage != ZipCoverage.ALL_CELLS) {
            val sparsity = 1.0 - positions.size.toDouble() / count
            val bonus = if (p.coverage == ZipCoverage.MANDATORY) 15 + mandatory.count { it } else 0
            val rating = (9 * ln(count.toDouble()) - 25 + 25 * sparsity + walls.size + bonus).toInt().coerceIn(1, 100)
            return build(rating, false)
        }
        // Make the full-coverage solution unique: block divergences with walls or add numbers.
        var nodes = 0L
        repeat(80) {
            val puzzle = build(0, true)
            val solver = ZipSolver(puzzle)
            val budget = Budget(250_000)
            val r = solver.count(2, budget)
            nodes = budget.used
            if (r == 1) {
                val sparsity = 1.0 - positions.size.toDouble() / count
                val rating = (9 * ln(count.toDouble()) - 25 + 5 * ln(1.0 + nodes) + 25 * sparsity + walls.size).toInt().coerceIn(1, 100)
                return build(rating, true)
            }
            val alt = solver.solutions.firstOrNull { !it.contentEquals(solution) }
            if (r == -1 || alt == null) {
                // Too ambiguous to search quickly: add a number in the longest gap.
                positions += spreadPosition(positions, count, rng)
                return@repeat
            }
            val i = alt.indices.first { alt[it] != solution[it] }
            if (rng.chance(0.55)) walls += ZipPuzzle.edge(alt[i - 1], alt[i]) else positions += i
        }
        // Fallback: number every cell along the solution, which is trivially unique.
        positions.addAll(solution.indices)
        return build(5, true)
    }

    /** A new checkpoint position inside the longest gap between existing ones. */
    private fun spreadPosition(positions: java.util.SortedSet<Int>, count: Int, rng: Rng): Int {
        val list = positions.toList()
        var bestStart = 0
        var bestLen = -1
        for (i in 1 until list.size) {
            val len = list[i] - list[i - 1]
            if (len > bestLen) {
                bestLen = len
                bestStart = list[i - 1]
            }
        }
        if (bestLen < 2) return (1 until count - 1).firstOrNull { it !in positions } ?: 1
        val lo = bestStart + maxOf(1, bestLen / 4)
        val hi = bestStart + bestLen - maxOf(1, bestLen / 4)
        return rng.between(lo, maxOf(lo, hi))
    }

    private fun timePerCell(tier: Difficulty): Double = when (tier) {
        Difficulty.BEGINNER, Difficulty.EASY -> 3.5
        Difficulty.NORMAL, Difficulty.MEDIUM -> 3.0
        Difficulty.HARD, Difficulty.EXPERT -> 2.6
        else -> 2.2
    }

    /** Irregular board shapes. Returns null when the shape cannot hold a Hamiltonian path (colour parity). */
    internal fun shapeMask(w: Int, h: Int, rng: Rng): BooleanArray? {
        val mask = BooleanArray(w * h) { true }
        when (rng.nextInt(4)) {
            0 -> { // holes
                repeat(rng.between(2, 3)) { mask[(rng.between(1, h - 2)) * w + rng.between(1, w - 2)] = false }
            }
            1 -> { // notched corners
                val k = rng.between(1, 2)
                for (corner in rng.shuffled(listOf(0, 1, 2, 3)).take(rng.between(2, 4))) {
                    for (r in 0 until k) for (c in 0 until k) {
                        val rr = if (corner / 2 == 0) r else h - 1 - r
                        val cc = if (corner % 2 == 0) c else w - 1 - c
                        mask[rr * w + cc] = false
                    }
                }
            }
            2 -> { // ring: a hole in the middle
                if (w < 7) return null
                for (r in h / 2 - 1..h / 2) for (c in w / 2 - 1..w / 2) mask[r * w + c] = false
            }
            else -> { // plus sign: remove all four corners
                val k = maxOf(1, w / 4)
                for (r in 0 until h) for (c in 0 until w) {
                    val inCornerR = r < k || r >= h - k
                    val inCornerC = c < k || c >= w - k
                    if (inCornerR && inCornerC) mask[r * w + c] = false
                }
            }
        }
        if (!Grid.of(w, h).isConnected(mask)) return null
        var black = 0
        var white = 0
        for (i in mask.indices) if (mask[i]) if ((i / w + i % w) % 2 == 0) black++ else white++
        if (kotlin.math.abs(black - white) > 1) return null
        return mask
    }
}

data class ZipState(val path: IntArray, val moves: Int = 0, val mistakes: Int = 0)

object ZipRules : GameRules<ZipPuzzle, ZipState> {
    override fun initialState(puzzle: ZipPuzzle) = ZipState(IntArray(0))

    /** The number the path must reach next (1-based). */
    fun nextNumber(p: ZipPuzzle, path: IntArray): Int = path.count { p.numberAt[it] != 0 } + 1

    /**
     * Moves the path's head to [cell] during a drag: starts at 1, extends to an adjacent free cell, steps back
     * onto the previous cell, or cuts the path when dragging back onto an earlier part of it.
     */
    fun dragTo(p: ZipPuzzle, s: ZipState, cell: Int): ZipState {
        if (cell !in 0 until p.w * p.h || !p.active[cell]) return s
        val path = s.path
        if (path.isEmpty()) {
            return if (p.numberAt[cell] == 1) s.copy(path = intArrayOf(cell), moves = s.moves + 1) else s
        }
        val head = path.last()
        if (cell == head) return s
        val idx = path.indexOf(cell)
        if (idx >= 0) return s.copy(path = path.copyOf(idx + 1), moves = s.moves + 1)
        if (head == p.checkpoints.last() && nextNumber(p, path) > p.last) return s
        if (!p.canStep(head, cell)) return s
        val num = p.numberAt[cell]
        if (num != 0 && num != nextNumber(p, path)) return s.copy(mistakes = s.mistakes + 1)
        return s.copy(path = path + cell, moves = s.moves + 1)
    }

    fun reset(s: ZipState) = s.copy(path = IntArray(0), moves = s.moves + 1)

    override fun isSolved(puzzle: ZipPuzzle, state: ZipState): Boolean = validate(puzzle, state.path)

    /** Full rule check of a finished path (used for completion and in tests). */
    fun validate(p: ZipPuzzle, path: IntArray): Boolean {
        if (path.isEmpty() || path[0] != p.checkpoints[0] || path.last() != p.checkpoints.last()) return false
        val seen = HashSet<Int>()
        var next = 1
        for (i in path.indices) {
            val c = path[i]
            if (!p.active[c] || !seen.add(c)) return false
            if (i > 0 && !p.canStep(path[i - 1], c)) return false
            val num = p.numberAt[c]
            if (num != 0) {
                if (num != next) return false
                next++
            }
        }
        if (next != p.last + 1) return false
        return when (p.coverage) {
            ZipCoverage.ALL_CELLS -> seen.size == p.activeCount
            ZipCoverage.MANDATORY -> p.mandatory.indices.all { !p.mandatory[it] || it in seen }
            ZipCoverage.CHECKPOINTS -> true
        }
    }

    override fun progress(puzzle: ZipPuzzle, state: ZipState): Float = when (puzzle.coverage) {
        ZipCoverage.ALL_CELLS -> state.path.size.toFloat() / puzzle.activeCount
        else -> (nextNumber(puzzle, state.path) - 1).toFloat() / puzzle.last
    }

    override fun moves(state: ZipState) = state.moves
    override fun mistakes(state: ZipState) = state.mistakes

    /** Keeps the part of the path that matches the solution and extends it to the next number. */
    override fun hint(puzzle: ZipPuzzle, state: ZipState): Hint<ZipState>? {
        if (isSolved(puzzle, state)) return null
        val sol = puzzle.solution
        var k = 0
        while (k < state.path.size && k < sol.size && state.path[k] == sol[k]) k++
        if (puzzle.coverage != ZipCoverage.ALL_CELLS && k == state.path.size && k > 0) {
            // Partial-coverage boards accept many routes: keep the player's path if it is still on track.
        }
        var end = maxOf(k, 1)
        while (end < sol.size && puzzle.numberAt[sol[end]] == 0) end++
        end = minOf(end + 1, sol.size)
        if (end - k > 6) end = k + 6
        val newPath = sol.copyOf(end)
        val message = if (k < state.path.size) "Your path left the solution here; it has been trimmed and extended." else "The path continues this way."
        return Hint(state.copy(path = newPath, moves = state.moves + 1), message, sol.copyOfRange(k.coerceAtMost(end), end).toList())
    }

    override fun encode(state: ZipState): String =
        Codec.encode(mapOf("p" to Codec.ints(state.path), "m" to state.moves.toString(), "e" to state.mistakes.toString()))

    override fun decode(puzzle: ZipPuzzle, data: String): ZipState? {
        val f = Codec.decode(data)
        val path = Codec.ints(f["p"]) ?: return null
        if (path.any { it !in 0 until puzzle.w * puzzle.h }) return null
        return ZipState(path, f["m"]?.toIntOrNull() ?: 0, f["e"]?.toIntOrNull() ?: 0)
    }
}

class ZipEngine : PuzzleEngine<ZipPuzzle, ZipState> {
    override val modeId = "zip"
    override val rules = ZipRules
    override val variants = listOf(
        Variant("mixed", "Mixed", "The career mix: classic boards with mandatory-cell and timed twists."),
        Variant("classic", "Fill the grid", "Connect the numbers in order and fill every cell."),
        Variant("mandatory", "Must-visit", "Connect the numbers in order and pass through every dotted cell.", Difficulty.NORMAL),
        Variant("timed", "Time attack", "Classic rules against the clock.", Difficulty.EASY),
    )

    override fun generate(spec: LevelSpec): ZipPuzzle {
        val variant = spec.variant?.takeIf { v -> variants.any { it.id == v } } ?: "mixed"
        return ZipGenerator.generate(spec.difficulty, spec.progress, variant, Rng(spec.seed))
    }

    override fun info(puzzle: ZipPuzzle): PuzzleInfo {
        val grid = IntArray(puzzle.w * puzzle.h) { i -> if (!puzzle.active[i]) -1 else puzzle.numberAt[i] * 2 + if (puzzle.mandatory[i]) 1 else 0 }
        val variantId = when {
            puzzle.timeLimitSeconds != null -> "timed"
            puzzle.coverage == ZipCoverage.MANDATORY -> "mandatory"
            else -> "classic"
        }
        return PuzzleInfo(
            fingerprint = Fingerprint.grid(puzzle.w, puzzle.h, grid, extra = "zip/${puzzle.walls.sorted()}"),
            rating = puzzle.rating,
            sizeLabel = "${puzzle.w}×${puzzle.h}",
            variantId = variantId,
            // Beginner boards only ask for the numbers in order; don't call them "Fill the grid".
            variantLabel = if (puzzle.coverage == ZipCoverage.CHECKPOINTS && puzzle.timeLimitSeconds == null) "Connect in order"
            else variants.first { it.id == variantId }.label,
            mechanics = buildList {
                when (puzzle.coverage) {
                    ZipCoverage.ALL_CELLS -> add("fill")
                    ZipCoverage.MANDATORY -> add("mandatory")
                    ZipCoverage.CHECKPOINTS -> add("checkpoints")
                }
                if (puzzle.walls.isNotEmpty()) add("walls")
                if (puzzle.activeCount < puzzle.w * puzzle.h) add("shapes")
                if (puzzle.timeLimitSeconds != null) add("timed")
            },
            timeLimitSeconds = puzzle.timeLimitSeconds,
        )
    }

    override fun verify(puzzle: ZipPuzzle): Boolean {
        if (puzzle.solution.size != puzzle.activeCount) return false
        if (!ZipRules.validate(puzzle, puzzle.solution)) return false
        if (!puzzle.unique) return true
        val solver = ZipSolver(puzzle)
        return solver.count(2, Budget(20_000_000)) == 1 && solver.solutions[0].contentEquals(puzzle.solution)
    }
}
