package com.mindgrid.engine.dotconnect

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
 * Dot Connect (Flow-style). Join each pair of same-coloured dots with a path through orthogonally adjacent
 * cells; paths may not cross or share cells and may not pass through other dots or blocked cells. On "fill"
 * boards every open cell must be covered as well.
 */
class DotPuzzle(
    val w: Int,
    val h: Int,
    val blocked: BooleanArray,
    /** endpoints[k] = the two dots of colour k. */
    val endpoints: List<IntArray>,
    /** solution[k] = a path from endpoints[k][0] to endpoints[k][1]. Together they cover every open cell. */
    val solution: List<IntArray>,
    val fillRequired: Boolean,
    val difficulty: Difficulty,
    val rating: Int,
) {
    val grid = Grid.of(w, h)
    val colors get() = endpoints.size
    val dotColor = IntArray(w * h) { -1 }.also { arr -> endpoints.forEachIndexed { k, e -> arr[e[0]] = k; arr[e[1]] = k } }
    val openCells = blocked.count { !it }
}

data class DotState(
    /** paths[k] starts at one of colour k's dots; empty when not drawn. */
    val paths: List<IntArray>,
    /** Colour being drawn by the current stroke, or -1. */
    val active: Int = -1,
    /** Flow-style move count: a new move starts whenever a stroke begins on a different colour. */
    val moves: Int = 0,
    val lastColor: Int = -1,
)

object DotGenerator {
    private class Params(val size: Int, val fill: Boolean, val obstacles: Int)

    private fun params(tier: Difficulty, t: Double): Params = when (tier) {
        Difficulty.BEGINNER -> Params(5, false, 0)
        Difficulty.EASY -> Params(6, false, 0)
        Difficulty.NORMAL -> Params(7, true, 0)
        Difficulty.MEDIUM -> Params(8, true, 0)
        Difficulty.HARD -> Params(9, true, 1)
        Difficulty.EXPERT -> Params(10, true, Progression.lerp(1, 2, t))
        Difficulty.MASTER -> Params(11, true, 2)
        Difficulty.INSANE -> Params(12, true, Progression.lerp(2, 3, t))
    }

    /**
     * A random Hamiltonian path over the whole board (snake + backbite moves) is cut into segments of at
     * least three cells. Each segment becomes one colour, so a full-coverage solution always exists. On
     * harder tiers a few short segments become blocked cells instead (the rest still fill the board).
     */
    fun generate(tier: Difficulty, progress: Double, rng: Rng): DotPuzzle {
        val p = params(tier, progress)
        val n = p.size * p.size
        val grid = Grid.of(p.size, p.size)
        val start = if (rng.nextBoolean()) Paths.snake(p.size, p.size) else Paths.snakeVertical(p.size, p.size)
        val path = Paths.backbite(start, grid.n4, rng, 40 * n)
        val flows = (p.size * (0.85 + 0.3 * rng.nextDouble()) + p.obstacles).toInt().coerceIn(3, 16 + p.obstacles)
        val lengths = IntArray(flows) { 3 }
        var extra = n - 3 * flows
        val weights = DoubleArray(flows) { 0.3 + rng.nextDouble() }
        while (extra > 0) {
            lengths[rng.weightedIndex(weights)]++
            extra--
        }
        val segments = ArrayList<IntArray>()
        var pos = 0
        for (len in lengths) {
            segments += path.copyOfRange(pos, pos + len)
            pos += len
        }
        val blocked = BooleanArray(n)
        val obstacleSegments = rng.shuffled(segments.filter { it.size in 3..5 }).take(p.obstacles).toSet()
        for (seg in obstacleSegments) for (c in seg) blocked[c] = true
        val colorSegments = rng.shuffled(segments.filter { it !in obstacleSegments })
        val endpoints = colorSegments.map { intArrayOf(it.first(), it.last()) }
        val rating = rating(p.size, colorSegments, p.obstacles)
        return DotPuzzle(p.size, p.size, blocked, endpoints, colorSegments, p.fill, tier, rating)
    }

