package com.mindgrid.engine.sudoku

import com.mindgrid.engine.core.Budget
import com.mindgrid.engine.core.Rng

/** Board geometry: n×n cells, boxes of boxRows×boxCols, optional main/anti diagonal constraints (X-Sudoku). */
class SudokuLayout private constructor(val size: Int, val boxRows: Int, val boxCols: Int, val diagonals: Boolean) {
    val cellCount = size * size
    /** Bits 1..size set. Digit d is bit (1 shl d). */
    val allMask = (1 shl (size + 1)) - 2
    val boxOf: IntArray
    val units: Array<IntArray>
    val unitsOfCell: Array<IntArray>
    val peers: Array<IntArray>

    init {
        val list = ArrayList<IntArray>()
        for (r in 0 until size) list += IntArray(size) { r * size + it }
        for (c in 0 until size) list += IntArray(size) { it * size + c }
        val boxesAcross = size / boxCols
        boxOf = IntArray(cellCount) { i -> ((i / size) / boxRows) * boxesAcross + ((i % size) / boxCols) }
        for (b in 0 until size) list += (0 until cellCount).filter { boxOf[it] == b }.toIntArray()
        if (diagonals) {
            list += IntArray(size) { it * size + it }
            list += IntArray(size) { it * size + (size - 1 - it) }
        }
        units = list.toTypedArray()
        unitsOfCell = Array(cellCount) { cell -> units.indices.filter { cell in units[it] }.toIntArray() }
        peers = Array(cellCount) { cell ->
            unitsOfCell[cell].flatMap { units[it].toList() }.filter { it != cell }.distinct().sorted().toIntArray()
        }
    }

    fun row(cell: Int) = cell / size
    fun col(cell: Int) = cell % size
    fun unitName(u: Int): String = when {
        u < size -> "row ${u + 1}"
        u < 2 * size -> "column ${u - size + 1}"
        u < 3 * size -> "box ${u - 2 * size + 1}"
        u == 3 * size -> "the main diagonal"
        else -> "the anti-diagonal"
    }
    fun cellName(cell: Int) = "R${row(cell) + 1}C${col(cell) + 1}"
    val label: String get() = "$size×$size" + if (diagonals) " X" else ""

    /** True if [grid] (0 = empty) has no digit repeated inside any unit. */
    fun isConsistent(grid: IntArray): Boolean {
        for (u in units) {
            var seen = 0
            for (c in u) {
                val v = grid[c]
                if (v == 0) continue
                val bit = 1 shl v
                if (seen and bit != 0) return false
                seen = seen or bit
            }
        }
        return true
    }

    fun isCompleteSolution(grid: IntArray): Boolean = grid.all { it in 1..size } && isConsistent(grid)

    companion object {
        private val cache = HashMap<String, SudokuLayout>()
        fun of(size: Int, diagonals: Boolean = false): SudokuLayout = synchronized(cache) {
            cache.getOrPut("$size/$diagonals") {
                when (size) {
                    4 -> SudokuLayout(4, 2, 2, diagonals)
                    6 -> SudokuLayout(6, 2, 3, diagonals)
                    9 -> SudokuLayout(9, 3, 3, diagonals)
                    else -> throw IllegalArgumentException("Unsupported Sudoku size $size")
                }
            }
        }
    }
}

/** Exact solver (bitmask backtracking with minimum-remaining-values ordering). */
object SudokuSolver {
    /**
     * Counts solutions of [grid] up to [limit]. Returns -1 if [budget] ran out before the answer was known.
     * The first solution found is copied into [firstSolution] when given.
     */
    fun count(
        layout: SudokuLayout,
        grid: IntArray,
        limit: Int = 2,
        budget: Budget = Budget(3_000_000),
        firstSolution: IntArray? = null,
        rng: Rng? = null,
    ): Int {
        val g = grid.copyOf()
        val used = IntArray(layout.units.size)
        for (i in g.indices) if (g[i] != 0) {
            val bit = 1 shl g[i]
            for (u in layout.unitsOfCell[i]) {
                if (used[u] and bit != 0) return 0
                used[u] = used[u] or bit
            }
        }
        var found = 0
        val digits = IntArray(layout.size)
        fun search(): Boolean {
            if (!budget.tick()) return true
            var best = -1
            var bestMask = 0
            var bestCount = 99
            for (i in g.indices) {
                if (g[i] != 0) continue
                var m = layout.allMask
                for (u in layout.unitsOfCell[i]) m = m and used[u].inv()
                val c = m.countOneBits()
                if (c < bestCount) {
                    bestCount = c
                    best = i
                    bestMask = m
                    if (c <= 1) break
                }
            }
            if (best < 0) {
                found++
                if (found == 1 && firstSolution != null) g.copyInto(firstSolution)
                return found >= limit
            }
            if (bestCount == 0) return false
            var n = 0
            var m = bestMask
            while (m != 0) {
                val bit = m and -m
                m = m xor bit
                digits[n++] = bit.countTrailingZeroBits()
            }
            val order = digits.copyOf(n)
            rng?.shuffle(order)
            for (d in order) {
                val bit = 1 shl d
                g[best] = d
                for (u in layout.unitsOfCell[best]) used[u] = used[u] or bit
                if (search()) return true
                g[best] = 0
                for (u in layout.unitsOfCell[best]) used[u] = used[u] and bit.inv()
            }
            return false
        }
        search()
        return if (found < limit && budget.exhausted) -1 else found
    }

