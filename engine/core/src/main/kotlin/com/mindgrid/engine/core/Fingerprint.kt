package com.mindgrid.engine.core

/**
 * Canonical fingerprints used to detect duplicate or near-identical puzzles. A puzzle and its rotations,
 * reflections and (optionally) colour/number relabellings produce the same fingerprint.
 */
object Fingerprint {

    /**
     * Fingerprint of a w×h grid of values. With [relabel], positive values are renamed in order of first
     * appearance so that, for example, swapping two colours in Dot Connect does not create a "new" puzzle.
     * [extra] adds non-grid data (clues, targets) to the hash.
     */
    fun grid(w: Int, h: Int, values: IntArray, relabel: Boolean = false, extra: String = ""): String {
        require(values.size == w * h)
        var best = Long.MAX_VALUE
        val transforms = if (w == h) 8 else 4
        val buf = IntArray(values.size)
        for (t in 0 until transforms) {
            val (tw, th) = if (t >= 4) h to w else w to h
            for (r in 0 until h) for (c in 0 until w) {
                val (nr, nc) = map(t, r, c, w, h)
                buf[nr * tw + nc] = values[r * w + c]
            }
            if (relabel) relabelInPlace(buf)
            val hash = hashInts(buf, tw, th, extra)
            if (hash < best) best = hash
        }
        return best.toULong().toString(16).padStart(16, '0')
    }

    /** Fingerprint of an arbitrary string description (for puzzles that are not grid shaped). */
    fun text(description: String): String = Seeds.hash(description).toULong().toString(16).padStart(16, '0')

    // t in 0..3: identity, mirror columns, mirror rows, rotate 180. t in 4..7 (square only): transposes.
    private fun map(t: Int, r: Int, c: Int, w: Int, h: Int): Pair<Int, Int> = when (t) {
        0 -> r to c
        1 -> r to (w - 1 - c)
        2 -> (h - 1 - r) to c
        3 -> (h - 1 - r) to (w - 1 - c)
        4 -> c to r
        5 -> c to (h - 1 - r)
        6 -> (w - 1 - c) to r
        else -> (w - 1 - c) to (h - 1 - r)
    }

    private fun relabelInPlace(buf: IntArray) {
        val map = HashMap<Int, Int>()
        for (i in buf.indices) {
            val v = buf[i]
            if (v > 0) buf[i] = map.getOrPut(v) { map.size + 1 }
        }
    }

    private fun hashInts(values: IntArray, w: Int, h: Int, extra: String): Long {
        var acc = Seeds.combine(w.toLong(), h.toLong(), Seeds.hash(extra))
        for (v in values) acc = Seeds.mix64(acc xor (v.toLong() + Seeds.GOLDEN))
        return acc
    }
}