    private fun rating(size: Int, segments: List<IntArray>, obstacles: Int): Int {
        val avgLen = segments.sumOf { it.size }.toDouble() / segments.size
        val turns = segments.sumOf { Paths.turns(it, size) }.toDouble() / segments.size
        val detour = segments.sumOf { seg ->
            val a = seg.first()
            val b = seg.last()
            val manhattan = kotlin.math.abs(a / size - b / size) + kotlin.math.abs(a % size - b % size)
            seg.size.toDouble() / (manhattan + 1)
        } / segments.size
        val score = 14 * ln((size * size).toDouble()) - 40 + 3 * avgLen + 2.5 * turns + 6 * detour + 3 * obstacles
        return score.toInt().coerceIn(1, 100)
    }
}

object DotRules : GameRules<DotPuzzle, DotState> {
    override fun initialState(puzzle: DotPuzzle) = DotState(List(puzzle.colors) { IntArray(0) })

    private fun ownerOf(state: DotState, cell: Int): Int = state.paths.indexOfFirst { cell in it }

    fun isComplete(p: DotPuzzle, path: IntArray, color: Int): Boolean {
        if (path.size < 2) return false
        val e = p.endpoints[color]
        return (path.first() == e[0] && path.last() == e[1]) || (path.first() == e[1] && path.last() == e[0])
    }

    /** Finger down on [cell]: start a colour from its dot, or continue a colour from a cell on its path. */
    fun begin(p: DotPuzzle, s: DotState, cell: Int): DotState {
        val dot = p.dotColor[cell]
        val paths = s.paths.toMutableList()
        val color: Int
        if (dot >= 0) {
            color = dot
            val existing = paths[color]
            // Touching the far end of a completed path keeps it; otherwise restart from this dot.
            paths[color] = if (existing.isNotEmpty() && existing.last() == cell && isComplete(p, existing, color)) existing else intArrayOf(cell)
            if (existing.isNotEmpty() && existing.first() == cell && !isComplete(p, existing, color)) paths[color] = existing
        } else {
            color = ownerOf(s, cell)
            if (color < 0) return s
            val path = paths[color]
            paths[color] = path.copyOf(path.indexOf(cell) + 1)
        }
        val moves = if (color != s.lastColor) s.moves + 1 else s.moves
        return DotState(paths, color, moves, color)
    }

    /** Finger moves to [cell] (must be adjacent to the active path's head). */
    fun extend(p: DotPuzzle, s: DotState, cell: Int): DotState {
        val color = s.active
        if (color < 0 || cell !in 0 until p.w * p.h || p.blocked[cell]) return s
        val path = s.paths[color]
        if (path.isEmpty()) return s
        val head = path.last()
        if (cell == head) return s
        val paths = s.paths.toMutableList()
        val idx = path.indexOf(cell)
        if (idx >= 0) {
            paths[color] = path.copyOf(idx + 1)
            return s.copy(paths = paths)
        }
        if (!p.grid.adjacent4(head, cell)) return s
        if (isComplete(p, path, color)) return s
        val dot = p.dotColor[cell]
        if (dot >= 0 && dot != color) return s
        // Drawing over another colour cuts that colour's path just before this cell.
        val other = ownerOf(s, cell)
        if (other >= 0 && other != color) {
            val op = paths[other]
            paths[other] = op.copyOf(op.indexOf(cell))
        }
        paths[color] = path + cell
        return s.copy(paths = paths)
    }

    fun end(s: DotState): DotState = s.copy(active = -1)

    fun clearColor(s: DotState, color: Int): DotState {
        val paths = s.paths.toMutableList()
        paths[color] = IntArray(0)
        return s.copy(paths = paths, active = -1)
    }

    fun coverage(p: DotPuzzle, s: DotState): Int {
        val covered = BooleanArray(p.w * p.h)
        for (path in s.paths) for (c in path) covered[c] = true
        for (e in p.endpoints) for (c in e) covered[c] = true
        return covered.count { it }
    }

    fun completedFlows(p: DotPuzzle, s: DotState): Int = s.paths.indices.count { isComplete(p, s.paths[it], it) }

    override fun isSolved(puzzle: DotPuzzle, state: DotState): Boolean = validate(puzzle, state.paths)