    fun solve(layout: SudokuLayout, grid: IntArray): IntArray? {
        val out = IntArray(layout.cellCount)
        return if (count(layout, grid, limit = 1, firstSolution = out) == 1) out else null
    }

    /** A uniformly shuffled complete grid. */
    fun randomFull(layout: SudokuLayout, rng: Rng): IntArray {
        val out = IntArray(layout.cellCount)
        val r = count(layout, IntArray(layout.cellCount), limit = 1, firstSolution = out, rng = rng, budget = Budget(5_000_000))
        check(r == 1) { "could not fill a ${layout.label} grid" }
        return out
    }
}

/** Solving techniques, easiest first. [weight] feeds the difficulty rating. */
enum class Technique(val label: String, val weight: Int) {
    NAKED_SINGLE("Naked single", 1),
    HIDDEN_SINGLE("Hidden single", 2),
    LOCKED_CANDIDATES("Locked candidates", 4),
    NAKED_PAIR("Naked pair", 5),
    HIDDEN_PAIR("Hidden pair", 6),
    NAKED_TRIPLE("Naked triple", 7),
    X_WING("X-Wing", 9),
    XY_WING("XY-Wing", 10),
    TRIAL("Trial and error", 14),
}

data class LogicStep(
    val technique: Technique,
    /** (cell, digit) pairs to place. */
    val placements: List<Pair<Int, Int>>,
    /** (cell, digit) candidate eliminations. */
    val eliminations: List<Pair<Int, Int>>,
    val description: String,
    val focus: List<Int>,
)

/**
 * Human-style solver: applies named techniques in order of difficulty. Used to rate generated puzzles
 * (the hardest technique required sets the tier) and to produce explained hints.
 */
class LogicSolver(private val layout: SudokuLayout) {
    class Result(val solved: Boolean, val hardest: Technique, val stepCount: Int, val advancedSteps: Int)

    fun candidates(values: IntArray): IntArray {
        val cands = IntArray(layout.cellCount)
        for (i in values.indices) {
            if (values[i] != 0) continue
            var m = layout.allMask
            for (p in layout.peers[i]) if (values[p] != 0) m = m and (1 shl values[p]).inv()
            cands[i] = m
        }
        return cands
    }

    /** Solves as far as techniques up to [maxTech] allow. */
    fun solve(givens: IntArray, maxTech: Technique = Technique.XY_WING): Result {
        val values = givens.copyOf()
        val cands = candidates(values)
        var hardest = Technique.NAKED_SINGLE
        var steps = 0
        var advanced = 0
        while (values.any { it == 0 }) {
            val step = nextStep(values, cands, maxTech) ?: return Result(false, Technique.TRIAL, steps, advanced)
            apply(step, values, cands)
            steps++
            if (step.technique.weight > Technique.HIDDEN_SINGLE.weight) advanced++
            if (step.technique.weight > hardest.weight) hardest = step.technique
            if (steps > 2000) return Result(false, Technique.TRIAL, steps, advanced)
        }
        return Result(layout.isCompleteSolution(values), hardest, steps, advanced)
    }

    fun apply(step: LogicStep, values: IntArray, cands: IntArray) {
        for ((cell, d) in step.placements) {
            values[cell] = d
            cands[cell] = 0
            val bit = (1 shl d).inv()
            for (p in layout.peers[cell]) cands[p] = cands[p] and bit
        }
        for ((cell, d) in step.eliminations) cands[cell] = cands[cell] and (1 shl d).inv()
    }

    fun nextStep(values: IntArray, cands: IntArray, maxTech: Technique = Technique.XY_WING): LogicStep? {
        nakedSingle(values, cands)?.let { return it }
        hiddenSingle(values, cands)?.let { return it }
        if (maxTech.weight >= Technique.LOCKED_CANDIDATES.weight) lockedCandidates(values, cands)?.let { return it }
        if (maxTech.weight >= Technique.NAKED_PAIR.weight) nakedPair(values, cands)?.let { return it }
        if (maxTech.weight >= Technique.HIDDEN_PAIR.weight) hiddenPair(values, cands)?.let { return it }
        if (maxTech.weight >= Technique.NAKED_TRIPLE.weight) nakedTriple(values, cands)?.let { return it }
        if (maxTech.weight >= Technique.X_WING.weight) xWing(values, cands)?.let { return it }
        if (maxTech.weight >= Technique.XY_WING.weight) xyWing(values, cands)?.let { return it }
        return null
    }

