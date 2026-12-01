package com.mindgrid.engine.game2048

import com.mindgrid.engine.core.Codec
import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.Fingerprint
import com.mindgrid.engine.core.GameRules
import com.mindgrid.engine.core.Hint
import com.mindgrid.engine.core.LevelSpec
import com.mindgrid.engine.core.PuzzleEngine
import com.mindgrid.engine.core.PuzzleInfo
import com.mindgrid.engine.core.Rng
import com.mindgrid.engine.core.Seeds
import com.mindgrid.engine.core.Variant
import kotlin.math.abs
import kotlin.math.ln

/**
 * 2048 with goals. Swipe to slide every tile; equal tiles that collide merge once per move. After each move
 * a 2 (90%) or 4 (10%) appears in an empty cell. Reach the target tile to clear the level.
 *
 * New tiles come from a seeded generator indexed by move number, so a level is fully reproducible and undo
 * cannot re-roll spawns. Every level is certified before it is shown: a look-ahead bot must reach the target
 * with the very same spawn sequence.
 */
class Puzzle2048(
    val size: Int,
    val blocked: BooleanArray,
    val target: Int,
    val seed: Long,
    val undoLimit: Int?,
    /** Moves the certifying bot needed to reach the target. */
    val certifiedMoves: Int,
    val difficulty: Difficulty,
    val rating: Int,
)

data class State2048(
    val tiles: IntArray,
    /** Number of successful moves so far; also the index of the next spawn. */
    val moveIndex: Int = 0,
    val score: Int = 0,
)

object Board2048 {
    private val dirs = listOf(intArrayOf(-1, 0), intArrayOf(0, 1), intArrayOf(1, 0), intArrayOf(0, -1))

    fun spawn(p: Puzzle2048, tiles: IntArray, index: Int): IntArray {
        val empties = tiles.indices.filter { tiles[it] == 0 && !p.blocked[it] }
        if (empties.isEmpty()) return tiles
        val rng = Rng(Seeds.combine(p.seed, index.toLong()))
        val out = tiles.copyOf()
        out[empties[rng.nextInt(empties.size)]] = if (rng.nextInt(10) == 0) 4 else 2
        return out
    }

    fun initial(p: Puzzle2048): IntArray = spawn(p, spawn(p, IntArray(p.size * p.size), -1), -2)

    /** Slides toward [dir] (0 up, 1 right, 2 down, 3 left). Returns null if nothing moved. */
    fun slide(p: Puzzle2048, tiles: IntArray, dir: Int): Pair<IntArray, Int>? {
        val n = p.size
        val out = tiles.copyOf()
        var gained = 0
        var moved = false
        val (dr, dc) = dirs[dir].let { it[0] to it[1] }
        // Each line runs from the far edge (in the movement direction) backwards.
        for (line in 0 until n) {
            val cells = (0 until n).map { k ->
                when (dir) {
                    0 -> k * n + line
                    2 -> (n - 1 - k) * n + line
                    3 -> line * n + k
                    else -> line * n + (n - 1 - k)
                }
            }
            // Blocked cells split the line into independent segments.
            var segStart = 0
            while (segStart < n) {
                var segEnd = segStart
                while (segEnd < n && !p.blocked[cells[segEnd]]) segEnd++
                if (segEnd > segStart) {
                    val seg = cells.subList(segStart, segEnd)
                    val values = seg.map { out[it] }.filter { it != 0 }
                    val merged = ArrayList<Int>()
                    var i = 0
                    while (i < values.size) {
                        if (i + 1 < values.size && values[i] == values[i + 1]) {
                            merged += values[i] * 2
                            gained += values[i] * 2
                            i += 2
                        } else {
                            merged += values[i]
                            i++
                        }
                    }
                    for ((k, c) in seg.withIndex()) {
                        val v = merged.getOrElse(k) { 0 }
                        if (out[c] != v) moved = true
                        out[c] = v
                    }
                }
                segStart = segEnd + 1
            }
        }
        if (dr == 0 && dc == 0) return null
        return if (moved) out to gained else null
    }

    fun canMove(p: Puzzle2048, tiles: IntArray) = (0..3).any { slide(p, tiles, it) != null }

