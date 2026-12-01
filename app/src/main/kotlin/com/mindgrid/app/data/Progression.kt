package com.mindgrid.app.data

import com.mindgrid.engine.catalog.ChallengeKind
import com.mindgrid.engine.core.Difficulty
import kotlin.math.pow
import kotlin.math.roundToInt

/** XP rewards and player levels. */
object Xp {
    private val base = intArrayOf(10, 15, 20, 30, 45, 65, 90, 120)

    fun reward(difficulty: Difficulty, kind: ChallengeKind, hints: Int, perfect: Boolean, solved: Boolean): Int {
        if (!solved) return 2
        var xp = base[difficulty.ordinal].toDouble()
        if (hints == 0) xp *= 1.2
        if (perfect) xp *= 1.2
        xp *= when (kind) {
            ChallengeKind.DAILY -> 1.5
            ChallengeKind.WEEKLY -> 2.0
            else -> 1.0
        }
        return xp.roundToInt()
    }

    /** Total XP needed to reach [level] (level 1 needs 0). */
    fun threshold(level: Int): Int = if (level <= 1) 0 else (60.0 * (level - 1).toDouble().pow(1.55)).roundToInt()

    fun levelFor(totalXp: Int): Int {
        var level = 1
        while (totalXp >= threshold(level + 1)) level++
        return level
    }

    /** Progress 0..1 from the current level to the next. */
    fun levelProgress(totalXp: Int): Float {
        val level = levelFor(totalXp)
        val lo = threshold(level)
        val hi = threshold(level + 1)
        return ((totalXp - lo).toFloat() / (hi - lo)).coerceIn(0f, 1f)
    }

    fun title(level: Int): String = when {
        level < 3 -> "Novice"
        level < 6 -> "Apprentice"
        level < 10 -> "Thinker"
        level < 15 -> "Strategist"
        level < 21 -> "Mastermind"
        level < 30 -> "Grandmaster"
        else -> "Legend"
    }
}
