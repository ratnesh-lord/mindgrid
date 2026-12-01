package com.mindgrid.engine.queens

import com.mindgrid.engine.core.Budget
import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.Grid
import com.mindgrid.engine.core.Progression
import com.mindgrid.engine.core.Rng
import kotlin.math.abs
import kotlin.math.ln

/**
 * Two rule sets:
 *  - CLASSIC: place N queens so no two share a row, column or diagonal (chess queen moves).
 *    Puzzles may pre-place queens and restrict cells; constrained puzzles have exactly one solution.
 *  - REGIONS: one queen per row, column and coloured region, and no two queens touch (even diagonally).
 */
enum class QueensVariant { CLASSIC, REGIONS }

class QueensPuzzle(
    val n: Int,
    val variant: QueensVariant,
    /** Region id per cell for REGIONS, null for CLASSIC. */
    val regions: IntArray?,
    /** Pre-placed queens (cell indices); the player cannot move them. */
    val fixed: Set<Int>,
    /** Restricted cells that may not hold a queen. */
    val blocked: BooleanArray,
    /** solution[row] = column of the queen. */
    val solution: IntArray,
    /** False for open classic boards, where any valid arrangement is accepted. */
    val unique: Boolean,
    val difficulty: Difficulty,
    val rating: Int,
) {
    val cellCount get() = n * n
    fun solutionCells(): Set<Int> = solution.indices.map { it * n + solution[it] }.toSet()
}

object QueensLogic {
    /** Do queens on [a] and [b] conflict under the puzzle's rules? */
    fun attacks(p: QueensPuzzle, a: Int, b: Int): Boolean {
        if (a == b) return false
        val n = p.n
        val ra = a / n
        val ca = a % n
        val rb = b / n
        val cb = b % n
        if (ra == rb || ca == cb) return true
        return when (p.variant) {
            QueensVariant.CLASSIC -> abs(ra - rb) == abs(ca - cb)
            QueensVariant.REGIONS -> p.regions!![a] == p.regions[b] || (abs(ra - rb) <= 1 && abs(ca - cb) <= 1)
        }
    }

    /** Solutions as column-per-row arrays, up to [limit]. Returns null if the budget ran out first. */
    fun solve(p: QueensPuzzle, limit: Int, budget: Budget = Budget(2_000_000), extraQueens: Set<Int> = emptySet()): List<IntArray>? =
        solve(p.n, p.variant, p.regions, p.fixed + extraQueens, p.blocked, limit, budget)

    fun solve(
        n: Int, variant: QueensVariant, regions: IntArray?, fixed: Set<Int>, blocked: BooleanArray,
        limit: Int, budget: Budget = Budget(2_000_000),
    ): List<IntArray>? {
        val fixedCol = IntArray(n) { -1 }
        for (q in fixed) {
            if (fixedCol[q / n] >= 0 && fixedCol[q / n] != q % n) return emptyList()
            fixedCol[q / n] = q % n
        }
        val out = ArrayList<IntArray>()
        val cols = IntArray(n) { -1 }
        var colMask = 0
        var d1 = 0L
        var d2 = 0L
        var regionMask = 0
        fun place(r: Int): Boolean {
            if (!budget.tick()) return true
            if (r == n) {
                out += cols.copyOf()
                return out.size >= limit
            }
            val range = if (fixedCol[r] >= 0) fixedCol[r]..fixedCol[r] else 0 until n
            for (c in range) {
                val cell = r * n + c
                if (blocked[cell] && fixedCol[r] != c) continue
                if (colMask and (1 shl c) != 0) continue
                when (variant) {
                    QueensVariant.CLASSIC -> {
                        if (d1 and (1L shl (r + c)) != 0L || d2 and (1L shl (r - c + n - 1)) != 0L) continue
                    }
                    QueensVariant.REGIONS -> {
                        if (regionMask and (1 shl regions!![cell]) != 0) continue
                        if (r > 0 && abs(cols[r - 1] - c) <= 1) continue
                    }
                }
                cols[r] = c
                colMask = colMask or (1 shl c)
                d1 = d1 or (1L shl (r + c))
                d2 = d2 or (1L shl (r - c + n - 1))
                if (variant == QueensVariant.REGIONS) regionMask = regionMask or (1 shl regions!![cell])
                if (place(r + 1)) return true
                colMask = colMask and (1 shl c).inv()
                d1 = d1 and (1L shl (r + c)).inv()
                d2 = d2 and (1L shl (r - c + n - 1)).inv()
                if (variant == QueensVariant.REGIONS) regionMask = regionMask and (1 shl regions!![cell]).inv()
                cols[r] = -1
            }
            return false
        }
        place(0)
        return if (out.size < limit && budget.exhausted) null else out
    }
}

