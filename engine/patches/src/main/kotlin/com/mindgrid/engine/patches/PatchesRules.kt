package com.mindgrid.engine.patches

import com.mindgrid.engine.core.Budget
import com.mindgrid.engine.core.Codec
import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.Fingerprint
import com.mindgrid.engine.core.GameRules
import com.mindgrid.engine.core.Hint
import com.mindgrid.engine.core.LevelSpec
import com.mindgrid.engine.core.PuzzleEngine
import com.mindgrid.engine.core.PuzzleInfo
import com.mindgrid.engine.core.Rng
import com.mindgrid.engine.core.Variant

data class PatchesState(val patches: List<Rect>, val moves: Int = 0)

enum class PatchStatus { VALID, NO_CLUE, MANY_CLUES, WRONG_SIZE, WRONG_SHAPE, BLOCKED }

object PatchesRules : GameRules<PatchesPuzzle, PatchesState> {

    override fun initialState(puzzle: PatchesPuzzle) = PatchesState(emptyList())

    /** Draws the rectangle spanning cells [a] and [b], replacing any patches it overlaps. */
    fun draw(puzzle: PatchesPuzzle, state: PatchesState, a: Int, b: Int): PatchesState {
        val rect = Rect.spanning(a, b, puzzle.w)
        if (rect.cells(puzzle.w).any { puzzle.blocked[it] }) return state
        val kept = state.patches.filter { !it.overlaps(rect) }
        return state.copy(patches = kept + rect, moves = state.moves + 1)
    }

    /** Removes the patch covering [cell], if any. */
    fun removeAt(puzzle: PatchesPuzzle, state: PatchesState, cell: Int): PatchesState {
        val hit = state.patches.firstOrNull { it.containsCell(cell, puzzle.w) } ?: return state
        return state.copy(patches = state.patches - hit, moves = state.moves + 1)
    }

    fun patchAt(puzzle: PatchesPuzzle, state: PatchesState, cell: Int): Rect? =
        state.patches.firstOrNull { it.containsCell(cell, puzzle.w) }

    fun status(puzzle: PatchesPuzzle, rect: Rect): PatchStatus {
        val cells = rect.cells(puzzle.w)
        if (cells.any { puzzle.blocked[it] }) return PatchStatus.BLOCKED
        val inside = cells.filter { puzzle.clueAt[it] >= 0 }
        if (inside.isEmpty()) return PatchStatus.NO_CLUE
        if (inside.size > 1) return PatchStatus.MANY_CLUES
        val clue = puzzle.clues[puzzle.clueAt[inside[0]]]
        if (clue.area != null && clue.area != rect.area) return PatchStatus.WRONG_SIZE
        if (!clue.shape.accepts(rect.width, rect.height)) return PatchStatus.WRONG_SHAPE
        return PatchStatus.VALID
    }

    override fun isSolved(puzzle: PatchesPuzzle, state: PatchesState): Boolean {
        val covered = BooleanArray(puzzle.w * puzzle.h)
        for (rect in state.patches) {
            if (status(puzzle, rect) != PatchStatus.VALID) return false
            for (c in rect.cells(puzzle.w)) {
                if (covered[c]) return false
                covered[c] = true
            }
        }
        return (0 until puzzle.w * puzzle.h).all { covered[it] || puzzle.blocked[it] }
    }

    override fun progress(puzzle: PatchesPuzzle, state: PatchesState): Float {
        val good = state.patches.filter { status(puzzle, it) == PatchStatus.VALID }.sumOf { it.area }
        return (good.toFloat() / puzzle.openCells).coerceIn(0f, 1f)
    }

    override fun moves(state: PatchesState) = state.moves
    override fun mistakes(state: PatchesState) = 0

