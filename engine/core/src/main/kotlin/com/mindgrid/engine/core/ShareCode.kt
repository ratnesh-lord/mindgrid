package com.mindgrid.engine.core

/**
 * Human-shareable puzzle codes, e.g. `GG1-WAY-H-3F9A2C7Q1B`.
 * Format: GG1 - mode code - tier letter - [variant -] seed in base 36. Generation is deterministic, so a
 * code reproduces the exact puzzle on any device running the same generator version.
 * Codes from before the app was renamed (prefix `MG1`) are still accepted.
 */
object ShareCode {
    private const val PREFIX = "GG1"
    private val ACCEPTED_PREFIXES = setOf(PREFIX, "MG1")

    data class Decoded(val modeCode: String, val difficulty: Difficulty, val variant: String?, val seed: Long)

    fun encode(modeCode: String, difficulty: Difficulty, variant: String?, seed: Long): String {
        val parts = mutableListOf(PREFIX, modeCode.uppercase(), difficulty.code.toString())
        if (!variant.isNullOrBlank()) parts += variant.uppercase()
        parts += seed.toULong().toString(36).uppercase()
        return parts.joinToString("-")
    }

    fun decode(code: String): Decoded? {
        val parts = code.trim().uppercase().replace(" ", "").split("-").filter { it.isNotEmpty() }
        if (parts.size !in 4..5 || parts[0] !in ACCEPTED_PREFIXES) return null
        val difficulty = parts[2].singleOrNull()?.let { Difficulty.fromCode(it) } ?: return null
        val seed = parts.last().lowercase().toULongOrNull(36)?.toLong() ?: return null
        val variant = if (parts.size == 5) parts[3].lowercase() else null
        return Decoded(parts[1], difficulty, variant, seed)
    }
}
