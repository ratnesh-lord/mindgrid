package com.mindgrid.engine.oneline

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
import kotlin.math.abs
import kotlin.math.ln

/**
 * One Line: trace every line of the figure in one continuous stroke without lifting your finger.
 * You may pass through a dot many times, but each line only once (double lines twice, and arrowed
 * lines only in the arrow's direction). The figure is generated as a random walk, so it always has a
 * valid stroke (an Euler trail).
 */
data class LineEdge(val a: Int, val b: Int, val times: Int, val directed: Boolean) {
    fun connects(x: Int, y: Int) = (a == x && b == y) || (a == y && b == x)
    fun allows(from: Int, to: Int) = if (directed) a == from && b == to else connects(from, to)
}

class OneLinePuzzle(
    val cols: Int,
    val rows: Int,
    val edges: List<LineEdge>,
    /** A valid stroke as a node sequence. */
    val solution: IntArray,
    val difficulty: Difficulty,
    val rating: Int,
) {
    val nodes: Set<Int> = edges.flatMap { listOf(it.a, it.b) }.toSet()
    val totalTraversals = edges.sumOf { it.times }
    fun edgeIndex(x: Int, y: Int): Int = edges.indexOfFirst { it.connects(x, y) }

    /** Nodes with an odd number of line ends: a stroke must start and end on them when there are two. */
    val oddNodes: List<Int> by lazy {
        nodes.filter { n -> edges.filter { it.a == n || it.b == n }.sumOf { it.times } % 2 == 1 }
    }
}

object OneLineGenerator {
    private class Params(val cols: Int, val rows: Int, val minLen: Int, val maxLen: Int, val doubles: Double, val directed: Double)

    private fun params(tier: Difficulty, t: Double): Params = when (tier) {
        Difficulty.BEGINNER -> Params(3, 3, 5, 7, 0.0, 0.0)
        Difficulty.EASY -> Params(4, 4, 8, 11, 0.0, 0.0)
        Difficulty.NORMAL -> Params(4, 4, Progression.lerp(10, 12, t), Progression.lerp(12, 15, t), 0.0, 0.0)
        Difficulty.MEDIUM -> Params(5, 5, 14, 18, 0.06, 0.0)
        Difficulty.HARD -> Params(5, 5, 17, 22, 0.1, 0.0)
        Difficulty.EXPERT -> Params(5, 6, 20, 26, 0.1, 0.12)
        Difficulty.MASTER -> Params(6, 6, 25, 32, 0.12, 0.15)
        Difficulty.INSANE -> Params(6, 7, Progression.lerp(30, 34, t), Progression.lerp(36, 42, t), 0.12, 0.18)
    }

    fun generate(tier: Difficulty, progress: Double, rng: Rng): OneLinePuzzle {
        val p = params(tier, progress)
        val grid = Grid.of(p.cols, p.rows)
        val target = rng.between(p.minLen, p.maxLen)
        var best: Pair<List<LineEdge>, IntArray>? = null
        repeat(30) {
            val result = walk(grid, target, p, rng)
            if (result != null && result.second.size - 1 >= p.minLen) return build(p, grid, result, tier)
            if (result != null && (best == null || result.second.size > best!!.second.size)) best = result
        }
        return build(p, grid, best ?: walk(grid, 3, Params(3, 3, 3, 3, 0.0, 0.0), rng)!!, tier)
    }

    private fun build(p: Params, grid: Grid, result: Pair<List<LineEdge>, IntArray>, tier: Difficulty): OneLinePuzzle {
        val (edges, sol) = result
        val puzzle = OneLinePuzzle(p.cols, p.rows, edges, sol, tier, 0)
        val degreeAvg = edges.sumOf { 2 * it.times }.toDouble() / puzzle.nodes.size
        val score = 18 * ln(puzzle.totalTraversals.toDouble()) - 25 + 6 * degreeAvg +
            5 * edges.count { it.times == 2 } + 4 * edges.count { it.directed } + if (puzzle.oddNodes.isEmpty()) 4 else 0
        return OneLinePuzzle(p.cols, p.rows, edges, sol, tier, score.toInt().coerceIn(1, 100))
    }