object QueensGenerator {

    fun size(tier: Difficulty, t: Double, variant: QueensVariant): Int = when (variant) {
        QueensVariant.CLASSIC -> when (tier) {
            Difficulty.BEGINNER -> Progression.lerp(4, 5, t)
            Difficulty.EASY -> 6
            Difficulty.NORMAL -> 7
            Difficulty.MEDIUM -> 8
            Difficulty.HARD -> Progression.lerp(8, 9, t)
            Difficulty.EXPERT -> Progression.lerp(9, 10, t)
            Difficulty.MASTER -> Progression.lerp(10, 11, t)
            Difficulty.INSANE -> 12
        }
        QueensVariant.REGIONS -> when (tier) {
            Difficulty.BEGINNER -> 5
            Difficulty.EASY -> 6
            Difficulty.NORMAL -> 7
            Difficulty.MEDIUM -> 8
            Difficulty.HARD -> Progression.lerp(8, 9, t)
            Difficulty.EXPERT -> 9
            // Capped at 10: larger region boards take seconds to make unique on a phone.
            Difficulty.MASTER -> Progression.lerp(9, 10, t)
            Difficulty.INSANE -> 10
        }
    }

    /** Open board (no constraints): any valid arrangement solves it. */
    fun open(n: Int, tier: Difficulty, rng: Rng): QueensPuzzle {
        val sol = randomClassicSolution(n, rng)
        val count = QueensLogic.solve(n, QueensVariant.CLASSIC, null, emptySet(), BooleanArray(n * n), 1000)?.size ?: 1000
        val rating = (8 * n - 20 - ln(count.toDouble()) * 3).toInt().coerceIn(1, 100)
        return QueensPuzzle(n, QueensVariant.CLASSIC, null, emptySet(), BooleanArray(n * n), sol, false, tier, rating)
    }

    /**
     * Constrained classic board with exactly one solution. Start from a random solution S; while another
     * solution S' exists, block one of S''s queen squares (or pre-place one of S's queens), which rules S' out
     * and keeps S valid. Harder tiers then drop constraints that are not needed for uniqueness.
     */
    fun constrained(n: Int, tier: Difficulty, rng: Rng): QueensPuzzle {
        val sol = randomClassicSolution(n, rng)
        val blocked = BooleanArray(n * n)
        val fixed = LinkedHashSet<Int>()
        val fixChance = when {
            tier <= Difficulty.EASY -> 0.35
            tier <= Difficulty.HARD -> 0.2
            else -> 0.1
        }
        var guard = 0
        while (guard++ < 400) {
            val sols = QueensLogic.solve(n, QueensVariant.CLASSIC, null, fixed, blocked, 6) ?: break
            val alts = sols.filter { !it.contentEquals(sol) }
            if (alts.isEmpty()) break
            // Rule out every alternative found in this round (each by one square), then re-check.
            for (alt in alts) {
                val rows = (0 until n).filter { alt[it] != sol[it] }
                if (rows.any { r -> blocked[r * n + alt[r]] }) continue
                val r = rng.pick(rows)
                if (rng.chance(fixChance)) fixed += r * n + sol[r] else blocked[r * n + alt[r]] = true
            }
        }
        if (tier >= Difficulty.MEDIUM) minimise(n, QueensVariant.CLASSIC, null, fixed, blocked, rng)
        val nodes = Budget(5_000_000)
        QueensLogic.solve(n, QueensVariant.CLASSIC, null, fixed, blocked, 2, nodes)
        val constraintShare = (blocked.count { it } + 2.0 * fixed.size) / (n * n)
        val rating = (6 * n - 15 + 4 * ln(1.0 + nodes.used) - 40 * constraintShare).toInt().coerceIn(1, 100)
        return QueensPuzzle(n, QueensVariant.CLASSIC, null, fixed, blocked, sol, true, tier, rating)
    }

