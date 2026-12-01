package com.mindgrid.engine.lightup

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
 * Light Up (Akari). Cell codes: [WHITE], [BLACK] (no number) or 0..4 (black with that many adjacent bulbs).
 * Rules: every white cell is lit (a bulb lights its row and column until a black cell), no bulb shines on
 * another bulb, and each numbered black cell touches exactly that many bulbs orthogonally.
 */
class LightUpPuzzle(
    val w: Int,
    val h: Int,
    val cells: IntArray,
    val solution: BooleanArray,
    val difficulty: Difficulty,
    val rating: Int,
) {
    fun isWhite(i: Int) = cells[i] == WHITE
    fun number(i: Int): Int? = cells[i].takeIf { it in 0..4 }

    /** For every white cell, all white cells that share its row or column segment (including itself). */
    val sight: Array<IntArray> = sightLines(w, h, cells)

    companion object {
        const val WHITE = -2
        const val BLACK = -1

        fun sightLines(w: Int, h: Int, cells: IntArray): Array<IntArray> = Array(w * h) { i ->
            if (cells[i] != WHITE) IntArray(0) else {
                val out = ArrayList<Int>()
                out += i
                val r = i / w
                val c = i % w
                for ((dr, dc) in listOf(0 to 1, 0 to -1, 1 to 0, -1 to 0)) {
                    var rr = r + dr
                    var cc = c + dc
                    while (rr in 0 until h && cc in 0 until w && cells[rr * w + cc] == WHITE) {
                        out += rr * w + cc
                        rr += dr
                        cc += dc
                    }
                }
                out.toIntArray()
            }
        }
    }
}

/** Exact solver with constraint propagation and binary branching, so solution counts are exact. */
class LightUpSolver(private val w: Int, private val h: Int, private val cells: IntArray) {
    private val n = w * h
    private val sight = LightUpPuzzle.sightLines(w, h, cells)
    private val whiteNeighbours = Array(n) { i -> Grid.of(w, h).n4[i].filter { cells[it] == LightUpPuzzle.WHITE }.toIntArray() }
    private val numbered = (0 until n).filter { cells[it] in 0..4 }
    private val whites = (0 until n).filter { cells[it] == LightUpPuzzle.WHITE }

    class Result(val solutions: Int, val nodes: Long, val first: BooleanArray?, val all: List<BooleanArray>)

    private var found = 0
    private var first: BooleanArray? = null
    private val collected = ArrayList<BooleanArray>()
    private var limit = 2
    private lateinit var budget: Budget

    fun solve(limit: Int = 2, budget: Budget = Budget(200_000), initialBulbs: BooleanArray? = null, forbidden: BooleanArray? = null): Result {
        this.limit = limit
        this.budget = budget
        found = 0
        first = null
        collected.clear()
        val state = IntArray(n) { if (cells[it] == LightUpPuzzle.WHITE) UNKNOWN else EMPTY }
        var ok = true
        if (forbidden != null) for (i in 0 until n) if (forbidden[i] && state[i] == UNKNOWN) state[i] = EMPTY
        if (initialBulbs != null) for (i in 0 until n) if (initialBulbs[i] && ok) ok = placeBulb(state, i)
        if (ok) search(state)
        val count = if (found < limit && budget.exhausted) -1 else found
        return Result(count, budget.used, first, collected.toList())
    }

    /** Applies forced deductions; returns false on contradiction. Public for hints. */
    fun propagate(state: IntArray): Boolean {
        var changed = true
        while (changed) {
            changed = false
            for (b in numbered) {
                val need = cells[b]
                var bulbs = 0
                var unknown = 0
                for (x in whiteNeighbours[b]) when (state[x]) {
                    BULB -> bulbs++
                    UNKNOWN -> unknown++
                }
                if (bulbs > need || bulbs + unknown < need) return false
                if (unknown > 0 && (bulbs == need || bulbs + unknown == need)) {
                    val placeBulbs = bulbs < need
                    for (x in whiteNeighbours[b]) if (state[x] == UNKNOWN) {
                        if (placeBulbs) {
                            if (!placeBulb(state, x)) return false
                        } else {
                            state[x] = EMPTY
                        }
                    }
                    changed = true
                }
            }
            for (c in whites) {
                var litNow = false
                var candidate = -1
                var count = 0
                for (s in sight[c]) {
                    if (state[s] == BULB) {
                        litNow = true
                        break
                    }
                    if (state[s] == UNKNOWN) {
                        count++
                        candidate = s
                    }
                }
                if (litNow) continue
                if (count == 0) return false
                if (count == 1) {
                    if (!placeBulb(state, candidate)) return false
                    changed = true
                }
            }
        }
        return true
    }