    /** Random walk on the dot lattice. Each step adds (or doubles) one line; diagonals never cross. */
    private fun walk(grid: Grid, length: Int, p: Params, rng: Rng): Pair<List<LineEdge>, IntArray>? {
        val used = HashMap<Long, Int>()
        val firstDirection = HashMap<Long, Pair<Int, Int>>()
        fun key(a: Int, b: Int) = if (a < b) a.toLong() * 1000 + b else b.toLong() * 1000 + a
        fun crosses(a: Int, b: Int): Boolean {
            val ra = grid.row(a); val ca = grid.col(a); val rb = grid.row(b); val cb = grid.col(b)
            if (abs(ra - rb) != 1 || abs(ca - cb) != 1) return false
            val c1 = ra * grid.w + cb
            val c2 = rb * grid.w + ca
            return used.containsKey(key(c1, c2))
        }
        var cur = rng.nextInt(grid.size)
        val nodes = arrayListOf(cur)
        val visitedNodes = HashSet<Int>().apply { add(cur) }
        for (step in 0 until length) {
            val options = ArrayList<Int>()
            val weights = ArrayList<Double>()
            for (nb in grid.n8[cur]) {
                val k = key(cur, nb)
                val count = used[k] ?: 0
                if (count == 0) {
                    if (crosses(cur, nb)) continue
                    options += nb
                    weights += if (nb in visitedNodes) 0.6 else 1.6
                } else if (count == 1 && p.doubles > 0 && rng.chance(p.doubles * 3)) {
                    options += nb
                    weights += 0.25
                }
            }
            if (options.isEmpty()) break
            val next = options[rng.weightedIndex(weights.toDoubleArray())]
            val k = key(cur, next)
            used[k] = (used[k] ?: 0) + 1
            firstDirection.putIfAbsent(k, cur to next)
            cur = next
            nodes += cur
            visitedNodes += cur
        }
        if (nodes.size < 3) return null
        val edges = used.map { (k, times) ->
            val (from, to) = firstDirection[k]!!
            val directed = times == 1 && rng.chance(p.directed)
            LineEdge(from, to, times, directed)
        }
        return edges to nodes.toIntArray()
    }
}

data class OneLineState(val trail: IntArray, val moves: Int = 0, val mistakes: Int = 0)

object OneLineRules : GameRules<OneLinePuzzle, OneLineState> {
    override fun initialState(puzzle: OneLinePuzzle) = OneLineState(IntArray(0))

    fun usage(p: OneLinePuzzle, trail: IntArray): IntArray {
        val used = IntArray(p.edges.size)
        for (i in 1 until trail.size) {
            val e = p.edgeIndex(trail[i - 1], trail[i])
            if (e >= 0) used[e]++
        }
        return used
    }

    /** Finger down on [node]: starts the stroke (only while nothing has been drawn beyond the start). */
    fun begin(p: OneLinePuzzle, s: OneLineState, node: Int): OneLineState {
        if (node !in p.nodes) return s
        if (s.trail.size <= 1) return s.copy(trail = intArrayOf(node))
        return s
    }

    /** Finger reaches [node]: draw the line to it, or step back over the line just drawn. */
    fun moveTo(p: OneLinePuzzle, s: OneLineState, node: Int): OneLineState {
        val t = s.trail
        if (t.isEmpty()) return begin(p, s, node)
        val cur = t.last()
        if (node == cur) return s
        if (t.size >= 2 && node == t[t.size - 2]) {
            // Stepping back along the same line undoes it (unless it is a double line still free once more).
            val e = p.edgeIndex(cur, node)
            val used = usage(p, t)
            if (e >= 0 && (used[e] >= p.edges[e].times || !p.edges[e].allows(cur, node))) return s.copy(trail = t.copyOf(t.size - 1), moves = s.moves + 1)
        }
        val e = p.edgeIndex(cur, node)
        if (e < 0) return s
        val edge = p.edges[e]
        val used = usage(p, t)
        if (used[e] >= edge.times || !edge.allows(cur, node)) return s.copy(mistakes = s.mistakes + 1)
        return s.copy(trail = t + node, moves = s.moves + 1)
    }

    fun reset(s: OneLineState) = s.copy(trail = IntArray(0), moves = s.moves + 1)

    override fun isSolved(puzzle: OneLinePuzzle, state: OneLineState) = validate(puzzle, state.trail)

    fun validate(p: OneLinePuzzle, trail: IntArray): Boolean {
        if (trail.size != p.totalTraversals + 1) return false
        val used = IntArray(p.edges.size)
        for (i in 1 until trail.size) {
            val e = p.edgeIndex(trail[i - 1], trail[i])
            if (e < 0 || !p.edges[e].allows(trail[i - 1], trail[i])) return false
            used[e]++
            if (used[e] > p.edges[e].times) return false
        }
        return p.edges.indices.all { used[it] == p.edges[it].times }
    }

