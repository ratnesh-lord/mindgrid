package com.mindgrid.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface GameRecordDao {
    @Insert
    suspend fun insert(record: GameRecordEntity): Long

    @Query("SELECT * FROM game_records ORDER BY finishedAt ASC")
    fun observeAll(): Flow<List<GameRecordEntity>>

    @Query("SELECT * FROM game_records ORDER BY finishedAt ASC")
    suspend fun all(): List<GameRecordEntity>

    @Query("SELECT COUNT(*) FROM game_records WHERE solved = 1")
    suspend fun solvedCount(): Int

    @Query("SELECT MIN(durationMs) FROM game_records WHERE solved = 1 AND modeId = :modeId AND difficulty = :difficulty")
    suspend fun bestTime(modeId: String, difficulty: Int): Long?

    @Query("SELECT COUNT(*) FROM game_records WHERE solved = 1 AND challengeKey = :key")
    suspend fun solvedChallenge(key: String): Int

    @Query("SELECT challengeKey FROM game_records WHERE solved = 1 AND challengeKey IS NOT NULL")
    fun observeSolvedChallenges(): Flow<List<String>>

    @Query("DELETE FROM game_records")
    suspend fun clear()
}

@Dao
interface ModeProgressDao {
    @Query("SELECT * FROM mode_progress WHERE modeId = :modeId")
    suspend fun get(modeId: String): ModeProgressEntity?

    @Query("SELECT * FROM mode_progress")
    fun observeAll(): Flow<List<ModeProgressEntity>>

    @Upsert
    suspend fun upsert(progress: ModeProgressEntity)

    @Query("DELETE FROM mode_progress")
    suspend fun clear()
}

@Dao
interface SavedGameDao {
    @Query("SELECT * FROM saved_games WHERE slot = :slot")
    suspend fun get(slot: String): SavedGameEntity?

    @Query("SELECT * FROM saved_games ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<SavedGameEntity>>

    @Upsert
    suspend fun upsert(game: SavedGameEntity)

    @Query("DELETE FROM saved_games WHERE slot = :slot")
    suspend fun delete(slot: String)

    @Query("DELETE FROM saved_games")
    suspend fun clear()
}

@Dao
interface AchievementDao {
    @Query("SELECT * FROM achievements")
    fun observeAll(): Flow<List<AchievementEntity>>

    @Query("SELECT id FROM achievements")
    suspend fun unlockedIds(): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(achievement: AchievementEntity): Long

    @Query("DELETE FROM achievements")
    suspend fun clear()
}

@Dao
interface SeenPuzzleDao {
    @Query("SELECT fingerprint FROM seen_puzzles WHERE modeId = :modeId ORDER BY seenAt DESC LIMIT :limit")
    suspend fun recent(modeId: String, limit: Int = 5000): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(seen: SeenPuzzleEntity)

    @Query("DELETE FROM seen_puzzles")
    suspend fun clear()
}