    /** Independent full rule check. */
    fun validate(p: DotPuzzle, paths: List<IntArray>): Boolean {
        if (paths.size != p.colors) return false
        val used = IntArray(p.w * p.h) { -1 }
        for ((k, path) in paths.withIndex()) {
            if (!isComplete(p, path, k)) return false
            for (i in path.indices) {
                val c = path[i]
                if (p.blocked[c] || used[c] >= 0) return false
                if (p.dotColor[c] >= 0 && p.dotColor[c] != k) return false
                if (i > 0 && !p.grid.adjacent4(path[i - 1], c)) return false
                used[c] = k
            }
        }
        if (p.fillRequired) for (c in 0 until p.w * p.h) if (!p.blocked[c] && used[c] < 0) return false
        return true
    }

    override fun progress(puzzle: DotPuzzle, state: DotState): Float =
        if (puzzle.fillRequired) {
            // The dots are covered from the start, so count only the cells the player has filled.
            val dots = puzzle.endpoints.size * 2
            ((coverage(puzzle, state) - dots).toFloat() / (puzzle.openCells - dots).coerceAtLeast(1)).coerceIn(0f, 1f)
        } else {
            completedFlows(puzzle, state).toFloat() / puzzle.colors
        }

    override fun moves(state: DotState) = state.moves
    override fun mistakes(state: DotState) = 0

    /** Draws one colour exactly as in the solution, cutting anything in its way. */
    override fun hint(puzzle: DotPuzzle, state: DotState): Hint<DotState>? {
        if (isSolved(puzzle, state)) return null
        val target = state.paths.indices.firstOrNull { k ->
            val sol = puzzle.solution[k]
            val cur = state.paths[k]
            !(cur.contentEquals(sol) || cur.contentEquals(sol.reversedArray()))
        } ?: return null
        val sol = puzzle.solution[target]
        val cells = sol.toSet()
        val paths = state.paths.mapIndexed { k, path ->
            if (k == target) sol else {
                val cut = path.indexOfFirst { it in cells }
                if (cut >= 0) path.copyOf(cut) else path
            }
        }
        return Hint(state.copy(paths = paths, active = -1), "Here is how one colour runs.", sol.toList())
    }

    override fun encode(state: DotState): String = Codec.encode(
        mapOf("p" to Codec.intLists(state.paths), "m" to state.moves.toString(), "l" to state.lastColor.toString()),
    )

    override fun decode(puzzle: DotPuzzle, data: String): DotState? {
        val f = Codec.decode(data)
        val paths = Codec.intLists(f["p"]) ?: return null
        if (paths.size != puzzle.colors || paths.any { p -> p.any { it !in 0 until puzzle.w * puzzle.h } }) return null
        return DotState(paths, -1, f["m"]?.toIntOrNull() ?: 0, f["l"]?.toIntOrNull() ?: -1)
    }
}

class DotConnectEngine : PuzzleEngine<DotPuzzle, DotState> {
    override val modeId = "dot_connect"
    override val rules = DotRules
    override val variants = listOf(Variant("classic", "Classic", "Connect every pair of dots; on fill boards, cover every cell."))

    override fun generate(spec: LevelSpec) = DotGenerator.generate(spec.difficulty, spec.progress, Rng(spec.seed))

    override fun info(puzzle: DotPuzzle): PuzzleInfo {
        val grid = IntArray(puzzle.w * puzzle.h) { if (puzzle.blocked[it]) -1 else puzzle.dotColor[it] + 1 }
        return PuzzleInfo(
            fingerprint = Fingerprint.grid(puzzle.w, puzzle.h, grid, relabel = true, extra = "dots/${puzzle.fillRequired}"),
            rating = puzzle.rating,
            sizeLabel = "${puzzle.w}×${puzzle.h}",
            variantId = "classic",
            variantLabel = if (puzzle.fillRequired) "Fill the board" else "Connect",
            mechanics = buildList {
                if (puzzle.fillRequired) add("fill")
                if (puzzle.blocked.any { it }) add("obstacles")
            },
        )
    }

    override fun verify(puzzle: DotPuzzle): Boolean {
        if (!DotRules.validate(puzzle, puzzle.solution)) return false
        // The generator guarantees a full-coverage solution even when filling is not required.
        val covered = puzzle.solution.sumOf { it.size }
        return covered == puzzle.openCells && puzzle.solution.all { it.size >= 3 }
    }
}
