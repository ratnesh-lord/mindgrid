package com.mindgrid.engine.maze

import com.mindgrid.engine.core.Codec
import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.Fingerprint
import com.mindgrid.engine.core.GameRules
import com.mindgrid.engine.core.Grid
import com.mindgrid.engine.core.Hint
import com.mindgrid.engine.core.LevelSpec
import com.mindgrid.engine.core.PuzzleEngine
import com.mindgrid.engine.core.PuzzleInfo
import com.mindgrid.engine.core.Rng
import com.mindgrid.engine.core.Variant
import kotlin.math.ln

/**
 * Maze Logic: drag from the start to the exit through open passages. Later mazes add coloured doors that
 * only open once you have walked over the key of the same colour, and fog that hides everything except
 * the cells near you and the cells you have already visited.
 */
class MazePuzzle(
    val w: Int,
    val h: Int,
    /** Open passages as edge keys (see [edge]). */
    val passages: Set<Int>,
    val start: Int,
    val exit: Int,
    /** Door colour per passage edge key. */
    val doors: Map<Int, Int>,
    /** Key colour per cell. */
    val keys: Map<Int, Int>,
    /** Visibility radius under fog, or null when the maze is fully visible. */
    val fogRadius: Int?,
    /** Shortest route from start to exit (collecting keys as needed). */
    val solution: IntArray,
    val difficulty: Difficulty,
    val rating: Int,
) {
    val grid = Grid.of(w, h)
    fun open(a: Int, b: Int) = grid.adjacent4(a, b) && edge(a, b) in passages

    companion object {
        fun edge(a: Int, b: Int): Int = if (a < b) a * 4096 + b else b * 4096 + a
    }
}

object MazeSolver {
    /** Shortest route from [from] (holding [keyMask]) to the exit, as cells after [from]; null if impossible. */
    fun route(p: MazePuzzle, from: Int, keyMask: Int): IntArray? {
        val n = p.w * p.h
        val states = n * 16
        val prev = IntArray(states) { -2 }
        val queue = IntArray(states)
        var head = 0
        var tail = 0
        val startMask = keyMask or (p.keys[from]?.let { 1 shl it } ?: 0)
        val startState = startMask * n + from
        prev[startState] = -1
        queue[tail++] = startState
        while (head < tail) {
            val st = queue[head++]
            val cell = st % n
            val mask = st / n
            if (cell == p.exit) {
                val out = ArrayList<Int>()
                var cur = st
                while (prev[cur] != -1) {
                    out += cur % n
                    cur = prev[cur]
                }
                return out.reversed().toIntArray()
            }
            for (nb in p.grid.n4[cell]) {
                if (!p.open(cell, nb)) continue
                val door = p.doors[MazePuzzle.edge(cell, nb)]
                if (door != null && mask and (1 shl door) == 0) continue
                val nm = mask or (p.keys[nb]?.let { 1 shl it } ?: 0)
                val ns = nm * n + nb
                if (prev[ns] != -2) continue
                prev[ns] = st
                queue[tail++] = ns
            }
        }
        return null
    }
}

object MazeGenerator {
    private class Params(val w: Int, val h: Int, val keys: Int, val fog: Int?, val braid: Double)

    private fun params(tier: Difficulty): Params = when (tier) {
        Difficulty.BEGINNER -> Params(6, 8, 0, null, 0.0)
        Difficulty.EASY -> Params(8, 10, 0, null, 0.0)
        Difficulty.NORMAL -> Params(9, 12, 0, null, 0.04)
        Difficulty.MEDIUM -> Params(10, 14, 1, null, 0.04)
        Difficulty.HARD -> Params(11, 15, 1, null, 0.05)
        Difficulty.EXPERT -> Params(12, 17, 2, null, 0.05)
        Difficulty.MASTER -> Params(13, 18, 2, 3, 0.06)
        Difficulty.INSANE -> Params(14, 20, 3, 2, 0.06)
    }

