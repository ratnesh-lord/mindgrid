package com.mindgrid.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mindgrid.app.data.StatsCalculator
import com.mindgrid.app.data.db.GameRecordEntity
import com.mindgrid.app.data.db.SavedGameEntity
import com.mindgrid.app.game.CareerPlay
import com.mindgrid.app.game.GameViewModel
import com.mindgrid.engine.catalog.GameCatalog
import com.mindgrid.engine.dotconnect.DotPuzzle
import com.mindgrid.engine.dotconnect.DotRules
import com.mindgrid.engine.dotconnect.DotState
import com.mindgrid.engine.zip.ZipPuzzle
import com.mindgrid.engine.zip.ZipRules
import com.mindgrid.engine.zip.ZipState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PersistenceTest {

    private fun record(modeId: String, day: Long, solved: Boolean = true, level: Int? = 1, ms: Long = 60_000) = GameRecordEntity(
        modeId = modeId, variantId = "classic", difficulty = 0, seed = 1, kind = "CAREER", challengeKey = null, levelNumber = level,
        solved = solved, durationMs = ms, moves = 10, mistakes = 1, hintsUsed = 0, perfect = false, rating = 10, xp = 12,
        finishedAt = day * 86_400_000L, dayEpoch = day,
    )

    @Test
    fun finishingAGameUpdatesCareerStatsAndAchievements() = runBlocking {
        val c = TestEnv.container()
        val result = c.progress.recordFinish(record("zip", 100), advanceCareer = true)
        assertEquals(2, c.progress.careerLevel("zip"))
        assertTrue(result.newAchievements.any { it.id == "first_win" })
        assertTrue(result.personalBest)
        val second = c.progress.recordFinish(record("zip", 101, level = 2, ms = 30_000), advanceCareer = true)
        assertEquals(3, c.progress.careerLevel("zip"))
        assertTrue(second.personalBest)
        assertEquals(60_000L, second.previousBestMs)
    }

    @Test
    fun savedGamesRoundTrip() = runBlocking {
        val c = TestEnv.container()
        val save = SavedGameEntity("career:zip", "zip", null, 2, 42, 0.5, "CAREER", null, 5, "p=1.2.3", 12_000, 1, 0, 0.3f, 1, 1)
        c.progress.save(save)
        assertEquals(save, c.progress.loadSave("career:zip"))
        c.progress.deleteSave("career:zip")
        assertNull(c.progress.loadSave("career:zip"))
    }

    @Test
    fun streaksAndStatistics() {
        val today = 1000L
        assertEquals(3 to 3, StatsCalculator.streaks(setOf(998, 999, 1000), today))
        assertEquals(2 to 3, StatsCalculator.streaks(setOf(990, 991, 992, 998, 999), today))
        assertEquals(0 to 1, StatsCalculator.streaks(setOf(990), today))
        val stats = StatsCalculator.summarize(
            listOf(record("zip", 999), record("zip", 1000, ms = 30_000), record("dot_connect", 1000, solved = false)),
            today,
        )
        assertEquals(3, stats.played)
        assertEquals(2, stats.solved)
        assertEquals(30_000L, stats.bestTimeMs)
        assertEquals(45_000L, stats.averageTimeMs)
        assertEquals(2, stats.currentStreak)
        assertEquals(90, stats.accuracy)
    }

    @Test
    fun gameSessionSavesAndResumes() {
        val c = TestEnv.container()
        val vm = GameViewModel(c, CareerPlay("zip", 3))
        TestEnv.idleUntil { !vm.ui.value.loading }
        val puzzle = vm.ui.value.generated!!.puzzle as ZipPuzzle
        vm.beginStroke()
        var s = vm.ui.value.state as ZipState
        for (cell in puzzle.solution.take(5)) {
            s = ZipRules.dragTo(puzzle, s, cell)
            vm.preview(s)
        }
        vm.endStroke()
        vm.saveNow()
        TestEnv.idleUntil { runBlocking { c.progress.loadSave("career:zip") } != null }
        val resumed = GameViewModel(c, CareerPlay("zip", 3))
        TestEnv.idleUntil { !resumed.ui.value.loading }
        val restored = resumed.ui.value.state as ZipState
        assertTrue(restored.path.contentEquals(puzzle.solution.copyOf(5)))
        assertTrue(resumed.ui.value.generated!!.info.fingerprint == vm.ui.value.generated!!.info.fingerprint)
    }

    @Test
    fun solvingACareerLevelRecordsItAndAdvances() {
        val c = TestEnv.container()
        val vm = GameViewModel(c, CareerPlay("dot_connect", 1))
        TestEnv.idleUntil { !vm.ui.value.loading }
        val p = vm.ui.value.generated!!.puzzle as DotPuzzle
        var s = vm.ui.value.state as DotState
        for (path in p.solution) {
            s = DotRules.begin(p, s, path[0])
            for (cell in path.drop(1)) s = DotRules.extend(p, s, cell)
            s = DotRules.end(s)
            vm.commit(s)
        }
        TestEnv.idleUntil { vm.ui.value.finish?.result != null }
        val finish = vm.ui.value.finish!!
        assertTrue(finish.solved)
        assertTrue(finish.perfect)
        assertEquals(3, finish.stars)
        assertEquals(2, runBlocking { c.progress.careerLevel("dot_connect") })
        assertNotNull(finish.result!!.newAchievements.firstOrNull { it.id == "first_win" })
        assertNull(runBlocking { c.progress.loadSave("career:dot_connect") })
    }

    @Test
    fun everyModeLoadsInTheGameScreenModel() {
        val c = TestEnv.container()
        for (mode in GameCatalog.modes) {
            val vm = GameViewModel(c, CareerPlay(mode.id, 12))
            TestEnv.idleUntil { !vm.ui.value.loading }
            assertNull("${mode.id}: ${vm.ui.value.error}", vm.ui.value.error)
            assertNotNull(vm.ui.value.state)
        }
    }
}
