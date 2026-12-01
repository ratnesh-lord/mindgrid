package com.mindgrid.engine.patches

import com.mindgrid.engine.core.Budget
import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.Progression
import com.mindgrid.engine.core.Rng
import kotlin.math.ln

/**
 * Patches (LinkedIn's Shikaku variant, launched March 2026).
 *
 * Rules: divide the grid into rectangular patches. Every (non-blocked) cell belongs to exactly one patch,
 * every patch contains exactly one clue, a clue's number (when shown) is the patch's area, and the clue's
 * shape icon constrains the patch: Square (w = h), Wide (w > h), Tall (h > w) or Any.
 */
enum class PatchShape(val label: String) {
    SQUARE("Square"),
    WIDE("Wide"),
    TALL("Tall"),
    ANY("Any shape");

    fun accepts(width: Int, height: Int): Boolean = when (this) {
        SQUARE -> width == height
        WIDE -> width > height
        TALL -> height > width
        ANY -> true
    }

    companion object {
        fun of(width: Int, height: Int): PatchShape = when {
            width == height -> SQUARE
            width > height -> WIDE
            else -> TALL
        }
    }
}

/** Inclusive rectangle in grid coordinates. */
data class Rect(val top: Int, val left: Int, val bottom: Int, val right: Int) {
    val width: Int get() = right - left + 1
    val height: Int get() = bottom - top + 1
    val area: Int get() = width * height

    fun contains(row: Int, col: Int): Boolean = row in top..bottom && col in left..right
    fun containsCell(cell: Int, w: Int): Boolean = contains(cell / w, cell % w)
    fun overlaps(o: Rect): Boolean = top <= o.bottom && o.top <= bottom && left <= o.right && o.left <= right

    fun cells(w: Int): IntArray {
        val out = IntArray(area)
        var k = 0
        for (r in top..bottom) for (c in left..right) out[k++] = r * w + c
        return out
    }

    companion object {
        fun spanning(a: Int, b: Int, w: Int): Rect =
            Rect(minOf(a / w, b / w), minOf(a % w, b % w), maxOf(a / w, b / w), maxOf(a % w, b % w))
    }
}

data class PatchClue(val cell: Int, val shape: PatchShape, val area: Int?)

class PatchesPuzzle(
    val w: Int,
    val h: Int,
    val blocked: BooleanArray,
    val clues: List<PatchClue>,
    /** solution[k] is the patch of clues[k]. */
    val solution: List<Rect>,
    val difficulty: Difficulty,
    val rating: Int,
) {
    val clueAt: IntArray = IntArray(w * h) { -1 }.also { arr -> clues.forEachIndexed { k, c -> arr[c.cell] = k } }
    val openCells: Int get() = blocked.count { !it }
}

/** Exact solver: enumerates candidate rectangles per clue, then searches for an exact cover. */
object PatchesSolver {

    class Stats(val solutions: Int, val nodes: Long, val avgCandidates: Double)

    fun candidates(w: Int, h: Int, blocked: BooleanArray, clues: List<PatchClue>): List<List<Rect>> {
        // Prefix sums of "obstacles" (blocked cells and clue cells) for O(1) rectangle queries.
        val obstacle = IntArray(w * h) { if (blocked[it]) 1000 else 0 }
        for (c in clues) obstacle[c.cell] += 1
        val pre = Array(h + 1) { IntArray(w + 1) }
        for (r in 0 until h) for (c in 0 until w) {
            pre[r + 1][c + 1] = obstacle[r * w + c] + pre[r][c + 1] + pre[r + 1][c] - pre[r][c]
        }
        fun sum(t: Int, l: Int, b: Int, rgt: Int) = pre[b + 1][rgt + 1] - pre[t][rgt + 1] - pre[b + 1][l] + pre[t][l]
        return clues.map { clue ->
            val r = clue.cell / w
            val c = clue.cell % w
            val out = ArrayList<Rect>()
            for (top in r downTo 0) {
                if (sum(top, c, r, c) != 1) break
                for (bottom in r until h) {
                    if (sum(top, c, bottom, c) != 1) break
                    val height = bottom - top + 1
                    for (left in c downTo 0) {
                        if (sum(top, left, bottom, c) != 1) break
                        for (right in c until w) {
                            if (sum(top, left, bottom, right) != 1) break
                            val width = right - left + 1
                            if (clue.area != null && width * height != clue.area) continue
                            if (!clue.shape.accepts(width, height)) continue
                            out += Rect(top, left, bottom, right)
                        }
                    }
                }
            }
            out
        }
    }

