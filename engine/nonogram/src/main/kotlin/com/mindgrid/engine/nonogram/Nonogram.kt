package com.mindgrid.engine.nonogram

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
 * Nonogram: the numbers beside each row and above each column give the lengths of the runs of filled cells
 * in that line, in order, with at least one empty cell between runs. Fill the grid to reveal a picture.
 * Pictures are generated pixel art; every puzzle has exactly one solution.
 */
class NonogramPuzzle(
    val w: Int,
    val h: Int,
    val solution: BooleanArray,
    val rowClues: List<IntArray>,
    val colClues: List<IntArray>,
    /** Accent colour index for the finished picture. */
    val palette: Int,
    val style: String,
    val lineSolvable: Boolean,
    val difficulty: Difficulty,
    val rating: Int,
)

object NonogramLogic {
    const val UNKNOWN = 0
    const val FILLED = 1
    const val EMPTY = 2

    fun runs(line: BooleanArray): IntArray {
        val out = ArrayList<Int>()
        var run = 0
        for (v in line) if (v) run++ else if (run > 0) { out += run; run = 0 }
        if (run > 0) out += run
        return out.toIntArray()
    }

    fun clues(w: Int, h: Int, grid: BooleanArray): Pair<List<IntArray>, List<IntArray>> {
        val rows = (0 until h).map { r -> runs(BooleanArray(w) { grid[r * w + it] }) }
        val cols = (0 until w).map { c -> runs(BooleanArray(h) { grid[it * w + c] }) }
        return rows to cols
    }

    /**
     * Line solver: given a clue and the current line (UNKNOWN/FILLED/EMPTY), returns the line with every
     * cell that is the same in all valid arrangements fixed, or null if no arrangement fits.
     */
    fun solveLine(clue: IntArray, line: IntArray): IntArray? {
        val n = line.size
        val k = clue.size
        // fits[i][j]: clues j..k-1 can be placed in cells i..n-1.
        val fits = Array(n + 2) { BooleanArray(k + 1) }
        fits[n][k] = true
        fits[n + 1][k] = true
        for (i in n - 1 downTo 0) {
            fits[i][k] = line[i] != FILLED && fits[i + 1][k]
            for (j in k - 1 downTo 0) {
                var ok = false
                if (line[i] != FILLED && fits[i + 1][j]) ok = true
                val len = clue[j]
                if (!ok && i + len <= n) {
                    var blockOk = true
                    for (x in i until i + len) if (line[x] == EMPTY) { blockOk = false; break }
                    if (blockOk) {
                        if (i + len == n) blockOk = j == k - 1
                        else blockOk = line[i + len] != FILLED && fits[i + len + 1][j + 1]
                        if (blockOk && i + len == n) blockOk = true
                    }
                    ok = blockOk
                }
                fits[i][j] = ok
            }
        }
        if (!fits[0][0]) return null
        val canFill = BooleanArray(n)
        val canEmpty = BooleanArray(n)
        // reach[i][j]: a prefix arrangement reaches cell i having placed clues 0..j-1.
        val reach = Array(n + 2) { BooleanArray(k + 1) }
        reach[0][0] = true
        for (i in 0 until n) for (j in 0..k) {
            if (!reach[i][j]) continue
            // Leave cell i empty.
            if (line[i] != FILLED && fits[i + 1][j]) {
                canEmpty[i] = true
                reach[i + 1][j] = true
            }
            // Place clue j starting at i.
            if (j < k) {
                val len = clue[j]
                if (i + len <= n && (i until i + len).none { line[it] == EMPTY }) {
                    val end = i + len
                    if (end == n) {
                        if (j == k - 1) {
                            for (x in i until end) canFill[x] = true
                            reach[n][k] = true
                        }
                    } else if (line[end] != FILLED && fits[end + 1][j + 1]) {
                        for (x in i until end) canFill[x] = true
                        canEmpty[end] = true
                        reach[end + 1][j + 1] = true
                    }
                }
            }
        }
        val out = line.copyOf()
        for (i in 0 until n) {
            if (canFill[i] && !canEmpty[i]) out[i] = FILLED
            else if (!canFill[i] && canEmpty[i]) out[i] = EMPTY
            else if (!canFill[i] && !canEmpty[i]) return null
        }
        return out
    }