    /** Board evaluation for the certifying bot: empty cells, monotone rows/columns, smoothness, corner max. */
    fun heuristic(p: Puzzle2048, tiles: IntArray): Double {
        val n = p.size
        fun lg(v: Int) = if (v == 0) 0.0 else ln(v.toDouble()) / ln(2.0)
        var empty = 0
        var smooth = 0.0
        var mono = 0.0
        for (i in tiles.indices) if (tiles[i] == 0 && !p.blocked[i]) empty++
        for (r in 0 until n) {
            var inc = 0.0
            var dec = 0.0
            for (c in 0 until n - 1) {
                val a = lg(tiles[r * n + c])
                val b = lg(tiles[r * n + c + 1])
                if (a > b) dec += a - b else inc += b - a
                if (tiles[r * n + c] != 0 && tiles[r * n + c + 1] != 0) smooth -= abs(a - b)
            }
            mono -= minOf(inc, dec)
        }
        for (c in 0 until n) {
            var inc = 0.0
            var dec = 0.0
            for (r in 0 until n - 1) {
                val a = lg(tiles[r * n + c])
                val b = lg(tiles[(r + 1) * n + c])
                if (a > b) dec += a - b else inc += b - a
                if (tiles[r * n + c] != 0 && tiles[(r + 1) * n + c] != 0) smooth -= abs(a - b)
            }
            mono -= minOf(inc, dec)
        }
        val max = tiles.maxOrNull() ?: 0
        val corners = listOf(0, n - 1, n * (n - 1), n * n - 1)
        val corner = if (corners.any { tiles[it] == max }) lg(max) else 0.0
        val sum = tiles.sumOf { lg(it) * lg(it) }
        return 2.7 * empty + 1.0 * mono + 0.1 * smooth + 1.5 * corner + 0.05 * sum
    }

    /**
     * Beam search over the deterministic game (spawns depend only on the move index). Returns the number of
     * moves needed to reach the target, or null if the bot fails within [maxMoves].
     */
    fun certify(p: Puzzle2048, width: Int = 20, maxMoves: Int = 6000): Int? {
        var beam = listOf(State2048(initial(p)))
        for (step in 0 until maxMoves) {
            val next = HashMap<List<Int>, Pair<State2048, Double>>()
            for (s in beam) for (d in 0..3) {
                val (tiles, gained) = slide(p, s.tiles, d) ?: continue
                val spawned = spawn(p, tiles, s.moveIndex)
                val ns = State2048(spawned, s.moveIndex + 1, s.score + gained)
                if (spawned.any { it >= p.target }) return step + 1
                val key = spawned.toList()
                val h = heuristic(p, spawned)
                val prev = next[key]
                if (prev == null || prev.second < h) next[key] = ns to h
            }
            if (next.isEmpty()) return null
            beam = next.values.sortedByDescending { it.second }.take(width).map { it.first }
        }
        return null
    }
}

object Generator2048 {
    private class Params(val size: Int, val blocked: Int, val target: Int, val undo: Int?)

    private fun params(tier: Difficulty, t: Double): Params = when (tier) {
        Difficulty.BEGINNER -> Params(4, 0, 128, null)
        Difficulty.EASY -> Params(4, 0, 256, 10)
        Difficulty.NORMAL -> Params(4, 0, 512, 6)
        Difficulty.MEDIUM -> Params(4, 0, 1024, 4)
        Difficulty.HARD -> Params(4, 0, 2048, 3)
        Difficulty.EXPERT -> Params(4, 1, 2048, 3)
        Difficulty.MASTER -> Params(5, 3, 2048, 2)
        Difficulty.INSANE -> Params(4, 0, 4096, 1)
    }

    fun generate(tier: Difficulty, progress: Double, seed: Long): Puzzle2048 {
        val p = params(tier, progress)
        val rng = Rng(seed)
        var target = p.target
        while (true) {
            repeat(6) { attempt ->
                val blocked = BooleanArray(p.size * p.size)
                if (p.blocked > 0) {
                    // Blocked cells stay off the corners, where strategies anchor the biggest tile.
                    val inner = (0 until p.size * p.size).filter { c -> c != 0 && c != p.size - 1 && c != p.size * (p.size - 1) && c != p.size * p.size - 1 }
                    for (c in rng.shuffled(inner).take(p.blocked)) blocked[c] = true
                }
                val spawnSeed = Seeds.combine(seed, attempt.toLong(), target.toLong())
                val draft = Puzzle2048(p.size, blocked, target, spawnSeed, p.undo, 0, tier, 0)
                val moves = Board2048.certify(draft)
                if (moves != null) {
                    val score = 11 * ln(target.toDouble()) / ln(2.0) - 55 + 4 * p.blocked - 8 * (p.size - 4) + (if (p.undo == null) 0 else 8 - p.undo)
                    return Puzzle2048(p.size, blocked, target, spawnSeed, p.undo, moves, tier, score.toInt().coerceIn(1, 100))
                }
            }
            target /= 2 // certification failed every time: lower the goal rather than show an unwinnable level
        }
    }
}

