package com.mindgrid.engine.sudoku

import com.mindgrid.engine.core.Codec
import com.mindgrid.engine.core.GameRules
import com.mindgrid.engine.core.Hint

/** Player state: digits entered (0 = empty; givens are not stored here) and pencil-mark bitmasks. */
data class SudokuState(
    val entries: IntArray,
    val notes: IntArray,
    val mistakes: Int = 0,
    val moves: Int = 0,
)

object SudokuRules : GameRules<SudokuPuzzle, SudokuState> {

    override fun initialState(puzzle: SudokuPuzzle) =
        SudokuState(IntArray(puzzle.layout.cellCount), IntArray(puzzle.layout.cellCount))

    fun valueAt(puzzle: SudokuPuzzle, state: SudokuState, cell: Int): Int =
        if (puzzle.givens[cell] != 0) puzzle.givens[cell] else state.entries[cell]

    fun values(puzzle: SudokuPuzzle, state: SudokuState): IntArray =
        IntArray(puzzle.layout.cellCount) { valueAt(puzzle, state, it) }

    /** Places [digit] in [cell]. A digit that differs from the solution counts as a mistake. */
    fun place(puzzle: SudokuPuzzle, state: SudokuState, cell: Int, digit: Int): SudokuState {
        if (puzzle.givens[cell] != 0 || digit !in 1..puzzle.layout.size) return state
        if (state.entries[cell] == digit) return state
        val entries = state.entries.copyOf().also { it[cell] = digit }
        val notes = state.notes.copyOf()
        notes[cell] = 0
        val bit = (1 shl digit).inv()
        for (p in puzzle.layout.peers[cell]) notes[p] = notes[p] and bit
        val wrong = puzzle.solution[cell] != digit
        return state.copy(entries = entries, notes = notes, mistakes = state.mistakes + if (wrong) 1 else 0, moves = state.moves + 1)
    }

    fun toggleNote(puzzle: SudokuPuzzle, state: SudokuState, cell: Int, digit: Int): SudokuState {
        if (puzzle.givens[cell] != 0 || state.entries[cell] != 0 || digit !in 1..puzzle.layout.size) return state
        val notes = state.notes.copyOf()
        notes[cell] = notes[cell] xor (1 shl digit)
        return state.copy(notes = notes)
    }

    fun erase(puzzle: SudokuPuzzle, state: SudokuState, cell: Int): SudokuState {
        if (puzzle.givens[cell] != 0) return state
        if (state.entries[cell] == 0 && state.notes[cell] == 0) return state
        val entries = state.entries.copyOf().also { it[cell] = 0 }
        val notes = state.notes.copyOf().also { it[cell] = 0 }
        return state.copy(entries = entries, notes = notes, moves = state.moves + 1)
    }

    /** Fills every empty cell's notes with the digits not yet used by its peers. */
    fun autoNotes(puzzle: SudokuPuzzle, state: SudokuState): SudokuState {
        val values = values(puzzle, state)
        val cands = LogicSolver(puzzle.layout).candidates(values)
        val notes = IntArray(puzzle.layout.cellCount) { if (values[it] == 0) cands[it] else 0 }
        return state.copy(notes = notes)
    }

    /** Cells whose digit repeats inside one of their units. */
    fun conflicts(puzzle: SudokuPuzzle, state: SudokuState): BooleanArray {
        val layout = puzzle.layout
        val values = values(puzzle, state)
        val out = BooleanArray(layout.cellCount)
        for (u in layout.units) {
            for (i in u.indices) {
                val a = u[i]
                if (values[a] == 0) continue
                for (j in i + 1 until u.size) {
                    val b = u[j]
                    if (values[a] == values[b]) {
                        out[a] = true
                        out[b] = true
                    }
                }
            }
        }
        return out
    }

    override fun isSolved(puzzle: SudokuPuzzle, state: SudokuState): Boolean =
        puzzle.layout.isCompleteSolution(values(puzzle, state))

    override fun progress(puzzle: SudokuPuzzle, state: SudokuState): Float {
        val empty = puzzle.emptyCount
        if (empty == 0) return 1f
        val filled = (0 until puzzle.layout.cellCount).count { puzzle.givens[it] == 0 && state.entries[it] == puzzle.solution[it] }
        return filled.toFloat() / empty
    }

    override fun moves(state: SudokuState) = state.moves
    override fun mistakes(state: SudokuState) = state.mistakes

    /**
     * Explained hint. A wrong digit is pointed out and removed first; otherwise the logic solver finds the next
     * deduction and the first cell it determines is filled in, with the technique explained.
     */
    override fun hint(puzzle: SudokuPuzzle, state: SudokuState): Hint<SudokuState>? {
        val layout = puzzle.layout
        for (i in 0 until layout.cellCount) {
            if (state.entries[i] != 0 && state.entries[i] != puzzle.solution[i]) {
                return Hint(
                    erase(puzzle, state, i),
                    "${layout.cellName(i)} doesn't fit the solution, so it has been cleared.",
                    listOf(i),
                )
            }
        }
        if (isSolved(puzzle, state)) return null
        val values = values(puzzle, state)
        val logic = LogicSolver(layout)
        val cands = logic.candidates(values)
        var explanation: String? = null
        var guard = 0
        while (guard++ < 200) {
            val step = logic.nextStep(values, cands, Technique.XY_WING) ?: break
            if (step.placements.isNotEmpty()) {
                val (cell, digit) = step.placements.first()
                val text = if (explanation == null) "${step.technique.label}: ${step.description}"
                else "$explanation Then ${step.description.replaceFirstChar { it.lowercase() }}"
                val next = place(puzzle, state, cell, digit)
                return Hint(next, text, (step.focus + cell).distinct())
            }
            if (explanation == null) explanation = "${step.technique.label}: ${step.description}"
            logic.apply(step, values, cands)
        }
        // No technique applies: reveal the empty cell with the fewest candidates.
        val cell = (0 until layout.cellCount).filter { values[it] == 0 }.minByOrNull { cands[it].countOneBits() } ?: return null
        return Hint(
            place(puzzle, state, cell, puzzle.solution[cell]),
            "This position needs trial and error. ${layout.cellName(cell)} is ${puzzle.solution[cell]}.",
            listOf(cell),
        )
    }

    override fun encode(state: SudokuState): String = Codec.encode(
        mapOf(
            "e" to Codec.ints(state.entries),
            "n" to Codec.ints(state.notes),
            "x" to state.mistakes.toString(),
            "m" to state.moves.toString(),
        ),
    )

    override fun decode(puzzle: SudokuPuzzle, data: String): SudokuState? {
        val f = Codec.decode(data)
        val entries = Codec.ints(f["e"]) ?: return null
        val notes = Codec.ints(f["n"]) ?: return null
        if (entries.size != puzzle.layout.cellCount || notes.size != puzzle.layout.cellCount) return null
        return SudokuState(entries, notes, f["x"]?.toIntOrNull() ?: 0, f["m"]?.toIntOrNull() ?: 0)
    }
}