    /** Repeated line solving. Returns the deduced grid, or null on contradiction. */
    fun propagate(w: Int, h: Int, rows: List<IntArray>, cols: List<IntArray>, start: IntArray): IntArray? {
        val g = start.copyOf()
        var changed = true
        while (changed) {
            changed = false
            for (r in 0 until h) {
                val line = IntArray(w) { g[r * w + it] }
                val solved = solveLine(rows[r], line) ?: return null
                for (c in 0 until w) if (solved[c] != line[c]) { g[r * w + c] = solved[c]; changed = true }
            }
            for (c in 0 until w) {
                val line = IntArray(h) { g[it * w + c] }
                val solved = solveLine(cols[c], line) ?: return null
                for (r in 0 until h) if (solved[r] != line[r]) { g[r * w + c] = solved[r]; changed = true }
            }
        }
        return g
    }

    /** Counts solutions up to [limit] with line propagation plus branching. -1 if the budget ran out. */
    fun count(w: Int, h: Int, rows: List<IntArray>, cols: List<IntArray>, limit: Int = 2, budget: Budget = Budget(20_000)): Int {
        var found = 0
        fun search(g: IntArray): Boolean {
            if (!budget.tick()) return true
            val p = propagate(w, h, rows, cols, g) ?: return false
            val unknown = p.indexOfFirst { it == UNKNOWN }
            if (unknown < 0) {
                found++
                return found >= limit
            }
            for (v in intArrayOf(FILLED, EMPTY)) {
                val next = p.copyOf()
                next[unknown] = v
                if (search(next)) return true
            }
            return false
        }
        search(IntArray(w * h))
        return if (found < limit && budget.exhausted) -1 else found
    }
}

object NonogramGenerator {
    private class Params(val w: Int, val h: Int, val needLineSolvable: Boolean)

    private fun params(tier: Difficulty): Params = when (tier) {
        Difficulty.BEGINNER -> Params(5, 5, true)
        Difficulty.EASY -> Params(7, 7, true)
        Difficulty.NORMAL -> Params(9, 9, true)
        Difficulty.MEDIUM -> Params(10, 10, true)
        Difficulty.HARD -> Params(12, 12, true)
        Difficulty.EXPERT -> Params(13, 13, true)
        Difficulty.MASTER -> Params(15, 15, false)
        Difficulty.INSANE -> Params(15, 15, false)
    }

    fun generate(tier: Difficulty, rng: Rng): NonogramPuzzle {
        val p = params(tier)
        var fallback: NonogramPuzzle? = null
        repeat(if (tier == Difficulty.INSANE) 90 else 50) {
            val style = rng.pick(listOf("creature", "creature", "emblem", "landscape", "blob"))
            val img = image(p.w, p.h, style, rng)
            val fill = img.count { it }.toDouble() / img.size
            if (fill < 0.35 || fill > 0.72) return@repeat
            val (rows, cols) = NonogramLogic.clues(p.w, p.h, img)
            val deduced = NonogramLogic.propagate(p.w, p.h, rows, cols, IntArray(p.w * p.h))
            val lineSolvable = deduced != null && deduced.none { it == NonogramLogic.UNKNOWN }
            val unknownShare = deduced?.count { it == NonogramLogic.UNKNOWN }?.toDouble()?.div(img.size) ?: 1.0
            if (lineSolvable || (!p.needLineSolvable && NonogramLogic.count(p.w, p.h, rows, cols) == 1)) {
                val clueCount = rows.sumOf { it.size } + cols.sumOf { it.size }
                val score = 15 * ln((p.w * p.h).toDouble()) - 40 + 0.12 * clueCount + (if (!lineSolvable) 15 + 30 * unknownShare else 0.0)
                val puzzle = NonogramPuzzle(p.w, p.h, img, rows, cols, rng.nextInt(8), style, lineSolvable, tier, score.toInt().coerceIn(1, 100))
                // Harder tiers prefer pictures that need more than line logic.
                if (p.needLineSolvable || !lineSolvable || (tier != Difficulty.INSANE && it > 25)) return puzzle
                if (fallback == null) fallback = puzzle
            }
        }
        return fallback ?: stripes(p.w, p.h, tier)
    }