    /** Places the solution patch of the clue that is most constrained given the correct patches already on the board. */
    override fun hint(puzzle: PatchesPuzzle, state: PatchesState): Hint<PatchesState>? {
        if (isSolved(puzzle, state)) return null
        val wrong = state.patches.firstOrNull { it !in puzzle.solution }
        if (wrong != null) {
            return Hint(state.copy(patches = state.patches - wrong), "This patch isn't part of the solution, so it has been removed.", wrong.cells(puzzle.w).toList())
        }
        val placed = state.patches.toSet()
        val missing = puzzle.clues.indices.filter { puzzle.solution[it] !in placed }
        if (missing.isEmpty()) return null
        val blocked = puzzle.blocked.copyOf()
        for (r in placed) for (c in r.cells(puzzle.w)) blocked[c] = true
        val remaining = missing.map { puzzle.clues[it] }
        val cands = PatchesSolver.candidates(puzzle.w, puzzle.h, blocked.also { b -> remaining.forEach { b[it.cell] = false } }, remaining)
        val pick = missing.indices.minByOrNull { cands[it].size } ?: 0
        val k = missing[pick]
        val rect = puzzle.solution[k]
        val reason = if (cands[pick].size == 1) "This clue has only one patch that fits." else "Here is one of the patches."
        return Hint(state.copy(patches = state.patches.filter { !it.overlaps(rect) } + rect), reason, rect.cells(puzzle.w).toList())
    }

    override fun encode(state: PatchesState): String = Codec.encode(
        mapOf(
            "p" to Codec.intLists(state.patches.map { intArrayOf(it.top, it.left, it.bottom, it.right) }),
            "m" to state.moves.toString(),
        ),
    )

    override fun decode(puzzle: PatchesPuzzle, data: String): PatchesState? {
        val f = Codec.decode(data)
        val lists = Codec.intLists(f["p"]) ?: return null
        val rects = lists.map { if (it.size != 4) return null else Rect(it[0], it[1], it[2], it[3]) }
        if (rects.any { it.top < 0 || it.left < 0 || it.bottom >= puzzle.h || it.right >= puzzle.w }) return null
        return PatchesState(rects, f["m"]?.toIntOrNull() ?: 0)
    }
}

class PatchesEngine : PuzzleEngine<PatchesPuzzle, PatchesState> {
    override val modeId = "patches"
    override val rules = PatchesRules
    override val variants = listOf(Variant("classic", "Classic", "Divide the grid into rectangles, one clue each."))

    override fun generate(spec: LevelSpec): PatchesPuzzle = PatchesGenerator.generate(spec.difficulty, spec.progress, Rng(spec.seed))

    override fun info(puzzle: PatchesPuzzle): PuzzleInfo {
        val grid = IntArray(puzzle.w * puzzle.h) { if (puzzle.blocked[it]) -1 else 0 }
        for (c in puzzle.clues) grid[c.cell] = 1 + c.shape.ordinal * 100 + (c.area ?: 99)
        return PuzzleInfo(
            fingerprint = Fingerprint.grid(puzzle.w, puzzle.h, grid, extra = "patches"),
            rating = puzzle.rating,
            sizeLabel = "${puzzle.w}×${puzzle.h}",
            variantId = "classic",
            variantLabel = "Classic",
            mechanics = buildList {
                if (puzzle.clues.any { it.shape == PatchShape.ANY }) add("any-shape")
                if (puzzle.clues.any { it.area == null }) add("hidden-size")
                if (puzzle.blocked.any { it }) add("obstacles")
            },
        )
    }

    override fun verify(puzzle: PatchesPuzzle): Boolean {
        val state = PatchesState(puzzle.solution)
        if (!PatchesRules.isSolved(puzzle, state)) return false
        for ((k, rect) in puzzle.solution.withIndex()) if (!rect.containsCell(puzzle.clues[k].cell, puzzle.w)) return false
        return PatchesSolver.count(puzzle.w, puzzle.h, puzzle.blocked, puzzle.clues, budget = Budget(5_000_000)).solutions == 1
    }

    companion object {
        val TIERS = Difficulty.entries
    }
}
