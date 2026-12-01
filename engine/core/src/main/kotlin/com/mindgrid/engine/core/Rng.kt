package com.mindgrid.engine.core

/**
 * Deterministic pseudo-random generator (xoshiro256** seeded through SplitMix64).
 *
 * Every puzzle is a pure function of its seed, so the generator is implemented here instead of relying
 * on a platform RNG whose algorithm could change between Kotlin, JVM or Android versions. That keeps
 * share codes and daily challenges identical on every device and every app version.
 */
class Rng(seed: Long) {
    private var s0: Long
    private var s1: Long
    private var s2: Long
    private var s3: Long

    init {
        var x = seed
        fun splitMix(): Long {
            x += Seeds.GOLDEN
            return Seeds.mix64(x)
        }
        s0 = splitMix()
        s1 = splitMix()
        s2 = splitMix()
        s3 = splitMix()
        if ((s0 or s1 or s2 or s3) == 0L) s0 = 1L
    }

    fun nextLong(): Long {
        val result = (s1 * 5).rotateLeft(7) * 9
        val t = s1 shl 17
        s2 = s2 xor s0
        s3 = s3 xor s1
        s1 = s1 xor s2
        s0 = s0 xor s3
        s2 = s2 xor t
        s3 = s3.rotateLeft(45)
        return result
    }

    /** Uniform integer in [0, bound). */
    fun nextInt(bound: Int): Int {
        require(bound > 0) { "bound must be positive: $bound" }
        val b = bound.toLong()
        while (true) {
            val r = nextLong() ushr 33 // 31 random bits
            val v = r % b
            if (r - v + (b - 1) < (1L shl 31)) return v.toInt()
        }
    }

    /** Uniform integer in [from, until). */
    fun nextInt(from: Int, until: Int): Int {
        require(until > from) { "empty range $from until $until" }
        return from + nextInt(until - from)
    }

    /** Uniform integer in [from, to] inclusive. */
    fun between(from: Int, to: Int): Int = if (to <= from) from else from + nextInt(to - from + 1)

    /** Uniform double in [0, 1). */
    fun nextDouble(): Double = (nextLong() ushr 11) * (1.0 / (1L shl 53))

    fun chance(probability: Double): Boolean = nextDouble() < probability

    fun nextBoolean(): Boolean = nextLong() < 0

    fun <T> pick(list: List<T>): T = list[nextInt(list.size)]

    fun pick(array: IntArray): Int = array[nextInt(array.size)]

    fun <T> shuffle(list: MutableList<T>) {
        for (i in list.size - 1 downTo 1) {
            val j = nextInt(i + 1)
            val tmp = list[i]
            list[i] = list[j]
            list[j] = tmp
        }
    }

    fun shuffle(array: IntArray) {
        for (i in array.size - 1 downTo 1) {
            val j = nextInt(i + 1)
            val tmp = array[i]
            array[i] = array[j]
            array[j] = tmp
        }
    }

    fun <T> shuffled(items: Iterable<T>): List<T> = items.toMutableList().also { shuffle(it) }

    /** Picks an index with probability proportional to [weights]. */
    fun weightedIndex(weights: DoubleArray): Int {
        val total = weights.sum()
        var r = nextDouble() * total
        for (i in weights.indices) {
            r -= weights[i]
            if (r < 0) return i
        }
        return weights.lastIndex
    }

    /** A new generator whose stream depends on this one's seed and [salt] but not on how much of this one was used. */
    fun fork(salt: Long): Rng = Rng(Seeds.combine(s0, s3, salt))
}
