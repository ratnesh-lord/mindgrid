package com.mindgrid.app.data

import com.mindgrid.app.data.db.GameRecordEntity
import com.mindgrid.engine.catalog.Category
import com.mindgrid.engine.catalog.GameCatalog
import com.mindgrid.engine.core.Difficulty

data class ModeStats(
    val modeId: String,
    val played: Int,
    val solved: Int,
    val bestTimeMs: Long?,
    val averageTimeMs: Long?,
    val highestTier: Difficulty?,
    val perfect: Int,
    val hints: Int,
    val bestTimes: Map<Difficulty, Long>,
)

data class StatsSummary(
    val played: Int = 0,
    val solved: Int = 0,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val bestTimeMs: Long? = null,
    val averageTimeMs: Long? = null,
    val hintsUsed: Int = 0,
    /** 0..100: share of moves that were not mistakes. */
    val accuracy: Int = 100,
    val highestTier: Difficulty? = null,
    val totalXp: Int = 0,
    val perfect: Int = 0,
    val dailiesSolved: Int = 0,
    val weekliesSolved: Int = 0,
    val perMode: Map<String, ModeStats> = emptyMap(),
    val perCategory: Map<Category, Int> = emptyMap(),
    /** Solved puzzles per day for the last 14 days, oldest first. */
    val lastDays: List<Int> = List(14) { 0 },
    val noHintSolves: Int = 0,
)

object StatsCalculator {
    fun summarize(records: List<GameRecordEntity>, today: Long): StatsSummary {
        if (records.isEmpty()) return StatsSummary()
        val solved = records.filter { it.solved }
        val days = solved.map { it.dayEpoch }.toSortedSet()
        val (current, best) = streaks(days, today)
        val moves = records.sumOf { it.moves }
        val mistakes = records.sumOf { it.mistakes }
        val accuracy = if (moves == 0) 100 else (100.0 * (1.0 - mistakes.toDouble() / moves)).toInt().coerceIn(0, 100)
        val perMode = records.groupBy { it.modeId }.mapValues { (modeId, list) ->
            val s = list.filter { it.solved }
            ModeStats(
                modeId = modeId,
                played = list.size,
                solved = s.size,
                bestTimeMs = s.minOfOrNull { it.durationMs },
                averageTimeMs = if (s.isEmpty()) null else s.sumOf { it.durationMs } / s.size,
                highestTier = s.maxOfOrNull { it.difficulty }?.let { Difficulty.entries[it] },
                perfect = s.count { it.perfect },
                hints = list.sumOf { it.hintsUsed },
                bestTimes = s.groupBy { Difficulty.entries[it.difficulty] }.mapValues { (_, l) -> l.minOf { it.durationMs } },
            )
        }
        val perCategory = solved.groupingBy { GameCatalog.modeOrNull(it.modeId)?.category ?: Category.LOGIC }.eachCount()
        val lastDays = (13 downTo 0).map { back -> solved.count { it.dayEpoch == today - back } }
        return StatsSummary(
            played = records.size,
            solved = solved.size,
            currentStreak = current,
            bestStreak = best,
            bestTimeMs = solved.minOfOrNull { it.durationMs },
            averageTimeMs = if (solved.isEmpty()) null else solved.sumOf { it.durationMs } / solved.size,
            hintsUsed = records.sumOf { it.hintsUsed },
            accuracy = accuracy,
            highestTier = solved.maxOfOrNull { it.difficulty }?.let { Difficulty.entries[it] },
            totalXp = records.sumOf { it.xp },
            perfect = solved.count { it.perfect },
            dailiesSolved = solved.count { it.kind == "DAILY" },
            weekliesSolved = solved.count { it.kind == "WEEKLY" },
            perMode = perMode,
            perCategory = perCategory,
            lastDays = lastDays,
            noHintSolves = solved.count { it.hintsUsed == 0 },
        )
    }

    /** Current streak counts consecutive days with a solve ending today or yesterday. */
    fun streaks(days: Set<Long>, today: Long): Pair<Int, Int> {
        if (days.isEmpty()) return 0 to 0
        val sorted = days.sorted()
        var best = 1
        var run = 1
        for (i in 1 until sorted.size) {
            run = if (sorted[i] == sorted[i - 1] + 1) run + 1 else 1
            best = maxOf(best, run)
        }
        var current = 0
        var day = if (today in days) today else today - 1
        while (day in days) {
            current++
            day--
        }
        return current to best
    }
}
