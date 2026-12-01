package com.mindgrid.engine.core

import kotlin.math.exp

/**
 * Maps an endless career level number (1, 2, 3, ...) to a difficulty tier and a position inside that tier.
 * Tiers get longer as they get harder; Insane never ends, and its [progressInTier] keeps creeping
 * towards 1 so boards keep growing slowly up to each engine's maximum.
 */
object Progression {
    /** First career level of each tier, in [Difficulty] order. */
    val tierStarts: IntArray = intArrayOf(1, 9, 21, 41, 71, 111, 161, 231)

    fun tierFor(level: Int): Difficulty {
        val lv = level.coerceAtLeast(1)
        var tier = 0
        for (i in tierStarts.indices) if (lv >= tierStarts[i]) tier = i
        return Difficulty.entries[tier]
    }

    fun firstLevelOf(tier: Difficulty): Int = tierStarts[tier.ordinal]

    /** 0.0 at the first level of a tier, approaching 1.0 at its last level. */
    fun progressInTier(level: Int): Double {
        val lv = level.coerceAtLeast(1)
        val tier = tierFor(lv)
        val start = tierStarts[tier.ordinal]
        if (tier == Difficulty.INSANE) return 1.0 - exp(-(lv - start) / 120.0)
        val end = tierStarts[tier.ordinal + 1]
        return (lv - start).toDouble() / (end - start)
    }

    /** Linear interpolation helper used by engines to ramp parameters inside a tier. */
    fun lerp(from: Int, to: Int, t: Double): Int = (from + (to - from) * t.coerceIn(0.0, 1.0) + 0.5).toInt()

    fun lerp(from: Double, to: Double, t: Double): Double = from + (to - from) * t.coerceIn(0.0, 1.0)
}