    private fun minimise(n: Int, variant: QueensVariant, regions: IntArray?, fixed: MutableSet<Int>, blocked: BooleanArray, rng: Rng) {
        for (cell in rng.shuffled(blocked.indices.filter { blocked[it] })) {
            blocked[cell] = false
            if (QueensLogic.solve(n, variant, regions, fixed, blocked, 2)?.size != 1) blocked[cell] = true
        }
        for (cell in rng.shuffled(fixed.toList())) {
            fixed -= cell
            if (QueensLogic.solve(n, variant, regions, fixed, blocked, 2)?.size != 1) fixed += cell
        }
    }

    /**
     * Regions board (LinkedIn Queens rules) with exactly one solution. Regions grow from a random valid
     * placement; while another solution exists, a cell holding one of its extra queens is handed to a
     * neighbouring region, which puts two of that solution's queens in one region.
     */
    fun regions(n: Int, tier: Difficulty, rng: Rng): QueensPuzzle? {
        val sol = randomRegionsPlacement(n, rng) ?: return null
        val grid = Grid.of(n, n)
        val region = IntArray(n * n) { -1 }
        for (r in 0 until n) region[r * n + sol[r]] = r
        // Random growth: repeatedly extend a random region into a random free neighbouring cell.
        var free = n * n - n
        // About a third of the regions grow slowly and stay small: small regions pin queens down early,
        // which is what makes LinkedIn-style boards logically solvable (and keeps the repair below short).
        val weights = DoubleArray(n) { if (rng.chance(0.35)) 0.08 else 0.7 + rng.nextDouble() * 1.5 }
        while (free > 0) {
            val reg = rng.weightedIndex(weights)
            val frontier = (0 until n * n).filter { region[it] == reg }.flatMap { c -> grid.n4[c].filter { region[it] < 0 } }
            if (frontier.isEmpty()) {
                weights[reg] = 0.0
                if (weights.all { it == 0.0 }) return null
                continue
            }
            region[rng.pick(frontier)] = reg
            free--
        }
        val solCells = (0 until n).map { it * n + sol[it] }.toSet()
        val noBlocks = BooleanArray(n * n)
        fun count(cap: Int) = QueensLogic.solve(n, QueensVariant.REGIONS, region, emptySet(), noBlocks, cap, Budget(400_000))?.size ?: cap
        // Greedy repair: among several cell moves that break current alternative solutions, apply the one
        // that leaves the fewest solutions. Every move keeps the intended solution valid.
        var current = count(32)
        var guard = 0
        while (current > 1 && guard++ < 150) {
            val sols = QueensLogic.solve(n, QueensVariant.REGIONS, region, emptySet(), noBlocks, 6) ?: return null
            val alts = sols.filter { !it.contentEquals(sol) }
            if (alts.isEmpty()) break
            val moves = ArrayList<Pair<Int, Int>>()
            for (alt in alts.take(4)) for (r in 0 until n) {
                if (alt[r] == sol[r]) continue
                val cell = r * n + alt[r]
                if (cell in solCells) continue
                val own = region[cell]
                for (target in grid.n4[cell].map { region[it] }.filter { it != own }.distinct()) {
                    region[cell] = target
                    if (connected(region, own, n)) moves += cell to target
                    region[cell] = own
                }
            }
            if (moves.isEmpty()) return null
            var best: Pair<Int, Int>? = null
            var bestCount = Int.MAX_VALUE
            for ((cell, target) in rng.shuffled(moves.distinct()).take(6)) {
                val own = region[cell]
                region[cell] = target
                val c = count(32)
                region[cell] = own
                if (c in 1 until bestCount) {
                    bestCount = c
                    best = cell to target
                    if (c == 1) break
                }
            }
            val (cell, target) = best ?: return null
            region[cell] = target
            current = bestCount
        }
        if (QueensLogic.solve(n, QueensVariant.REGIONS, region, emptySet(), noBlocks, 2)?.size != 1) return null
        val explained = QueensExplainer.explain(QueensPuzzle(n, QueensVariant.REGIONS, region, emptySet(), noBlocks, sol, true, tier, 0))
        val rating = (7 * n - 22 + 2.2 * explained.probeSteps + 0.8 * explained.steps.size).toInt().coerceIn(1, 100)
        return QueensPuzzle(n, QueensVariant.REGIONS, region, emptySet(), noBlocks, sol, true, tier, rating)
    }

