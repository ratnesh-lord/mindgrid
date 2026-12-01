package com.mindgrid.app.data

import com.mindgrid.app.data.db.AchievementEntity
import com.mindgrid.app.data.db.GameRecordEntity
import com.mindgrid.app.data.db.MindGridDatabase
import com.mindgrid.app.data.db.ModeProgressEntity
import com.mindgrid.app.data.db.SavedGameEntity
import com.mindgrid.app.data.db.SeenPuzzleEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

data class FinishResult(
    val xpGained: Int,
    val totalXp: Int,
    val levelBefore: Int,
    val levelAfter: Int,
    val newAchievements: List<Achievement>,
    val personalBest: Boolean,
    val previousBestMs: Long?,
    val streak: Int,
)

/** Records, career progress, autosaves, seen-puzzle fingerprints and achievements, all in Room. */
class ProgressRepository(private val db: MindGridDatabase, private val today: () -> Long = { LocalDate.now().toEpochDay() }) {

    val records: Flow<List<GameRecordEntity>> = db.records().observeAll()
    val stats: Flow<StatsSummary> = records.map { StatsCalculator.summarize(it, today()) }
    val progress: Flow<Map<String, ModeProgressEntity>> = db.progress().observeAll().map { list -> list.associateBy { it.modeId } }
    val saves: Flow<List<SavedGameEntity>> = db.saves().observeAll()
    val achievements: Flow<Map<String, Long>> = db.achievements().observeAll().map { list -> list.associate { it.id to it.unlockedAt } }
    val solvedChallenges: Flow<Set<String>> = db.records().observeSolvedChallenges().map { it.toSet() }

    fun todayEpoch(): Long = today()

    suspend fun careerLevel(modeId: String): Int = db.progress().get(modeId)?.careerLevel ?: 1

    suspend fun setCareerLevel(modeId: String, level: Int) {
        val current = db.progress().get(modeId) ?: ModeProgressEntity(modeId)
        db.progress().upsert(current.copy(careerLevel = level.coerceAtLeast(1)))
    }

    suspend fun seenFingerprints(modeId: String): Set<String> = db.seen().recent(modeId).toSet()

    suspend fun markSeen(modeId: String, fingerprint: String) =
        db.seen().insert(SeenPuzzleEntity(modeId, fingerprint, System.currentTimeMillis()))

    suspend fun loadSave(slot: String): SavedGameEntity? = db.saves().get(slot)
    suspend fun save(game: SavedGameEntity) = db.saves().upsert(game)
    suspend fun deleteSave(slot: String) = db.saves().delete(slot)

    suspend fun isChallengeSolved(key: String): Boolean = db.records().solvedChallenge(key) > 0

    /**
     * Stores a finished game, advances the career when a career level was solved, and returns XP, level-ups,
     * personal bests and newly unlocked achievements for the completion screen.
     */
    suspend fun recordFinish(record: GameRecordEntity, advanceCareer: Boolean): FinishResult {
        val before = StatsCalculator.summarize(db.records().all(), today())
        val previousBest = if (record.solved) db.records().bestTime(record.modeId, record.difficulty) else null
        db.records().insert(record)
        val existing = db.progress().get(record.modeId) ?: ModeProgressEntity(record.modeId)
        db.progress().upsert(
            existing.copy(
                careerLevel = if (advanceCareer && record.solved && record.levelNumber != null) maxOf(existing.careerLevel, record.levelNumber + 1) else existing.careerLevel,
                highestTier = if (record.solved) maxOf(existing.highestTier, record.difficulty) else existing.highestTier,
                lastPlayedAt = record.finishedAt,
            ),
        )
        val after = StatsCalculator.summarize(db.records().all(), today())
        val unlocked = db.achievements().unlockedIds().toSet()
        val fresh = Achievements.all.filter { it.id !in unlocked && it.unlocked(after, record) }
        for (a in fresh) db.achievements().insert(AchievementEntity(a.id, record.finishedAt))
        return FinishResult(
            xpGained = record.xp,
            totalXp = after.totalXp,
            levelBefore = Xp.levelFor(before.totalXp),
            levelAfter = Xp.levelFor(after.totalXp),
            newAchievements = fresh,
            personalBest = record.solved && (previousBest == null || record.durationMs < previousBest),
            previousBestMs = previousBest,
            streak = after.currentStreak,
        )
    }

    suspend fun resetAll() {
        db.records().clear()
        db.progress().clear()
        db.saves().clear()
        db.achievements().clear()
        db.seen().clear()
    }
}