    private fun digitsOf(mask: Int): List<Int> = (1..layout.size).filter { mask and (1 shl it) != 0 }

    private fun nakedSingle(values: IntArray, cands: IntArray): LogicStep? {
        for (i in values.indices) {
            if (values[i] == 0 && cands[i].countOneBits() == 1) {
                val d = cands[i].countTrailingZeroBits()
                return LogicStep(
                    Technique.NAKED_SINGLE, listOf(i to d), emptyList(),
                    "${layout.cellName(i)} can only be $d: every other digit already appears in its row, column or box.",
                    listOf(i),
                )
            }
        }
        return null
    }

    private fun hiddenSingle(values: IntArray, cands: IntArray): LogicStep? {
        // Boxes first: hidden singles in boxes are the easiest for people to spot.
        val order = (2 * layout.size until layout.units.size) + (0 until 2 * layout.size)
        for (u in order) {
            val unit = layout.units[u]
            for (d in 1..layout.size) {
                val bit = 1 shl d
                if (unit.any { values[it] == d }) continue
                var pos = -1
                var count = 0
                for (c in unit) if (values[c] == 0 && cands[c] and bit != 0) {
                    count++
                    pos = c
                }
                if (count == 1) {
                    return LogicStep(
                        Technique.HIDDEN_SINGLE, listOf(pos to d), emptyList(),
                        "$d has only one possible place in ${layout.unitName(u)}: ${layout.cellName(pos)}.",
                        unit.toList(),
                    )
                }
            }
        }
        return null
    }

    private fun lockedCandidates(values: IntArray, cands: IntArray): LogicStep? {
        for (a in layout.units.indices) {
            val unitA = layout.units[a]
            for (d in 1..layout.size) {
                val bit = 1 shl d
                val positions = unitA.filter { values[it] == 0 && cands[it] and bit != 0 }
                if (positions.size < 2) continue
                for (b in layout.unitsOfCell[positions[0]]) {
                    if (b == a) continue
                    val unitB = layout.units[b]
                    if (!positions.all { it in unitB }) continue
                    val elim = unitB.filter { it !in unitA && values[it] == 0 && cands[it] and bit != 0 }
                    if (elim.isNotEmpty()) {
                        return LogicStep(
                            Technique.LOCKED_CANDIDATES, emptyList(), elim.map { it to d },
                            "In ${layout.unitName(a)}, $d must be in ${layout.unitName(b)}, so $d is removed from the rest of ${layout.unitName(b)}.",
                            positions,
                        )
                    }
                }
            }
        }
        return null
    }

    private fun nakedPair(values: IntArray, cands: IntArray): LogicStep? {
        for (u in layout.units.indices) {
            val unit = layout.units[u]
            val pairs = unit.filter { values[it] == 0 && cands[it].countOneBits() == 2 }
            for (i in pairs.indices) for (j in i + 1 until pairs.size) {
                val m = cands[pairs[i]]
                if (cands[pairs[j]] != m) continue
                val elim = ArrayList<Pair<Int, Int>>()
                for (c in unit) if (c != pairs[i] && c != pairs[j] && values[c] == 0) {
                    for (d in digitsOf(m)) if (cands[c] and (1 shl d) != 0) elim += c to d
                }
                if (elim.isNotEmpty()) {
                    val ds = digitsOf(m)
                    return LogicStep(
                        Technique.NAKED_PAIR, emptyList(), elim,
                        "${layout.cellName(pairs[i])} and ${layout.cellName(pairs[j])} must hold ${ds[0]} and ${ds[1]}, so those digits leave the rest of ${layout.unitName(u)}.",
                        listOf(pairs[i], pairs[j]),
                    )
                }
            }
        }
        return null
    }

