package com.mindgrid.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** One finished (solved or failed) game. Statistics are computed from these rows. */
@Entity(tableName = "game_records", indices = [Index("modeId"), Index("dayEpoch"), Index("kind")])
data class GameRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val modeId: String,
    val variantId: String,
    /** Difficulty ordinal (0 = Beginner … 7 = Insane). */
    val difficulty: Int,
    val seed: Long,
    /** CAREER, FREE_PLAY, DAILY, WEEKLY or SHARED. */
    val kind: String,
    val challengeKey: String?,
    val levelNumber: Int?,
    val solved: Boolean,
    val durationMs: Long,
    val moves: Int,
    val mistakes: Int,
    val hintsUsed: Int,
    val perfect: Boolean,
    val rating: Int,
    val xp: Int,
    val finishedAt: Long,
    /** Local calendar day (days since 1970-01-01) the game finished on. */
    val dayEpoch: Long,
)

/** Career position per mode. */
@Entity(tableName = "mode_progress")
data class ModeProgressEntity(
    @PrimaryKey val modeId: String,
    /** The next career level to play (1-based). */
    val careerLevel: Int = 1,
    /** Highest difficulty ordinal solved in this mode. */
    val highestTier: Int = -1,
    val lastPlayedAt: Long = 0,
)

/** Auto-saved game in progress. One slot per mode and challenge. */
@Entity(tableName = "saved_games")
data class SavedGameEntity(
    @PrimaryKey val slot: String,
    val modeId: String,
    val variantId: String?,
    val difficulty: Int,
    val seed: Long,
    val progress: Double,
    val kind: String,
    val challengeKey: String?,
    val levelNumber: Int?,
    val state: String,
    val elapsedMs: Long,
    val hintsUsed: Int,
    val undosUsed: Int,
    val completion: Float,
    val updatedAt: Long,
    val generatorVersion: Int,
)

@Entity(tableName = "achievements")
data class AchievementEntity(@PrimaryKey val id: String, val unlockedAt: Long)

/** Fingerprints of puzzles the player has seen, used to skip duplicates and near-duplicates. */
@Entity(tableName = "seen_puzzles", primaryKeys = ["modeId", "fingerprint"])
data class SeenPuzzleEntity(val modeId: String, val fingerprint: String, val seenAt: Long)