    /** Counts exact covers up to [limit]; -1 if the budget ran out first. */
    fun count(
        w: Int, h: Int, blocked: BooleanArray, clues: List<PatchClue>,
        limit: Int = 2, budget: Budget = Budget(400_000), first: Array<Rect?>? = null,
    ): Stats {
        val cands = candidates(w, h, blocked, clues)
        val words = (w * h + 63) / 64
        val masks = cands.map { list -> list.map { rect -> LongArray(words).also { m -> for (cell in rect.cells(w)) m[cell shr 6] = m[cell shr 6] or (1L shl (cell and 63)) } } }
        val avg = if (cands.isEmpty()) 0.0 else cands.sumOf { it.size }.toDouble() / cands.size
        if (cands.any { it.isEmpty() }) return Stats(0, 0, avg)
        val need = LongArray(words)
        for (cell in 0 until w * h) if (!blocked[cell]) need[cell shr 6] = need[cell shr 6] or (1L shl (cell and 63))
        val total = need.sumOf { it.countOneBits() }
        val covered = LongArray(words)
        val assigned = IntArray(clues.size) { -1 }
        var found = 0
        val union = LongArray(words)

        fun fits(m: LongArray): Boolean {
            for (i in 0 until words) if (m[i] and covered[i] != 0L) return false
            return true
        }

        fun search(placed: Int, coveredCount: Int): Boolean {
            if (!budget.tick()) return true
            if (placed == clues.size) {
                if (coveredCount == total) {
                    found++
                    if (found == 1 && first != null) for (k in clues.indices) first[k] = cands[k][assigned[k]]
                    return found >= limit
                }
                return false
            }
            // Choose the unassigned clue with the fewest fitting candidates; check every open cell stays coverable.
            var bestClue = -1
            var bestCount = Int.MAX_VALUE
            union.fill(0)
            for (k in clues.indices) {
                if (assigned[k] >= 0) continue
                var n = 0
                for (m in masks[k]) if (fits(m)) {
                    n++
                    for (i in 0 until words) union[i] = union[i] or m[i]
                }
                if (n == 0) return false
                if (n < bestCount) {
                    bestCount = n
                    bestClue = k
                }
            }
            for (i in 0 until words) if (need[i] and covered[i].inv() and union[i].inv() != 0L) return false
            val list = masks[bestClue]
            for (j in list.indices) {
                val m = list[j]
                if (!fits(m)) continue
                for (i in 0 until words) covered[i] = covered[i] or m[i]
                assigned[bestClue] = j
                if (search(placed + 1, coveredCount + cands[bestClue][j].area)) return true
                assigned[bestClue] = -1
                for (i in 0 until words) covered[i] = covered[i] and m[i].inv()
            }
            return false
        }
        search(0, 0)
        val solutions = if (found < limit && budget.exhausted) -1 else found
        return Stats(solutions, budget.used, avg)
    }
}

object PatchesGenerator {

    private class Params(
        val w: Int, val h: Int, val maxArea: Int, val anyShare: Double, val hideShare: Double,
        val blocked: Int, val attempts: Int,
    )

    private fun params(tier: Difficulty, t: Double): Params = when (tier) {
        Difficulty.BEGINNER -> Params(5, 5, 6, 0.0, 0.0, 0, 6)
        Difficulty.EASY -> Params(6, 6, 8, 0.25, 0.0, 0, 6)
        Difficulty.NORMAL -> Progression.lerp(6, 7, t).let { Params(it, it, 9, 0.4, 0.1, 0, 6) }
        Difficulty.MEDIUM -> Params(7, 7, 10, 0.5, 0.2, 0, 6)
        Difficulty.HARD -> Params(8, 8, 12, 0.55, 0.3, Progression.lerp(0, 2, t), 8)
        Difficulty.EXPERT -> Params(9, 9, 12, 0.6, 0.35, Progression.lerp(1, 3, t), 8)
        Difficulty.MASTER -> Params(10, 10, 14, 0.65, 0.4, Progression.lerp(2, 4, t), 8)
        Difficulty.INSANE -> Progression.lerp(11, 12, t).let { Params(it, it, 16, 0.75, 0.5, Progression.lerp(3, 5, t), 10) }
    }