object Rules2048 : GameRules<Puzzle2048, State2048> {
    override fun initialState(puzzle: Puzzle2048) = State2048(Board2048.initial(puzzle))

    fun swipe(p: Puzzle2048, s: State2048, dir: Int): State2048 {
        if (isSolved(p, s) || isFailed(p, s)) return s
        val (tiles, gained) = Board2048.slide(p, s.tiles, dir) ?: return s
        return State2048(Board2048.spawn(p, tiles, s.moveIndex), s.moveIndex + 1, s.score + gained)
    }

    fun maxTile(s: State2048) = s.tiles.maxOrNull() ?: 0

    override fun isSolved(puzzle: Puzzle2048, state: State2048) = maxTile(state) >= puzzle.target
    override fun isFailed(puzzle: Puzzle2048, state: State2048) = !isSolved(puzzle, state) && !Board2048.canMove(puzzle, state.tiles)
    override fun progress(puzzle: Puzzle2048, state: State2048): Float {
        val m = maxTile(state).coerceAtLeast(2)
        return ((ln(m.toDouble()) / ln(2.0) - 1) / (ln(puzzle.target.toDouble()) / ln(2.0) - 1)).toFloat().coerceIn(0f, 1f)
    }
    override fun moves(state: State2048) = state.moveIndex
    override fun mistakes(state: State2048) = 0
    override fun undoLimit(puzzle: Puzzle2048) = puzzle.undoLimit

    /** Suggests the swipe the bot's evaluation likes best (two moves of look-ahead). */
    override fun hint(puzzle: Puzzle2048, state: State2048): Hint<State2048>? {
        if (isSolved(puzzle, state) || isFailed(puzzle, state)) return null
        var bestDir = -1
        var best = Double.NEGATIVE_INFINITY
        for (d in 0..3) {
            val first = swipe(puzzle, state, d)
            if (first === state || first.moveIndex == state.moveIndex) continue
            var value = Board2048.heuristic(puzzle, first.tiles)
            for (d2 in 0..3) {
                val second = swipe(puzzle, first, d2)
                if (second.moveIndex != first.moveIndex) value = maxOf(value, Board2048.heuristic(puzzle, second.tiles) + 0.5)
            }
            if (value > best) {
                best = value
                bestDir = d
            }
        }
        if (bestDir < 0) return null
        val name = listOf("up", "right", "down", "left")[bestDir]
        return Hint(swipe(puzzle, state, bestDir), "Swiping $name keeps your board tidiest.")
    }

    override fun encode(state: State2048) = Codec.encode(mapOf("t" to Codec.ints(state.tiles), "i" to "${state.moveIndex}", "s" to "${state.score}"))

    override fun decode(puzzle: Puzzle2048, data: String): State2048? {
        val f = Codec.decode(data)
        val tiles = Codec.ints(f["t"]) ?: return null
        if (tiles.size != puzzle.size * puzzle.size) return null
        return State2048(tiles, f["i"]?.toIntOrNull() ?: 0, f["s"]?.toIntOrNull() ?: 0)
    }
}

class Game2048Engine : PuzzleEngine<Puzzle2048, State2048> {
    override val modeId = "game_2048"
    override val rules = Rules2048
    override val variants = listOf(Variant("goal", "Goal", "Reach the target tile."))

    override fun generate(spec: LevelSpec) = Generator2048.generate(spec.difficulty, spec.progress, spec.seed)

    override fun info(puzzle: Puzzle2048) = PuzzleInfo(
        fingerprint = Fingerprint.text("2048/${puzzle.size}/${puzzle.target}/${puzzle.seed}/${puzzle.blocked.toList()}"),
        rating = puzzle.rating,
        sizeLabel = "${puzzle.size}×${puzzle.size}",
        variantId = "goal",
        variantLabel = "Reach ${puzzle.target}",
        mechanics = buildList {
            add("target-${puzzle.target}")
            if (puzzle.blocked.any { it }) add("blocked")
        },
    )

    override fun verify(puzzle: Puzzle2048) = Board2048.certify(puzzle) != null
}