    override fun progress(puzzle: OneLinePuzzle, state: OneLineState) = (state.trail.size - 1).coerceAtLeast(0).toFloat() / puzzle.totalTraversals
    override fun moves(state: OneLineState) = state.moves
    override fun mistakes(state: OneLineState) = state.mistakes

    /** Searches for a way to finish from the current stroke; if there is none, trims it to where one exists. */
    override fun hint(puzzle: OneLinePuzzle, state: OneLineState): Hint<OneLineState>? {
        if (isSolved(puzzle, state)) return null
        if (state.trail.isEmpty()) {
            val start = puzzle.solution[0]
            return Hint(state.copy(trail = intArrayOf(start, puzzle.solution[1]), moves = state.moves + 1), "Start here.", listOf(start))
        }
        for (keep in state.trail.size downTo 1) {
            val prefix = state.trail.copyOf(keep)
            val completion = complete(puzzle, prefix, Budget(150_000))
            if (completion != null) {
                val next = prefix + completion[0]
                val text = if (keep == state.trail.size) "Draw this line next." else "Your stroke reached a dead end; it was undone to the last point that still works."
                return Hint(state.copy(trail = next, moves = state.moves + 1), text, listOf(prefix.last(), completion[0]))
            }
        }
        val start = puzzle.solution
        return Hint(state.copy(trail = start.copyOf(2), moves = state.moves + 1), "That starting dot can't work. Start from the highlighted dot.", listOf(start[0]))
    }

    /** Depth-first search for the remaining node sequence from the end of [prefix]. */
    fun complete(p: OneLinePuzzle, prefix: IntArray, budget: Budget): IntArray? {
        val used = usage(p, prefix)
        for (i in used.indices) if (used[i] > p.edges[i].times) return null
        val remaining = p.totalTraversals - (prefix.size - 1)
        val out = IntArray(remaining)
        fun dfs(cur: Int, depth: Int): Boolean {
            if (depth == remaining) return true
            if (!budget.tick()) return false
            for ((i, e) in p.edges.withIndex()) {
                if (used[i] >= e.times) continue
                val next = when {
                    e.a == cur && e.allows(cur, e.b) -> e.b
                    e.b == cur && e.allows(cur, e.a) -> e.a
                    else -> continue
                }
                used[i]++
                out[depth] = next
                if (dfs(next, depth + 1)) return true
                used[i]--
            }
            return false
        }
        return if (dfs(prefix.last(), 0)) out else null
    }

    override fun encode(state: OneLineState) = Codec.encode(mapOf("t" to Codec.ints(state.trail), "m" to "${state.moves}", "e" to "${state.mistakes}"))

    override fun decode(puzzle: OneLinePuzzle, data: String): OneLineState? {
        val f = Codec.decode(data)
        val trail = Codec.ints(f["t"]) ?: return null
        return OneLineState(trail, f["m"]?.toIntOrNull() ?: 0, f["e"]?.toIntOrNull() ?: 0)
    }
}

class OneLineEngine : PuzzleEngine<OneLinePuzzle, OneLineState> {
    override val modeId = "one_line"
    override val rules = OneLineRules
    override val variants = listOf(Variant("classic", "Classic", "Trace every line in one stroke."))

    override fun generate(spec: LevelSpec) = OneLineGenerator.generate(spec.difficulty, spec.progress, Rng(spec.seed))

    override fun info(puzzle: OneLinePuzzle): PuzzleInfo {
        val desc = puzzle.edges.map { e -> listOf(minOf(e.a, e.b), maxOf(e.a, e.b), e.times, if (e.directed) e.a else -1) }.sortedBy { it.joinToString() }
        return PuzzleInfo(
            fingerprint = Fingerprint.text("oneline/${puzzle.cols}x${puzzle.rows}/$desc"),
            rating = puzzle.rating,
            sizeLabel = "${puzzle.edges.size} lines",
            variantId = "classic",
            variantLabel = "Classic",
            mechanics = buildList {
                if (puzzle.edges.any { it.times == 2 }) add("double-lines")
                if (puzzle.edges.any { it.directed }) add("one-way")
            },
        )
    }

    override fun verify(puzzle: OneLinePuzzle): Boolean = OneLineRules.validate(puzzle, puzzle.solution)
}