    private fun connected(region: IntArray, id: Int, n: Int): Boolean {
        val cells = region.indices.filter { region[it] == id }
        if (cells.isEmpty()) return false
        val grid = Grid.of(n, n)
        val active = BooleanArray(n * n) { region[it] == id }
        return grid.isConnected(active)
    }

    fun randomClassicSolution(n: Int, rng: Rng): IntArray {
        val cols = IntArray(n)
        val usedCol = BooleanArray(n)
        val usedD1 = BooleanArray(2 * n)
        val usedD2 = BooleanArray(2 * n)
        fun place(r: Int): Boolean {
            if (r == n) return true
            for (c in rng.shuffled((0 until n).toList())) {
                if (usedCol[c] || usedD1[r + c] || usedD2[r - c + n]) continue
                cols[r] = c
                usedCol[c] = true; usedD1[r + c] = true; usedD2[r - c + n] = true
                if (place(r + 1)) return true
                usedCol[c] = false; usedD1[r + c] = false; usedD2[r - c + n] = false
            }
            return false
        }
        check(place(0)) { "no $n-queens solution" }
        return cols
    }

    private fun randomRegionsPlacement(n: Int, rng: Rng): IntArray? {
        val cols = IntArray(n)
        val used = BooleanArray(n)
        fun place(r: Int): Boolean {
            if (r == n) return true
            for (c in rng.shuffled((0 until n).toList())) {
                if (used[c] || (r > 0 && abs(cols[r - 1] - c) <= 1)) continue
                cols[r] = c
                used[c] = true
                if (place(r + 1)) return true
                used[c] = false
            }
            return false
        }
        return if (place(0)) cols else null
    }
}

/** A deduction a person can follow. */
data class QueensStep(val text: String, val place: Int?, val eliminate: List<Int>, val focus: List<Int>)

/**
 * Human-style solver used for explained hints and the "explain the solution" sheet.
 * Techniques: single free square in a row/column/region; a region confined to one row or column (and the
 * reverse); and probing — a square is ruled out when a queen there would leave some row, column or region
 * with no free square.
 */
object QueensExplainer {
    class Explanation(val steps: List<QueensStep>, val complete: Boolean, val probeSteps: Int)

    fun units(p: QueensPuzzle): List<Pair<String, IntArray>> {
        val n = p.n
        val list = ArrayList<Pair<String, IntArray>>()
        for (r in 0 until n) list += "row ${r + 1}" to IntArray(n) { r * n + it }
        for (c in 0 until n) list += "column ${('A' + c)}" to IntArray(n) { it * n + c }
        if (p.variant == QueensVariant.REGIONS) {
            for (g in 0 until n) list += "the ${regionName(g)} region" to p.regions!!.indices.filter { p.regions[it] == g }.toIntArray()
        }
        return list
    }