    fun generate(tier: Difficulty, progress: Double, rng: Rng): PatchesPuzzle {
        val p = params(tier, progress)
        repeat(p.attempts) {
            val blocked = BooleanArray(p.w * p.h)
            repeat(p.blocked) { blocked[rng.nextInt(p.w * p.h)] = true }
            val rects = partition(p.w, p.h, blocked, p.maxArea, rng)
            var clues = rects.map { rect ->
                val cells = rect.cells(p.w)
                PatchClue(cells[rng.nextInt(cells.size)], PatchShape.of(rect.width, rect.height), rect.area)
            }
            val full = PatchesSolver.count(p.w, p.h, blocked, clues, budget = Budget(300_000))
            if (full.solutions != 1) return@repeat
            // Remove information clue by clue while the solution stays unique.
            val maxAny = (p.anyShare * clues.size).toInt()
            val maxHide = (p.hideShare * clues.size).toInt()
            var anyCount = 0
            var hideCount = 0
            for (k in rng.shuffled(clues.indices.toList())) {
                val clue = clues[k]
                val options = buildList {
                    if (anyCount < maxAny && clue.area != null && clue.area > 1) add(clue.copy(shape = PatchShape.ANY))
                    if (hideCount < maxHide && clue.shape != PatchShape.ANY && clue.area != null) add(clue.copy(area = null))
                }
                for (option in rng.shuffled(options)) {
                    val trial = clues.toMutableList().also { it[k] = option }
                    if (PatchesSolver.count(p.w, p.h, blocked, trial, budget = Budget(150_000)).solutions == 1) {
                        clues = trial
                        if (option.shape == PatchShape.ANY) anyCount++ else hideCount++
                        break
                    }
                }
            }
            val stats = PatchesSolver.count(p.w, p.h, blocked, clues, limit = 2, budget = Budget(600_000))
            if (stats.solutions != 1) return@repeat
            val rating = rating(p.w * p.h, clues, stats)
            return PatchesPuzzle(p.w, p.h, blocked, clues, rects, tier, rating)
        }
        // Fallback (practically unreachable): a fully informative puzzle of the same size made of strips is
        // always uniquely solvable because every clue shows its exact area and shape.
        return stripFallback(p.w, p.h, tier)
    }

    /** Greedy random partition into rectangles; anchors at the first free cell in row-major order. */
    internal fun partition(w: Int, h: Int, blocked: BooleanArray, maxArea: Int, rng: Rng): List<Rect> {
        val taken = blocked.copyOf()
        val out = ArrayList<Rect>()
        for (cell in 0 until w * h) {
            if (taken[cell]) continue
            val r = cell / w
            val c = cell % w
            var maxW = 0
            while (c + maxW < w && !taken[r * w + c + maxW]) maxW++
            val options = ArrayList<Pair<Int, Int>>()
            val weights = ArrayList<Double>()
            for (ww in 1..maxW) {
                var hh = 1
                while (true) {
                    if (ww * hh > maxArea) break
                    options += ww to hh
                    val a = ww * hh
                    weights += when {
                        a == 1 -> 0.04
                        a == 2 -> 0.35
                        a <= 4 -> 1.0
                        else -> 1.3
                    } * (if (ww > 5 || hh > 5) 0.4 else 1.0)
                    val nr = r + hh
                    if (nr >= h) break
                    var rowFree = true
                    for (x in c until c + ww) if (taken[nr * w + x]) { rowFree = false; break }
                    if (!rowFree) break
                    hh++
                }
            }
            val (ww, hh) = options[rng.weightedIndex(weights.toDoubleArray())]
            val rect = Rect(r, c, r + hh - 1, c + ww - 1)
            for (x in rect.cells(w)) taken[x] = true
            out += rect
        }
        return out
    }

    private fun rating(cells: Int, clues: List<PatchClue>, stats: PatchesSolver.Stats): Int {
        val hidden = clues.count { it.area == null }
        val any = clues.count { it.shape == PatchShape.ANY }
        val score = 10 * ln(cells.toDouble()) - 25 + 6 * ln(1.0 + stats.nodes) + 3.0 * stats.avgCandidates +
            30.0 * (hidden + 0.6 * any) / clues.size.coerceAtLeast(1)
        return score.toInt().coerceIn(1, 100)
    }

    private fun stripFallback(w: Int, h: Int, tier: Difficulty): PatchesPuzzle {
        val rects = (0 until h).map { Rect(it, 0, it, w - 1) }
        val clues = rects.map { PatchClue(it.top * w, PatchShape.WIDE, it.area) }
        return PatchesPuzzle(w, h, BooleanArray(w * h), clues, rects, tier, 1)
    }
}
