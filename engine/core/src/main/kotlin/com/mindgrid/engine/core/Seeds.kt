package com.mindgrid.engine.core

/** Stable 64-bit hashing used to derive puzzle seeds. Never change these functions: they define every level. */
object Seeds {
    const val GOLDEN: Long = -0x61c8864680b583ebL // 0x9E3779B97F4A7C15

    fun mix64(input: Long): Long {
        var z = input
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L // 0xBF58476D1CE4E5B9
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L // 0x94D049BB133111EB
        return z xor (z ushr 31)
    }

    /** FNV-1a over the UTF-16 code units of [text], finished with [mix64]. */
    fun hash(text: String): Long {
        var h = -0x340d631b7bdddcdbL // 0xcbf29ce484222325
        for (ch in text) {
            h = h xor (ch.code.toLong() and 0xff)
            h *= 0x100000001b3L
            h = h xor ((ch.code.toLong() ushr 8) and 0xff)
            h *= 0x100000001b3L
        }
        return mix64(h)
    }

    fun combine(vararg parts: Long): Long {
        var h = 0x6a09e667f3bcc909L
        for (p in parts) {
            h = mix64(h xor (p + GOLDEN + (h shl 6) + (h ushr 2)))
        }
        return h
    }

    /** Seed of career level [level] (1-based) of [modeId]: the same for every player, so levels can be compared. */
    fun career(modeId: String, level: Int): Long = combine(hash("career"), hash(modeId), level.toLong())

    /** Seed of the daily challenge for [epochDay] (days since 1970-01-01). */
    fun daily(modeId: String, epochDay: Long): Long = combine(hash("daily"), hash(modeId), epochDay)

    /** Seed of the weekly challenge for [weekIndex] (weeks since 1970-01-05, a Monday). */
    fun weekly(modeId: String, weekIndex: Long, slot: Int = 0): Long =
        combine(hash("weekly"), hash(modeId), weekIndex, slot.toLong())

    /** Seed for free play; [nonce] comes from the device so free-play puzzles differ between players. */
    fun freePlay(modeId: String, difficulty: Difficulty, nonce: Long): Long =
        combine(hash("free"), hash(modeId), difficulty.ordinal.toLong(), nonce)
}