    /** Pixel-art style pictures: mirrored creatures, four-way emblems, landscapes and blobs, smoothed. */
    internal fun image(w: Int, h: Int, style: String, rng: Rng): BooleanArray {
        val g = BooleanArray(w * h)
        val density = 0.5 + rng.nextDouble() * 0.15
        when (style) {
            "creature" -> for (r in 0 until h) for (c in 0 until (w + 1) / 2) {
                val v = rng.chance(density)
                g[r * w + c] = v
                g[r * w + (w - 1 - c)] = v
            }
            "emblem" -> for (r in 0 until (h + 1) / 2) for (c in 0 until (w + 1) / 2) {
                val v = rng.chance(density)
                g[r * w + c] = v
                g[r * w + (w - 1 - c)] = v
                g[(h - 1 - r) * w + c] = v
                g[(h - 1 - r) * w + (w - 1 - c)] = v
            }
            "landscape" -> {
                var height = rng.between(h / 3, 2 * h / 3)
                for (c in 0 until w) {
                    height = (height + rng.between(-2, 2)).coerceIn(1, h - 1)
                    for (r in h - height until h) g[r * w + c] = true
                }
                // A sun or moon.
                val sr = rng.between(1, h / 3)
                val sc = rng.between(1, w - 2)
                for (r in sr - 1..sr + 1) for (c in sc - 1..sc + 1) if (r in 0 until h && c in 0 until w) g[r * w + c] = true
            }
            else -> for (i in g.indices) g[i] = rng.chance(density)
        }
        if (style != "landscape") {
            repeat(2) {
                val copy = g.copyOf()
                for (r in 0 until h) for (c in 0 until w) {
                    var filled = 0
                    var total = 0
                    for (dr in -1..1) for (dc in -1..1) {
                        val rr = r + dr
                        val cc = c + dc
                        if (rr in 0 until h && cc in 0 until w) {
                            total++
                            if (copy[rr * w + cc]) filled++
                        }
                    }
                    g[r * w + c] = filled * 2 > total || (filled * 2 == total && copy[r * w + c])
                }
            }
        }
        return g
    }

    /** Always line-solvable fallback: horizontal stripes. */
    private fun stripes(w: Int, h: Int, tier: Difficulty): NonogramPuzzle {
        val g = BooleanArray(w * h) { (it / w) % 2 == 0 }
        val (rows, cols) = NonogramLogic.clues(w, h, g)
        return NonogramPuzzle(w, h, g, rows, cols, 0, "stripes", true, tier, 5)
    }
}

data class NonogramState(val cells: IntArray, val moves: Int = 0, val mistakes: Int = 0)

object NonogramRules : GameRules<NonogramPuzzle, NonogramState> {
    override fun initialState(puzzle: NonogramPuzzle) = NonogramState(IntArray(puzzle.w * puzzle.h))

    /** Sets [cells] to [value] (UNKNOWN/FILLED/EMPTY). Filling a cell that is empty in the picture counts as a mistake. */
    fun paint(p: NonogramPuzzle, s: NonogramState, cells: Collection<Int>, value: Int): NonogramState {
        val out = s.cells.copyOf()
        var changed = false
        var mistakes = s.mistakes
        for (c in cells) {
            if (c !in out.indices || out[c] == value) continue
            out[c] = value
            changed = true
            if (value == NonogramLogic.FILLED && !p.solution[c]) mistakes++
        }
        return if (changed) s.copy(cells = out, moves = s.moves + 1, mistakes = mistakes) else s
    }

    /** Value a drag starting on [cell] should paint: toggles between [mode] and unknown. */
    fun dragValue(s: NonogramState, cell: Int, mode: Int): Int = if (s.cells[cell] == mode) NonogramLogic.UNKNOWN else mode

    fun rowDone(p: NonogramPuzzle, s: NonogramState, r: Int) =
        NonogramLogic.runs(BooleanArray(p.w) { s.cells[r * p.w + it] == NonogramLogic.FILLED }).contentEquals(p.rowClues[r])

    fun colDone(p: NonogramPuzzle, s: NonogramState, c: Int) =
        NonogramLogic.runs(BooleanArray(p.h) { s.cells[it * p.w + c] == NonogramLogic.FILLED }).contentEquals(p.colClues[c])

    override fun isSolved(puzzle: NonogramPuzzle, state: NonogramState) =
        (0 until puzzle.h).all { rowDone(puzzle, state, it) } && (0 until puzzle.w).all { colDone(puzzle, state, it) }