    private fun hiddenPair(values: IntArray, cands: IntArray): LogicStep? {
        for (u in layout.units.indices) {
            val unit = layout.units[u]
            val where = Array(layout.size + 1) { d ->
                if (d == 0 || unit.any { values[it] == d }) emptyList() else unit.filter { values[it] == 0 && cands[it] and (1 shl d) != 0 }
            }
            for (d1 in 1..layout.size) {
                if (where[d1].size != 2) continue
                for (d2 in d1 + 1..layout.size) {
                    if (where[d2] != where[d1]) continue
                    val keep = (1 shl d1) or (1 shl d2)
                    val elim = ArrayList<Pair<Int, Int>>()
                    for (c in where[d1]) for (d in digitsOf(cands[c] and keep.inv())) elim += c to d
                    if (elim.isNotEmpty()) {
                        return LogicStep(
                            Technique.HIDDEN_PAIR, emptyList(), elim,
                            "$d1 and $d2 can only go in ${layout.cellName(where[d1][0])} and ${layout.cellName(where[d1][1])} within ${layout.unitName(u)}, so those cells hold nothing else.",
                            where[d1],
                        )
                    }
                }
            }
        }
        return null
    }

    private fun nakedTriple(values: IntArray, cands: IntArray): LogicStep? {
        for (u in layout.units.indices) {
            val unit = layout.units[u]
            val cells = unit.filter { values[it] == 0 && cands[it].countOneBits() in 2..3 }
            for (i in cells.indices) for (j in i + 1 until cells.size) for (k in j + 1 until cells.size) {
                val m = cands[cells[i]] or cands[cells[j]] or cands[cells[k]]
                if (m.countOneBits() != 3) continue
                val trio = setOf(cells[i], cells[j], cells[k])
                val elim = ArrayList<Pair<Int, Int>>()
                for (c in unit) if (c !in trio && values[c] == 0) {
                    for (d in digitsOf(m)) if (cands[c] and (1 shl d) != 0) elim += c to d
                }
                if (elim.isNotEmpty()) {
                    return LogicStep(
                        Technique.NAKED_TRIPLE, emptyList(), elim,
                        "Three cells of ${layout.unitName(u)} share only the digits ${digitsOf(m).joinToString()}, so those digits leave the rest of the unit.",
                        trio.toList(),
                    )
                }
            }
        }
        return null
    }

    private fun xWing(values: IntArray, cands: IntArray): LogicStep? {
        val n = layout.size
        for (d in 1..n) {
            val bit = 1 shl d
            for (orientation in 0..1) {
                // orientation 0: base = rows, cover = columns; 1: the transpose.
                val lines = (0 until n).map { line ->
                    (0 until n).filter { pos ->
                        val cell = if (orientation == 0) line * n + pos else pos * n + line
                        values[cell] == 0 && cands[cell] and bit != 0
                    }
                }
                for (a in 0 until n) {
                    if (lines[a].size != 2) continue
                    for (b in a + 1 until n) {
                        if (lines[b] != lines[a]) continue
                        val elim = ArrayList<Pair<Int, Int>>()
                        for (pos in lines[a]) for (other in 0 until n) {
                            if (other == a || other == b) continue
                            val cell = if (orientation == 0) other * n + pos else pos * n + other
                            if (values[cell] == 0 && cands[cell] and bit != 0) elim += cell to d
                        }
                        if (elim.isNotEmpty()) {
                            val focus = lines[a].flatMap { pos ->
                                listOf(a, b).map { line -> if (orientation == 0) line * n + pos else pos * n + line }
                            }
                            val lineName = if (orientation == 0) "rows" else "columns"
                            return LogicStep(
                                Technique.X_WING, emptyList(), elim,
                                "X-Wing on $d: in $lineName ${a + 1} and ${b + 1} it fits only in the same two places, so it is removed elsewhere along them.",
                                focus,
                            )
                        }
                    }
                }
            }
        }
        return null
    }

    private fun xyWing(values: IntArray, cands: IntArray): LogicStep? {
        val bivalue = values.indices.filter { values[it] == 0 && cands[it].countOneBits() == 2 }
        for (pivot in bivalue) {
            val pm = cands[pivot]
            val wings = layout.peers[pivot].filter { values[it] == 0 && cands[it].countOneBits() == 2 && (cands[it] and pm).countOneBits() == 1 }
            for (i in wings.indices) for (j in i + 1 until wings.size) {
                val a = wings[i]
                val b = wings[j]
                val ma = cands[a]
                val mb = cands[b]
                val zMask = ma and mb and pm.inv()
                if (zMask.countOneBits() != 1) continue
                if ((ma and pm) == (mb and pm)) continue
                val z = zMask.countTrailingZeroBits()
                val elim = layout.peers[a].filter { it != b && it != pivot && it in layout.peers[b] && values[it] == 0 && cands[it] and zMask != 0 }
                if (elim.isNotEmpty()) {
                    return LogicStep(
                        Technique.XY_WING, emptyList(), elim.map { it to z },
                        "XY-Wing: whichever digit ${layout.cellName(pivot)} takes, ${layout.cellName(a)} or ${layout.cellName(b)} becomes $z, so cells seeing both cannot be $z.",
                        listOf(pivot, a, b),
                    )
                }
            }
        }
        return null
    }
}