    fun regionName(id: Int): String = REGION_NAMES[id % REGION_NAMES.size]

    val REGION_NAMES = listOf("purple", "orange", "blue", "green", "yellow", "pink", "teal", "red", "grey", "brown", "lime", "navy", "gold")

    fun cellName(p: QueensPuzzle, cell: Int) = "${'A' + cell % p.n}${cell / p.n + 1}"

    /** Initial candidate squares given the puzzle's fixed queens and restrictions plus [queens]. */
    fun candidates(p: QueensPuzzle, queens: Set<Int>): BooleanArray {
        val cand = BooleanArray(p.cellCount) { !p.blocked[it] }
        for (q in queens + p.fixed) {
            for (x in 0 until p.cellCount) if (x == q || QueensLogic.attacks(p, q, x)) cand[x] = false
        }
        return cand
    }

    /** Next deduction from the current [queens] and candidate grid, or null if none is found. */
    fun nextStep(p: QueensPuzzle, queens: Set<Int>, cand: BooleanArray): QueensStep? {
        val all = queens + p.fixed
        val units = units(p)
        val satisfied = units.map { (_, cells) -> cells.any { it in all } }
        // 1. A unit with a single free square.
        for ((i, unit) in units.withIndex()) {
            if (satisfied[i]) continue
            val free = unit.second.filter { cand[it] }
            if (free.size == 1) {
                return QueensStep("${unit.first.replaceFirstChar { it.uppercase() }} has only one free square, so its queen goes on ${cellName(p, free[0])}.", free[0], emptyList(), unit.second.toList())
            }
        }
        // 2. A unit whose free squares all lie inside another unit claims that unit.
        for ((i, a) in units.withIndex()) {
            if (satisfied[i]) continue
            val free = a.second.filter { cand[it] }
            if (free.isEmpty()) continue
            for ((j, b) in units.withIndex()) {
                if (i == j || satisfied[j]) continue
                if (!free.all { it in b.second }) continue
                val elim = b.second.filter { cand[it] && it !in a.second }
                if (elim.isNotEmpty()) {
                    return QueensStep("Every free square of ${a.first} lies in ${b.first}, so ${b.first}'s queen must be there: the rest of ${b.first} is ruled out.", null, elim, free)
                }
            }
        }
        // 3. Probing: a queen here would empty some unit.
        val order = (0 until p.cellCount).filter { cand[it] }
        for (x in order) {
            val after = cand.copyOf()
            for (y in 0 until p.cellCount) if (y == x || QueensLogic.attacks(p, x, y)) after[y] = false
            for ((i, unit) in units.withIndex()) {
                if (satisfied[i] || x in unit.second) continue
                if (unit.second.none { after[it] }) {
                    return QueensStep("A queen on ${cellName(p, x)} would leave ${unit.first} with no free square, so ${cellName(p, x)} is ruled out.", null, listOf(x), unit.second.toList() + x)
                }
            }
        }
        return null
    }

    /** Full explanation from the starting position (or from [queens]). */
    fun explain(p: QueensPuzzle, start: Set<Int> = emptySet()): Explanation {
        val queens = start.toMutableSet()
        val cand = candidates(p, queens)
        val steps = ArrayList<QueensStep>()
        var probes = 0
        while ((queens + p.fixed).size < p.n && steps.size < 400) {
            val step = nextStep(p, queens, cand) ?: return Explanation(steps, false, probes)
            steps += step
            if (step.text.startsWith("A queen on")) probes++
            if (step.place != null) {
                queens += step.place
                for (y in 0 until p.cellCount) if (y == step.place || QueensLogic.attacks(p, step.place, y)) cand[y] = false
            }
            for (e in step.eliminate) cand[e] = false
        }
        return Explanation(steps, true, probes)
    }
}