    override fun progress(puzzle: NonogramPuzzle, state: NonogramState): Float {
        val filled = puzzle.solution.indices.count { puzzle.solution[it] && state.cells[it] == NonogramLogic.FILLED }
        return filled.toFloat() / puzzle.solution.count { it }.coerceAtLeast(1)
    }

    override fun moves(state: NonogramState) = state.moves
    override fun mistakes(state: NonogramState) = state.mistakes

    override fun hint(puzzle: NonogramPuzzle, state: NonogramState): Hint<NonogramState>? {
        if (isSolved(puzzle, state)) return null
        val wrong = state.cells.indices.filter { i ->
            (state.cells[i] == NonogramLogic.FILLED && !puzzle.solution[i]) || (state.cells[i] == NonogramLogic.EMPTY && puzzle.solution[i])
        }
        if (wrong.isNotEmpty()) {
            val fixed = state.cells.copyOf().also { arr -> wrong.forEach { arr[it] = NonogramLogic.UNKNOWN } }
            return Hint(state.copy(cells = fixed), "${wrong.size} cell${if (wrong.size > 1) "s don't" else " doesn't"} match the clues and ${if (wrong.size > 1) "have" else "has"} been cleared.", wrong)
        }
        val deduced = NonogramLogic.propagate(puzzle.w, puzzle.h, puzzle.rowClues, puzzle.colClues, state.cells)
        if (deduced != null) {
            // Prefer a line where the logic adds the most.
            for (r in 0 until puzzle.h) {
                val gained = (0 until puzzle.w).map { r * puzzle.w + it }.filter { state.cells[it] == NonogramLogic.UNKNOWN && deduced[it] != NonogramLogic.UNKNOWN }
                if (gained.isNotEmpty()) {
                    val fixed = state.cells.copyOf().also { arr -> gained.forEach { arr[it] = deduced[it] } }
                    return Hint(state.copy(cells = fixed), "The clues force these cells in row ${r + 1} (with what the columns already tell you).", gained)
                }
            }
        }
        val cell = puzzle.solution.indices.first { state.cells[it] == NonogramLogic.UNKNOWN }
        val fixed = state.cells.copyOf().also { it[cell] = if (puzzle.solution[cell]) NonogramLogic.FILLED else NonogramLogic.EMPTY }
        return Hint(state.copy(cells = fixed), "This cell needs deeper reasoning; here is its answer.", listOf(cell))
    }

    override fun encode(state: NonogramState) = Codec.encode(mapOf("c" to state.cells.joinToString(""), "m" to "${state.moves}", "e" to "${state.mistakes}"))

    override fun decode(puzzle: NonogramPuzzle, data: String): NonogramState? {
        val f = Codec.decode(data)
        val text = f["c"] ?: return null
        if (text.length != puzzle.w * puzzle.h) return null
        return NonogramState(IntArray(text.length) { (text[it] - '0').coerceIn(0, 2) }, f["m"]?.toIntOrNull() ?: 0, f["e"]?.toIntOrNull() ?: 0)
    }
}

class NonogramEngine : PuzzleEngine<NonogramPuzzle, NonogramState> {
    override val modeId = "nonogram"
    override val rules = NonogramRules
    override val variants = listOf(Variant("classic", "Classic", "Reveal the picture from the number clues."))

    override fun generate(spec: LevelSpec) = NonogramGenerator.generate(spec.difficulty, Rng(spec.seed))

    override fun info(puzzle: NonogramPuzzle) = PuzzleInfo(
        fingerprint = Fingerprint.grid(puzzle.w, puzzle.h, IntArray(puzzle.w * puzzle.h) { if (puzzle.solution[it]) 1 else 0 }, extra = "nonogram"),
        rating = puzzle.rating,
        sizeLabel = "${puzzle.w}×${puzzle.h}",
        variantId = "classic",
        variantLabel = "Classic",
        mechanics = if (puzzle.lineSolvable) emptyList() else listOf("deep-logic"),
    )

    override fun verify(puzzle: NonogramPuzzle): Boolean {
        val (rows, cols) = NonogramLogic.clues(puzzle.w, puzzle.h, puzzle.solution)
        if (rows.indices.any { !rows[it].contentEquals(puzzle.rowClues[it]) } || cols.indices.any { !cols[it].contentEquals(puzzle.colClues[it]) }) return false
        return NonogramLogic.count(puzzle.w, puzzle.h, puzzle.rowClues, puzzle.colClues, 2, Budget(200_000)) == 1
    }
}
