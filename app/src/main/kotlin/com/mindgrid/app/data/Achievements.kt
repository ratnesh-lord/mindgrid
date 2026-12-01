package com.mindgrid.app.data

import com.mindgrid.app.data.db.GameRecordEntity
import com.mindgrid.engine.catalog.Category
import com.mindgrid.engine.catalog.GameCatalog
import com.mindgrid.engine.core.Difficulty

data class Achievement(
    val id: String,
    val title: String,
    val description: String,
    val icon: String,
    /** Progress toward the goal, 0..1, from the stats (for locked achievements). */
    val progress: (StatsSummary) -> Float,
    /** Unlock check after a game; [last] is the game just finished. */
    val unlocked: (StatsSummary, GameRecordEntity?) -> Boolean,
)

object Achievements {
    private fun count(id: String, title: String, description: String, icon: String, goal: Int, value: (StatsSummary) -> Int) =
        Achievement(id, title, description, icon, { s -> (value(s).toFloat() / goal).coerceIn(0f, 1f) }, { s, _ -> value(s) >= goal })

    private fun event(id: String, title: String, description: String, icon: String, check: (GameRecordEntity) -> Boolean) =
        Achievement(id, title, description, icon, { 0f }, { _, last -> last != null && last.solved && check(last) })

    val all: List<Achievement> = listOf(
        count("first_win", "First Steps", "Solve your first puzzle.", "star", 1) { it.solved },
        count("solved_10", "Warming Up", "Solve 10 puzzles.", "bolt", 10) { it.solved },
        count("solved_50", "Puzzle Habit", "Solve 50 puzzles.", "bolt", 50) { it.solved },
        count("solved_100", "Century", "Solve 100 puzzles.", "trophy", 100) { it.solved },
        count("solved_500", "Puzzle Machine", "Solve 500 puzzles.", "trophy", 500) { it.solved },
        count("solved_1000", "Endless Mind", "Solve 1,000 puzzles.", "crown", 1000) { it.solved },
        count("streak_3", "On a Roll", "Solve puzzles 3 days in a row.", "fire", 3) { it.bestStreak },
        count("streak_7", "Week Warrior", "Solve puzzles 7 days in a row.", "fire", 7) { it.bestStreak },
        count("streak_30", "Unstoppable", "Solve puzzles 30 days in a row.", "fire", 30) { it.bestStreak },
        count("no_hints_25", "Self-Reliant", "Solve 25 puzzles without a hint.", "brain", 25) { it.noHintSolves },
        count("perfect_10", "Flawless", "Earn 10 Perfect solves (no hints, no mistakes).", "sparkle", 10) { it.perfect },
        count("perfect_50", "Precision", "Earn 50 Perfect solves.", "sparkle", 50) { it.perfect },
        count("explorer", "Explorer", "Solve a puzzle in every game mode.", "compass", GameCatalog.modes.size) { s -> s.perMode.values.count { it.solved > 0 } },
        count("path_25", "Pathfinder", "Solve 25 path puzzles.", "route", 25) { it.perCategory[Category.PATH] ?: 0 },
        count("number_25", "Number Cruncher", "Solve 25 number puzzles.", "calc", 25) { it.perCategory[Category.NUMBER] ?: 0 },
        count("logic_25", "Logician", "Solve 25 logic puzzles.", "brain", 25) { it.perCategory[Category.LOGIC] ?: 0 },
        count("daily_1", "Daily Ritual", "Complete a daily challenge.", "calendar", 1) { it.dailiesSolved },
        count("daily_30", "Devoted", "Complete 30 daily challenges.", "calendar", 30) { it.dailiesSolved },
        count("weekly_3", "Weekend Hero", "Complete 3 weekly challenge puzzles.", "medal", 3) { it.weekliesSolved },
        count("tier_hard", "Getting Serious", "Solve a Hard puzzle.", "up", 1) { s -> if ((s.highestTier?.ordinal ?: -1) >= Difficulty.HARD.ordinal) 1 else 0 },
        count("tier_expert", "Expert Mind", "Solve an Expert puzzle.", "up", 1) { s -> if ((s.highestTier?.ordinal ?: -1) >= Difficulty.EXPERT.ordinal) 1 else 0 },
        count("tier_master", "Mastery", "Solve a Master puzzle.", "crown", 1) { s -> if ((s.highestTier?.ordinal ?: -1) >= Difficulty.MASTER.ordinal) 1 else 0 },
        count("tier_insane", "Beyond Insane", "Solve an Insane puzzle.", "crown", 1) { s -> if (s.highestTier == Difficulty.INSANE) 1 else 0 },
        event("quick_30", "Quick Thinker", "Solve a Normal or harder puzzle in under 30 seconds.", "timer") { it.difficulty >= Difficulty.NORMAL.ordinal && it.durationMs < 30_000 },
        event("night_owl", "Night Owl", "Solve a puzzle between midnight and 5 am.", "moon") { r ->
            val hour = java.util.Calendar.getInstance().apply { timeInMillis = r.finishedAt }.get(java.util.Calendar.HOUR_OF_DAY)
            hour < 5
        },
        event("tile_2048", "2048!", "Clear a 2048 level with a goal of 2048 or more.", "grid") { it.modeId == "game_2048" && it.variantId == "goal" && it.difficulty >= Difficulty.HARD.ordinal },
        event("regions_queen", "Royal Regions", "Solve a coloured-regions Queens board.", "crown") { it.modeId == "n_queens" && it.variantId == "regions" },
        event("hidato", "Number Detective", "Solve a hidden-numbers Number Trail.", "search") { it.modeId == "number_trail" && it.variantId == "hidden" },
        event("x_sudoku", "Diagonal Thinker", "Solve a diagonal Sudoku.", "grid") { (it.modeId == "classic_sudoku" || it.modeId == "mini_sudoku") && (it.variantId == "diagonal" || it.variantId == "9x9x" || (it.variantId == "auto" && it.difficulty >= Difficulty.MASTER.ordinal)) },
        event("insane_memory", "Photographic", "Clear an Insane Memory Grid.", "eye") { it.modeId == "memory_grid" && it.difficulty == Difficulty.INSANE.ordinal },
        event("flow_perfect", "Pipe Dream", "Solve an Expert Dot Connect board perfectly.", "sparkle") { it.modeId == "dot_connect" && it.perfect && it.difficulty >= Difficulty.EXPERT.ordinal },
    )

    fun byId(id: String) = all.firstOrNull { it.id == id }
}