    fun placeBulb(state: IntArray, x: Int): Boolean {
        if (state[x] == EMPTY) return false
        state[x] = BULB
        for (s in sight[x]) if (s != x) {
            if (state[s] == BULB) return false
            state[s] = EMPTY
        }
        return true
    }

    private fun search(state: IntArray): Boolean {
        if (!budget.tick()) return true
        if (!propagate(state)) return false
        var bestCell = -1
        var bestCount = Int.MAX_VALUE
        for (c in whites) {
            if (sight[c].any { state[it] == BULB }) continue
            val count = sight[c].count { state[it] == UNKNOWN }
            if (count < bestCount) {
                bestCount = count
                bestCell = c
            }
        }
        if (bestCell < 0) {
            for (b in numbered) if (whiteNeighbours[b].count { state[it] == BULB } != cells[b]) return false
            found++
            val solution = BooleanArray(n) { state[it] == BULB }
            if (found == 1) first = solution
            collected += solution
            return found >= limit
        }
        val x = sight[bestCell].first { state[it] == UNKNOWN }
        val withBulb = state.copyOf()
        if (placeBulb(withBulb, x) && search(withBulb)) return true
        val without = state.copyOf()
        without[x] = EMPTY
        return search(without)
    }

    companion object {
        const val UNKNOWN = 0
        const val BULB = 1
        const val EMPTY = 2
    }
}

object LightUpGenerator {
    private class Params(val w: Int, val h: Int, val density: Double, val removeShare: Double, val attempts: Int)

    private fun params(tier: Difficulty, t: Double): Params = when (tier) {
        Difficulty.BEGINNER -> Params(6, 6, 0.22, 0.15, 12)
        Difficulty.EASY -> Params(7, 7, 0.21, 0.35, 12)
        Difficulty.NORMAL -> Progression.lerp(7, 8, t).let { Params(it, it, 0.2, 0.5, 12) }
        Difficulty.MEDIUM -> Params(8, 8, 0.2, 0.6, 12)
        Difficulty.HARD -> Params(9, 9, 0.19, 0.7, 14)
        Difficulty.EXPERT -> Params(10, 10, 0.19, 0.8, 14)
        Difficulty.MASTER -> Params(12, 12, 0.18, 0.9, 16)
        Difficulty.INSANE -> Progression.lerp(12, 14, t).let { Params(it, it, 0.18, 1.0, 16) }
    }

    /**
     * 1. Scatter black cells (180° symmetric) and light the board greedily: a bulb placed on any unlit cell
     *    can never see another bulb, so the result is a valid solution S.
     * 2. Number every black cell from S. While another solution S' exists, turn one of S''s extra bulbs into a
     *    numbered black cell (only if S still lights everything), which rules S' out and keeps S valid.
     * 3. Hide numbers while the solution stays unique, as far as the tier allows.
     */
    fun generate(tier: Difficulty, progress: Double, rng: Rng): LightUpPuzzle {
        val p = params(tier, progress)
        val n = p.w * p.h
        val grid = Grid.of(p.w, p.h)
        repeat(p.attempts) {
            val cells = IntArray(n) { LightUpPuzzle.WHITE }
            val target = (p.density * n).toInt()
            while (cells.count { it != LightUpPuzzle.WHITE } < target) {
                val i = rng.nextInt(n)
                cells[i] = LightUpPuzzle.BLACK
                cells[n - 1 - i] = LightUpPuzzle.BLACK
            }
            val sight = LightUpPuzzle.sightLines(p.w, p.h, cells)
            val bulbs = BooleanArray(n)
            val lit = BooleanArray(n)
            for (i in rng.shuffled((0 until n).toList())) {
                if (cells[i] != LightUpPuzzle.WHITE || lit[i]) continue
                bulbs[i] = true
                for (s in sight[i]) lit[s] = true
            }
            for (i in 0 until n) if (cells[i] == LightUpPuzzle.BLACK) cells[i] = grid.n4[i].count { bulbs[it] }
            if (!makeUnique(p.w, p.h, cells, bulbs, rng)) return@repeat
            val numbered = (0 until n).filter { cells[it] in 0..4 }
            val maxRemove = (p.removeShare * numbered.size).toInt()
            var removed = 0
            for (i in rng.shuffled(numbered)) {
                if (removed >= maxRemove) break
                val saved = cells[i]
                cells[i] = LightUpPuzzle.BLACK
                if (LightUpSolver(p.w, p.h, cells).solve(budget = Budget(150_000)).solutions == 1) removed++ else cells[i] = saved
            }
            val final = LightUpSolver(p.w, p.h, cells).solve(budget = Budget(400_000))
            if (final.solutions != 1) return@repeat
            val shown = 1.0 - removed.toDouble() / numbered.size.coerceAtLeast(1)
            val score = 12 * ln(n.toDouble()) - 30 + 7 * ln(1.0 + final.nodes) + 25 * (1 - shown)
            return LightUpPuzzle(p.w, p.h, cells.copyOf(), bulbs, tier, score.toInt().coerceIn(1, 100))
        }
        return fallback(p.w, p.h, tier)
    }