    /**
     * Recursive-backtracker maze (long winding corridors), with a few extra openings ("braiding") so that
     * harder mazes have loops. The exit is the cell farthest from the start. Doors sit on the solution route;
     * each key is placed in a dead end reachable before its door, so the maze is always solvable.
     */
    fun generate(tier: Difficulty, rng: Rng): MazePuzzle {
        val p = params(tier)
        val n = p.w * p.h
        val grid = Grid.of(p.w, p.h)
        val passages = HashSet<Int>()
        val visited = BooleanArray(n)
        val stack = ArrayDeque<Int>()
        val start = 0
        visited[start] = true
        stack.addLast(start)
        while (stack.isNotEmpty()) {
            val cur = stack.last()
            val options = grid.n4[cur].filter { !visited[it] }
            if (options.isEmpty()) {
                stack.removeLast()
                continue
            }
            val next = rng.pick(options)
            passages += MazePuzzle.edge(cur, next)
            visited[next] = true
            stack.addLast(next)
        }
        // Braid: open a few dead ends into neighbouring corridors.
        for (cell in 0 until n) {
            val degree = grid.n4[cell].count { MazePuzzle.edge(cell, it) in passages }
            if (degree == 1 && rng.chance(p.braid * 4)) {
                val closed = grid.n4[cell].filter { MazePuzzle.edge(cell, it) !in passages }
                if (closed.isNotEmpty()) passages += MazePuzzle.edge(cell, rng.pick(closed))
            }
        }
        val dist = bfs(grid, passages, start, emptyMap(), emptySet())
        val exit = dist.indices.maxByOrNull { dist[it] }!!
        val doors = HashMap<Int, Int>()
        val keys = HashMap<Int, Int>()
        if (p.keys > 0) {
            val route = pathTo(grid, passages, start, exit)
            val blockedSoFar = HashSet<Int>()
            for (k in 0 until p.keys) {
                // Door k sits on the route; key k lies in a dead end reachable without passing door k.
                val at = (route.size * (k + 1)) / (p.keys + 1)
                if (at <= 1 || at >= route.size) continue
                val doorEdge = MazePuzzle.edge(route[at - 1], route[at])
                val reach = bfs(grid, passages, start, doors, blockedSoFar + doorEdge)
                val deadEnds = (0 until n).filter { c ->
                    reach[c] >= 0 && c != start && c !in keys && grid.n4[c].count { MazePuzzle.edge(c, it) in passages } == 1 && c !in route
                }
                val pool = deadEnds.ifEmpty { (0 until n).filter { reach[it] > 0 && it !in keys && it !in route } }
                if (pool.isEmpty()) continue
                // Later keys prefer cells that are only reachable after opening the previous door.
                val keyCell = pool.maxByOrNull { reach[it] + rng.nextInt(6) }!!
                doors[doorEdge] = k
                keys[keyCell] = k
                blockedSoFar += doorEdge
            }
        }
        val partial = MazePuzzle(p.w, p.h, passages, start, exit, doors, keys, p.fog, IntArray(0), tier, 0)
        val solution = MazeSolver.route(partial, start, 0) ?: error("maze generation produced an unsolvable maze")
        val deadEnds = (0 until n).count { c -> grid.n4[c].count { MazePuzzle.edge(c, it) in passages } == 1 }
        val score = 11 * ln(n.toDouble()) - 40 + 9 * ln(solution.size.toDouble()) + 0.15 * deadEnds + 8 * keys.size + if (p.fog != null) 12 else 0
        return MazePuzzle(p.w, p.h, passages, start, exit, doors, keys, p.fog, solution, tier, score.toInt().coerceIn(1, 100))
    }

    private fun bfs(grid: Grid, passages: Set<Int>, from: Int, doors: Map<Int, Int>, closed: Set<Int>): IntArray {
        val dist = IntArray(grid.size) { -1 }
        val q = ArrayDeque<Int>()
        dist[from] = 0
        q.addLast(from)
        while (q.isNotEmpty()) {
            val c = q.removeFirst()
            for (nb in grid.n4[c]) {
                val e = MazePuzzle.edge(c, nb)
                if (e !in passages || e in closed || dist[nb] >= 0) continue
                dist[nb] = dist[c] + 1
                q.addLast(nb)
            }
        }
        return dist
    }

    private fun pathTo(grid: Grid, passages: Set<Int>, from: Int, to: Int): IntArray {
        val prev = IntArray(grid.size) { -1 }
        val seen = BooleanArray(grid.size)
        val q = ArrayDeque<Int>()
        q.addLast(from)
        seen[from] = true
        while (q.isNotEmpty()) {
            val c = q.removeFirst()
            if (c == to) break
            for (nb in grid.n4[c]) {
                if (MazePuzzle.edge(c, nb) !in passages || seen[nb]) continue
                seen[nb] = true
                prev[nb] = c
                q.addLast(nb)
            }
        }
        val out = ArrayList<Int>()
        var cur = to
        while (cur != -1) {
            out += cur
            cur = prev[cur]
        }
        return out.reversed().toIntArray()
    }
}

/** The walked trail (the head is the player's position) and the keys picked up so far. */
data class MazeState(val trail: IntArray, val keyMask: Int = 0, val moves: Int = 0, val bumps: Int = 0)

object MazeRules : GameRules<MazePuzzle, MazeState> {
    override fun initialState(puzzle: MazePuzzle) = MazeState(intArrayOf(puzzle.start), keyBit(puzzle, puzzle.start))

