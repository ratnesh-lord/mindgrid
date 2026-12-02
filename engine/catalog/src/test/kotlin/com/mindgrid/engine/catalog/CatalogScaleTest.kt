package com.mindgrid.engine.catalog

import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.LevelSpec
import com.mindgrid.engine.core.Progression
import com.mindgrid.engine.core.Seeds
import com.mindgrid.engine.core.ShareCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Cross-mode checks. The number of puzzles per mode and tier can be raised for a soak run:
 * ./gradlew :engine:catalog:test -Dmindgrid.scale=50
 */
class CatalogScaleTest {
    private val perTier = (System.getProperty("mindgrid.scale") ?: "6").toInt()

    @Test
    fun libraryHasSixteenModesInThreeCategories() {
        assertEquals(16, GameCatalog.modes.size)
        assertEquals(GameCatalog.modes.size, GameCatalog.modes.map { it.id }.toSet().size)
        assertEquals(GameCatalog.modes.size, GameCatalog.modes.map { it.code }.toSet().size)
        val byCat = GameCatalog.byCategory()
        assertEquals(listOf("dot_connect", "zip", "number_trail", "one_line", "maze"), byCat.getValue(Category.PATH).map { it.id })
        assertEquals(listOf("mini_sudoku", "classic_sudoku", "number_path", "game_2048", "patches"), byCat.getValue(Category.NUMBER).map { it.id })
        assertTrue(byCat.getValue(Category.LOGIC).map { it.id }.containsAll(listOf("n_queens", "light_up", "nonogram", "memory_grid", "pattern_logic")))
        GameCatalog.modes.forEach { m ->
            assertTrue("${m.id} has rules", m.tutorial.rules.isNotEmpty())
            assertTrue("${m.id} has controls", m.tutorial.controls.isNotEmpty())
        }
    }

    @Test
    fun everyModeAndTierGeneratesVerifiedPuzzlesAtScale() {
        var total = 0
        for (mode in GameCatalog.modes) for (tier in Difficulty.entries) repeat(perTier) { i ->
            val spec = LevelSpec(mode.id, tier, Seeds.combine(Seeds.hash(mode.id), tier.ordinal.toLong(), i.toLong()), progress = i / perTier.toDouble())
            val g = GameCatalog.generate(spec)
            assertTrue("${mode.id} $tier #$i verifies", mode.anyEngine.verify(g.puzzle))
            assertTrue(g.info.rating in 1..100)
            assertFalse(mode.rules.isSolved(g.puzzle, mode.rules.initialState(g.puzzle)))
            total++
        }
        assertTrue(total >= 16 * 8 * perTier)
    }

    @Test
    fun generationIsDeterministicAndShareCodesReproducePuzzles() {
        for (mode in GameCatalog.modes) {
            val spec = GameCatalog.careerSpec(mode.id, 57)
            val a = GameCatalog.generate(spec)
            val b = GameCatalog.generate(spec)
            assertEquals("${mode.id} deterministic", a.info.fingerprint, b.info.fingerprint)
            val decoded = GameCatalog.specFromShareCode(a.shareCode)
            assertNotNull(decoded)
            assertEquals(a.info.fingerprint, GameCatalog.generate(decoded!!).info.fingerprint)
        }
    }

    @Test
    fun duplicatesAreSkipped() {
        for (mode in GameCatalog.modes) {
            val spec = GameCatalog.careerSpec(mode.id, 30)
            val first = GameCatalog.generate(spec)
            val next = GameCatalog.generate(spec, avoid = setOf(first.info.fingerprint))
            assertNotEquals("${mode.id} avoids a seen puzzle", first.info.fingerprint, next.info.fingerprint)
        }
    }

    @Test
    fun difficultyRisesWithTheTiers() {
        for (mode in GameCatalog.modes) {
            val means = Difficulty.entries.map { tier ->
                (0 until 10).map { i ->
                    GameCatalog.generate(LevelSpec(mode.id, tier, Seeds.combine(7, tier.ordinal.toLong(), i.toLong(), Seeds.hash(mode.id)), progress = i / 10.0)).info.rating
                }.average()
            }
            for (k in 1 until means.size) {
                assertTrue("${mode.id}: ${Difficulty.entries[k]} (${means[k]}) should not be much easier than ${Difficulty.entries[k - 1]} (${means[k - 1]})", means[k] >= means[k - 1] - 8)
            }
            assertTrue("${mode.id}: Insane is clearly harder than Beginner ($means)", means.last() >= means.first() + 15)
        }
    }

