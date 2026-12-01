package com.mindgrid.engine.core

/**
 * Geometry of a w×h grid whose cells are numbered row-major (index = row * w + col).
 * Neighbour tables are precomputed once per board size.
 */
class Grid(val w: Int, val h: Int) {
    val size: Int = w * h

    fun index(row: Int, col: Int): Int = row * w + col
    fun row(index: Int): Int = index / w
    fun col(index: Int): Int = index % w
    fun inside(row: Int, col: Int): Boolean = row in 0 until h && col in 0 until w

    /** Orthogonal neighbours (up, right, down, left order filtered to the board). */
    val n4: Array<IntArray> = Array(size) { i ->
        val r = i / w
        val c = i % w
        buildList {
            if (r > 0) add(i - w)
            if (c < w - 1) add(i + 1)
            if (r < h - 1) add(i + w)
            if (c > 0) add(i - 1)
        }.toIntArray()
    }

    /** King-move neighbours (orthogonal and diagonal). */
    val n8: Array<IntArray> = Array(size) { i ->
        val r = i / w
        val c = i % w
        buildList {
            for (dr in -1..1) for (dc in -1..1) {
                if (dr == 0 && dc == 0) continue
                val rr = r + dr
                val cc = c + dc
                if (rr in 0 until h && cc in 0 until w) add(rr * w + cc)
            }
        }.toIntArray()
    }

    fun adjacent4(a: Int, b: Int): Boolean {
        val dr = kotlin.math.abs(row(a) - row(b))
        val dc = kotlin.math.abs(col(a) - col(b))
        return dr + dc == 1
    }

    fun adjacent8(a: Int, b: Int): Boolean {
        if (a == b) return false
        return kotlin.math.abs(row(a) - row(b)) <= 1 && kotlin.math.abs(col(a) - col(b)) <= 1
    }

    fun manhattan(a: Int, b: Int): Int = kotlin.math.abs(row(a) - row(b)) + kotlin.math.abs(col(a) - col(b))

    fun chebyshev(a: Int, b: Int): Int = maxOf(kotlin.math.abs(row(a) - row(b)), kotlin.math.abs(col(a) - col(b)))

    /** Neighbour lists restricted to [active] cells. */
    fun restricted(neighbours: Array<IntArray>, active: BooleanArray): Array<IntArray> =
        Array(size) { i -> if (!active[i]) IntArray(0) else neighbours[i].filter { active[it] }.toIntArray() }

    /** Is the set of [active] cells connected under [neighbours]? An empty set counts as connected. */
    fun isConnected(active: BooleanArray, neighbours: Array<IntArray> = n4): Boolean {
        val start = active.indexOfFirst { it }
        if (start < 0) return true
        val seen = BooleanArray(size)
        val stack = IntArray(size)
        var top = 0
        stack[top++] = start
        seen[start] = true
        var count = 1
        while (top > 0) {
            val v = stack[--top]
            for (n in neighbours[v]) if (active[n] && !seen[n]) {
                seen[n] = true
                count++
                stack[top++] = n
            }
        }
        return count == active.count { it }
    }

    override fun equals(other: Any?): Boolean = other is Grid && other.w == w && other.h == h
    override fun hashCode(): Int = w * 31 + h

    companion object {
        private val cache = HashMap<Long, Grid>()

        /** Shared, cached instance (neighbour tables are allocated once per size). */
        fun of(w: Int, h: Int): Grid = synchronized(cache) { cache.getOrPut(w.toLong() shl 32 or h.toLong()) { Grid(w, h) } }
    }
}