    private fun keyBit(p: MazePuzzle, cell: Int) = p.keys[cell]?.let { 1 shl it } ?: 0

    fun position(s: MazeState) = s.trail.last()

    fun canMove(p: MazePuzzle, s: MazeState, to: Int): Boolean {
        val from = position(s)
        if (!p.open(from, to)) return false
        val door = p.doors[MazePuzzle.edge(from, to)] ?: return true
        return s.keyMask and (1 shl door) != 0
    }

    /** Steps to an adjacent cell. Stepping back onto the previous cell retracts the trail; keys stay collected. */
    fun step(p: MazePuzzle, s: MazeState, to: Int): MazeState {
        val t = s.trail
        val from = t.last()
        if (to == from) return s
        if (!p.grid.adjacent4(from, to)) return s
        if (!canMove(p, s, to)) return s.copy(bumps = s.bumps + 1)
        val idx = t.lastIndexOf(to)
        val trail = if (t.size >= 2 && t[t.size - 2] == to) t.copyOf(t.size - 1) else if (idx >= 0) t.copyOf(idx + 1) else t + to
        return s.copy(trail = trail, keyMask = s.keyMask or keyBit(p, to), moves = s.moves + 1)
    }

    /** Cells the player can see (all, unless fog is on). */
    fun visible(p: MazePuzzle, s: MazeState): BooleanArray {
        val r = p.fogRadius ?: return BooleanArray(p.w * p.h) { true }
        val pos = position(s)
        val seen = BooleanArray(p.w * p.h)
        for (c in s.trail) seen[c] = true
        for (c in 0 until p.w * p.h) if (p.grid.chebyshev(c, pos) <= r) seen[c] = true
        return seen
    }

    override fun isSolved(puzzle: MazePuzzle, state: MazeState) = position(state) == puzzle.exit
    override fun progress(puzzle: MazePuzzle, state: MazeState): Float {
        val remaining = MazeSolver.route(puzzle, position(state), state.keyMask)?.size ?: puzzle.solution.size
        return (1f - remaining.toFloat() / puzzle.solution.size).coerceIn(0f, 1f)
    }
    override fun moves(state: MazeState) = state.moves
    override fun mistakes(state: MazeState) = state.bumps

    override fun hint(puzzle: MazePuzzle, state: MazeState): Hint<MazeState>? {
        if (isSolved(puzzle, state)) return null
        val route = MazeSolver.route(puzzle, position(state), state.keyMask) ?: return null
        var s = state
        for (c in route.take(6)) s = step(puzzle, s, c)
        val text = if (route.take(6).any { puzzle.keys.containsKey(it) }) "A key is this way." else "Follow the highlighted passage."
        return Hint(s, text, route.take(6).toList())
    }

    override fun encode(state: MazeState) = Codec.encode(mapOf("t" to Codec.ints(state.trail), "k" to "${state.keyMask}", "m" to "${state.moves}", "b" to "${state.bumps}"))

    override fun decode(puzzle: MazePuzzle, data: String): MazeState? {
        val f = Codec.decode(data)
        val trail = Codec.ints(f["t"]) ?: return null
        if (trail.isEmpty() || trail[0] != puzzle.start) return null
        return MazeState(trail, f["k"]?.toIntOrNull() ?: 0, f["m"]?.toIntOrNull() ?: 0, f["b"]?.toIntOrNull() ?: 0)
    }
}

class MazeEngine : PuzzleEngine<MazePuzzle, MazeState> {
    override val modeId = "maze"
    override val rules = MazeRules
    override val variants = listOf(Variant("classic", "Classic", "Find the way from the start to the exit."))

    override fun generate(spec: LevelSpec) = MazeGenerator.generate(spec.difficulty, Rng(spec.seed))

    override fun info(puzzle: MazePuzzle) = PuzzleInfo(
        fingerprint = Fingerprint.text("maze/${puzzle.w}x${puzzle.h}/${puzzle.passages.sorted()}/${puzzle.doors}/${puzzle.keys}"),
        rating = puzzle.rating,
        sizeLabel = "${puzzle.w}×${puzzle.h}",
        variantId = "classic",
        variantLabel = "Classic",
        mechanics = buildList {
            if (puzzle.keys.isNotEmpty()) add("keys")
            if (puzzle.fogRadius != null) add("fog")
        },
    )

    override fun verify(puzzle: MazePuzzle): Boolean {
        var s = MazeRules.initialState(puzzle)
        for (c in puzzle.solution) {
            val next = MazeRules.step(puzzle, s, c)
            if (next.trail.last() != c) return false
            s = next
        }
        return MazeRules.isSolved(puzzle, s)
    }
}