    @Test
    fun careerProgressionIsEndless() {
        assertEquals(Difficulty.BEGINNER, Progression.tierFor(1))
        assertEquals(Difficulty.EASY, Progression.tierFor(9))
        assertEquals(Difficulty.INSANE, Progression.tierFor(231))
        assertEquals(Difficulty.INSANE, Progression.tierFor(1_000_000))
        var previous = Difficulty.BEGINNER
        for (level in 1..2000) {
            val tier = Progression.tierFor(level)
            assertTrue(tier >= previous)
            previous = tier
            val p = Progression.progressInTier(level)
            assertTrue(p in 0.0..1.0)
        }
        // Career seeds never collide for the first ten thousand levels.
        val seeds = (1..10_000).map { Seeds.career("zip", it) }.toSet()
        assertEquals(10_000, seeds.size)
    }

    @Test
    fun seedFunctionsAreStable() {
        // Golden values: changing these would silently change every level, daily and share code.
        assertEquals(Seeds.career("zip", 1), Seeds.career("zip", 1))
        val code = ShareCode.encode("WAY", Difficulty.HARD, null, Seeds.career("zip", 1))
        assertEquals(code, GameCatalog.shareCode(GameCatalog.careerSpec("zip", 1).copy(difficulty = Difficulty.HARD)))
        assertEquals(GOLDEN_CAREER_ZIP_1, Seeds.career("zip", 1))
        assertEquals(GOLDEN_DAILY_DOT_20000, Seeds.daily("dot_connect", 20_000))
    }

    @Test
    fun shareCodesFromBeforeTheRenameStillWork() {
        val current = GameCatalog.specFromShareCode("GG1-WAY-H-3F9A2C")
        assertNotNull(current)
        assertEquals("zip", current!!.modeId)
        // Old prefix and old mode codes (Zip -> Waypoints, Patches -> Quilt) give the same puzzles.
        assertEquals(current, GameCatalog.specFromShareCode("MG1-ZIP-H-3F9A2C"))
        assertEquals(GameCatalog.specFromShareCode("GG1-QLT-E-1ABC"), GameCatalog.specFromShareCode("MG1-PAT-E-1ABC"))
        assertEquals("patches", GameCatalog.specFromShareCode("MG1-PAT-E-1ABC")!!.modeId)
        assertTrue(GameCatalog.shareCode(GameCatalog.careerSpec("patches", 3)).startsWith("GG1-QLT-"))
        assertNull(GameCatalog.specFromShareCode("XX1-WAY-H-3F9A2C"))
    }

    @Test
    fun dailyAndWeeklyChallenges() {
        val day = 20_423L // 2025-12-01, a Monday
        assertEquals(Difficulty.EASY, GameCatalog.dailyTier(day))
        assertEquals(Difficulty.EXPERT, GameCatalog.dailyTier(day + 6))
        assertEquals(3, GameCatalog.featuredDaily(day).size)
        assertEquals(GameCatalog.featuredDaily(day).map { it.id }, GameCatalog.featuredDaily(day).map { it.id })
        val weekly = GameCatalog.weeklySpecs(GameCatalog.weekIndex(day))
        assertEquals(3, weekly.size)
        assertEquals(3, weekly.map { GameCatalog.mode(it.modeId).category }.toSet().size)
        assertEquals(GameCatalog.weekIndex(day), GameCatalog.weekIndex(day + 6))
        assertNotEquals(GameCatalog.weekIndex(day), GameCatalog.weekIndex(day + 7))
    }

    companion object {
        const val GOLDEN_CAREER_ZIP_1 = 2103503215082117204L
        const val GOLDEN_DAILY_DOT_20000 = -3980374719520445419L
    }
}