    private fun makeUnique(w: Int, h: Int, cells: IntArray, bulbs: BooleanArray, rng: Rng): Boolean {
        val n = w * h
        val grid = Grid.of(w, h)
        repeat(60) {
            val res = LightUpSolver(w, h, cells).solve(limit = 2, budget = Budget(300_000))
            if (res.solutions == 1) return true
            if (res.solutions <= 0) return false
            val alt = res.all.firstOrNull { !it.contentEquals(bulbs) } ?: return false
            var fixed = false
            for (x in rng.shuffled((0 until n).filter { alt[it] && !bulbs[it] })) {
                cells[x] = LightUpPuzzle.BLACK
                val sight = LightUpPuzzle.sightLines(w, h, cells)
                val lit = BooleanArray(n)
                for (i in 0 until n) if (bulbs[i]) for (s in sight[i]) lit[s] = true
                if ((0 until n).all { cells[it] != LightUpPuzzle.WHITE || lit[it] }) {
                    cells[x] = grid.n4[x].count { bulbs[it] }
                    fixed = true
                    break
                }
                cells[x] = LightUpPuzzle.WHITE
            }
            if (!fixed) return false
        }
        return false
    }

    /**
     * Guaranteed-unique fallback: white rows separated by black rows. Every white cell has a numbered black
     * cell above it (1 above the bulb, 0 elsewhere), which pins each row's single bulb.
     */
    private fun fallback(w: Int, h: Int, tier: Difficulty): LightUpPuzzle {
        val n = w * h
        val cells = IntArray(n) { LightUpPuzzle.BLACK }
        val bulbs = BooleanArray(n)
        for (r in 1 until h step 2) {
            for (c in 0 until w) cells[r * w + c] = LightUpPuzzle.WHITE
            bulbs[r * w + (r % w)] = true
        }
        val grid = Grid.of(w, h)
        for (i in 0 until n) if (cells[i] == LightUpPuzzle.BLACK) cells[i] = grid.n4[i].count { bulbs[it] }
        return LightUpPuzzle(w, h, cells, bulbs, tier, 1)
    }
}

/** Player marks: bulbs and "no bulb" dots. */
data class LightUpState(val bulbs: BooleanArray, val marks: BooleanArray, val moves: Int = 0)

object LightUpRules : GameRules<LightUpPuzzle, LightUpState> {
    override fun initialState(puzzle: LightUpPuzzle): LightUpState {
        val n = puzzle.w * puzzle.h
        return LightUpState(BooleanArray(n), BooleanArray(n))
    }

    /** Tap cycle on a white cell: empty → bulb → dot → empty. */
    fun cycle(puzzle: LightUpPuzzle, state: LightUpState, cell: Int): LightUpState {
        if (!puzzle.isWhite(cell)) return state
        val bulbs = state.bulbs.copyOf()
        val marks = state.marks.copyOf()
        when {
            bulbs[cell] -> {
                bulbs[cell] = false
                marks[cell] = true
            }
            marks[cell] -> marks[cell] = false
            else -> bulbs[cell] = true
        }
        return state.copy(bulbs = bulbs, marks = marks, moves = state.moves + 1)
    }

    fun setBulb(puzzle: LightUpPuzzle, state: LightUpState, cell: Int, on: Boolean): LightUpState {
        if (!puzzle.isWhite(cell) || state.bulbs[cell] == on) return state
        val bulbs = state.bulbs.copyOf().also { it[cell] = on }
        val marks = state.marks.copyOf().also { it[cell] = false }
        return state.copy(bulbs = bulbs, marks = marks, moves = state.moves + 1)
    }

    fun lit(puzzle: LightUpPuzzle, state: LightUpState): BooleanArray {
        val lit = BooleanArray(puzzle.w * puzzle.h)
        for (i in state.bulbs.indices) if (state.bulbs[i]) for (s in puzzle.sight[i]) lit[s] = true
        return lit
    }

    /** Bulbs that shine on another bulb. */
    fun clashingBulbs(puzzle: LightUpPuzzle, state: LightUpState): BooleanArray =
        BooleanArray(puzzle.w * puzzle.h) { i -> state.bulbs[i] && puzzle.sight[i].any { it != i && state.bulbs[it] } }

