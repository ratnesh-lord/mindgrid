package com.mindgrid.engine.core

/** The eight difficulty tiers, easiest first. [code] is the single letter used in share codes. */
enum class Difficulty(val label: String, val code: Char) {
    BEGINNER("Beginner", 'B'),
    EASY("Easy", 'E'),
    NORMAL("Normal", 'N'),
    MEDIUM("Medium", 'M'),
    HARD("Hard", 'H'),
    EXPERT("Expert", 'X'),
    MASTER("Master", 'S'),
    INSANE("Insane", 'I');

    val next: Difficulty? get() = entries.getOrNull(ordinal + 1)

    /** Linear position of the tier in 0..1 (Beginner = 0, Insane = 1). */
    val fraction: Double get() = ordinal / (entries.size - 1).toDouble()

    companion object {
        fun fromCode(c: Char): Difficulty? = entries.firstOrNull { it.code == c.uppercaseChar() }
    }
}
