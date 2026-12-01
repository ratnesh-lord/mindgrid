package com.mindgrid.engine.game2048

import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.LevelSpec
import com.mindgrid.engine.core.Seeds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Game2048EngineTest {
    private val engine = Game2048Engine()

    @Test
    fun everyLevelIsCertifiedWinnable() {
        for (tier in Difficulty.entries) repeat(if (tier >= Difficulty.HARD) 2 else 5) { i ->
            val p = engine.generate(LevelSpec("game_2048", tier, Seeds.combine(121, tier.ordinal.toLong(), i.toLong()), progress = i / 5.0))
            assertTrue("$tier #$i certified", p.certifiedMoves > 0)
            assertTrue(engine.verify(p))
        }
    }

    @Test
    fun slidingAndMergingFollowTheRules() {
        val p = Puzzle2048(4, BooleanArray(16), 2048, 1, null, 1, Difficulty.EASY, 1)
        // Row: 2 2 2 2 -> left -> 4 4 0 0 (each tile merges once).
        val tiles = IntArray(16).also { it[0] = 2; it[1] = 2; it[2] = 2; it[3] = 2 }
        val (left, gained) = Board2048.slide(p, tiles, 3)!!
        assertEquals(listOf(4, 4, 0, 0), left.take(4))
        assertEquals(8, gained)
        // Row: 4 0 4 8 -> right -> 0 0 8 8.
        val t2 = IntArray(16).also { it[0] = 4; it[2] = 4; it[3] = 8 }
        assertEquals(listOf(0, 0, 8, 8), Board2048.slide(p, t2, 1)!!.first.take(4))
        // Nothing moves: no new tile.
        val full = IntArray(16) { if (it % 2 == 0) 2 else 4 }
        assertNull(Board2048.slide(p, full, 3))
    }

    @Test
    fun blockedCellsSplitLines() {
        val blocked = BooleanArray(16).also { it[1] = true }
        val p = Puzzle2048(4, blocked, 2048, 1, null, 1, Difficulty.EASY, 1)
        val tiles = IntArray(16).also { it[0] = 2; it[3] = 2 }
        // The right-hand 2 slides up to the blocked cell but cannot reach (or merge with) the left one.
        val (left, _) = Board2048.slide(p, tiles, 3)!!
        assertEquals(2, left[0])
        assertEquals(0, left[1])
        assertEquals(2, left[2])
        assertEquals(0, left[3])
    }

    @Test
    fun spawnsAreDeterministicPerMove() {
        val p = engine.generate(LevelSpec("game_2048", Difficulty.EASY, 5))
        val s = Rules2048.initialState(p)
        val a = Rules2048.swipe(p, s, 0)
        val b = Rules2048.swipe(p, s, 0)
        assertTrue(a.tiles.contentEquals(b.tiles))
        val hint = Rules2048.hint(p, s)
        assertNotNull(hint)
        val restored = Rules2048.decode(p, Rules2048.encode(a))!!
        assertTrue(restored.tiles.contentEquals(a.tiles))
    }
}