    /** -1 under, 0 satisfied, +1 over for numbered cells; null for others. */
    fun numberStatus(puzzle: LightUpPuzzle, state: LightUpState, cell: Int): Int? {
        val need = puzzle.number(cell) ?: return null
        val have = Grid.of(puzzle.w, puzzle.h).n4[cell].count { state.bulbs[it] }
        return have.compareTo(need).coerceIn(-1, 1)
    }

    override fun isSolved(puzzle: LightUpPuzzle, state: LightUpState): Boolean {
        val lit = lit(puzzle, state)
        val n = puzzle.w * puzzle.h
        for (i in 0 until n) {
            if (puzzle.isWhite(i) && !lit[i]) return false
            if (!puzzle.isWhite(i) && state.bulbs[i]) return false
            if (puzzle.number(i) != null && numberStatus(puzzle, state, i) != 0) return false
        }
        return clashingBulbs(puzzle, state).none { it }
    }

    override fun progress(puzzle: LightUpPuzzle, state: LightUpState): Float {
        val lit = lit(puzzle, state)
        val whites = (0 until puzzle.w * puzzle.h).count { puzzle.isWhite(it) }
        return lit.count { it }.toFloat() / whites.coerceAtLeast(1)
    }

    override fun moves(state: LightUpState) = state.moves
    override fun mistakes(state: LightUpState) = 0

    override fun hint(puzzle: LightUpPuzzle, state: LightUpState): Hint<LightUpState>? {
        if (isSolved(puzzle, state)) return null
        val n = puzzle.w * puzzle.h
        val wrong = (0 until n).firstOrNull { state.bulbs[it] && !puzzle.solution[it] }
        if (wrong != null) {
            return Hint(setBulb(puzzle, state, wrong, false), "This bulb is not part of the solution.", listOf(wrong))
        }
        // Prefer a bulb that pure propagation already forces from the current bulbs.
        val solver = LightUpSolver(puzzle.w, puzzle.h, puzzle.cells)
        val probe = IntArray(n) { if (puzzle.isWhite(it)) LightUpSolver.UNKNOWN else LightUpSolver.EMPTY }
        for (i in 0 until n) if (state.bulbs[i]) solver.placeBulb(probe, i)
        solver.propagate(probe)
        val forced = (0 until n).firstOrNull { probe[it] == LightUpSolver.BULB && !state.bulbs[it] }
        val cell = forced ?: (0 until n).first { puzzle.solution[it] && !state.bulbs[it] }
        val text = if (forced != null) "This bulb is forced by the numbers and unlit cells around it." else "Here is a bulb from the solution."
        return Hint(setBulb(puzzle, state, cell, true), text, listOf(cell))
    }

    override fun encode(state: LightUpState): String =
        Codec.encode(mapOf("b" to Codec.bools(state.bulbs), "x" to Codec.bools(state.marks), "m" to state.moves.toString()))

    override fun decode(puzzle: LightUpPuzzle, data: String): LightUpState? {
        val f = Codec.decode(data)
        val n = puzzle.w * puzzle.h
        val bulbs = Codec.bools(f["b"], n) ?: return null
        val marks = Codec.bools(f["x"], n) ?: return null
        return LightUpState(bulbs, marks, f["m"]?.toIntOrNull() ?: 0)
    }
}

class LightUpEngine : PuzzleEngine<LightUpPuzzle, LightUpState> {
    override val modeId = "light_up"
    override val rules = LightUpRules
    override val variants = listOf(Variant("classic", "Classic", "Light every white cell with bulbs."))

    override fun generate(spec: LevelSpec) = LightUpGenerator.generate(spec.difficulty, spec.progress, Rng(spec.seed))

    override fun info(puzzle: LightUpPuzzle) = PuzzleInfo(
        fingerprint = Fingerprint.grid(puzzle.w, puzzle.h, puzzle.cells.map { it + 3 }.toIntArray(), extra = "lightup"),
        rating = puzzle.rating,
        sizeLabel = "${puzzle.w}×${puzzle.h}",
        variantId = "classic",
        variantLabel = "Classic",
        mechanics = if (puzzle.cells.any { it == LightUpPuzzle.BLACK }) listOf("unnumbered-walls") else emptyList(),
    )

    override fun verify(puzzle: LightUpPuzzle): Boolean {
        val state = LightUpState(puzzle.solution, BooleanArray(puzzle.w * puzzle.h))
        if (!LightUpRules.isSolved(puzzle, state)) return false
        val r = LightUpSolver(puzzle.w, puzzle.h, puzzle.cells).solve(budget = Budget(5_000_000))
        return r.solutions == 1 && r.first!!.contentEquals(puzzle.solution)
    }
}
