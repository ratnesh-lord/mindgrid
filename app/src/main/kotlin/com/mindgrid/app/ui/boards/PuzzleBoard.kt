package com.mindgrid.app.ui.boards

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.mindgrid.app.game.GameUi
import com.mindgrid.engine.colorsort.SortPuzzle
import com.mindgrid.engine.colorsort.SortState
import com.mindgrid.engine.dotconnect.DotPuzzle
import com.mindgrid.engine.dotconnect.DotState
import com.mindgrid.engine.game2048.Puzzle2048
import com.mindgrid.engine.game2048.State2048
import com.mindgrid.engine.lightup.LightUpPuzzle
import com.mindgrid.engine.lightup.LightUpState
import com.mindgrid.engine.maze.MazePuzzle
import com.mindgrid.engine.maze.MazeState
import com.mindgrid.engine.memory.MemoryPuzzle
import com.mindgrid.engine.memory.MemoryState
import com.mindgrid.engine.nonogram.NonogramPuzzle
import com.mindgrid.engine.nonogram.NonogramState
import com.mindgrid.engine.numberpath.SumPathPuzzle
import com.mindgrid.engine.numberpath.SumPathState
import com.mindgrid.engine.numbertrail.TrailPuzzle
import com.mindgrid.engine.numbertrail.TrailState
import com.mindgrid.engine.oneline.OneLinePuzzle
import com.mindgrid.engine.oneline.OneLineState
import com.mindgrid.engine.patches.PatchesPuzzle
import com.mindgrid.engine.patches.PatchesState
import com.mindgrid.engine.pattern.PatternPuzzle
import com.mindgrid.engine.pattern.PatternState
import com.mindgrid.engine.queens.QueensPuzzle
import com.mindgrid.engine.queens.QueensState
import com.mindgrid.engine.sudoku.SudokuPuzzle
import com.mindgrid.engine.sudoku.SudokuState
import com.mindgrid.engine.zip.ZipPuzzle
import com.mindgrid.engine.zip.ZipState

/** Picks the board for the puzzle type. */
@Composable
fun PuzzleBoard(ui: GameUi, ctx: BoardContext, modifier: Modifier) {
    val puzzle = ui.generated?.puzzle ?: return
    val state = ui.state ?: return
    when (puzzle) {
        is DotPuzzle -> DotConnectBoard(puzzle, state as DotState, ctx, modifier)
        is ZipPuzzle -> ZipBoard(puzzle, state as ZipState, ctx, modifier)
        is TrailPuzzle -> NumberTrailBoard(puzzle, state as TrailState, ctx, modifier)
        is OneLinePuzzle -> OneLineBoard(puzzle, state as OneLineState, ctx, modifier)
        is MazePuzzle -> MazeBoard(puzzle, state as MazeState, ctx, modifier)
        is SudokuPuzzle -> SudokuBoard(puzzle, state as SudokuState, ctx, modifier)
        is SumPathPuzzle -> NumberPathBoard(puzzle, state as SumPathState, ctx, modifier)
        is Puzzle2048 -> Game2048Board(puzzle, state as State2048, ctx, modifier)
        is PatchesPuzzle -> PatchesBoard(puzzle, state as PatchesState, ctx, modifier)
        is QueensPuzzle -> QueensBoard(puzzle, state as QueensState, ctx, modifier)
        is LightUpPuzzle -> LightUpBoard(puzzle, state as LightUpState, ctx, modifier)
        is NonogramPuzzle -> NonogramBoard(puzzle, state as NonogramState, ctx, modifier)
        is MemoryPuzzle -> MemoryBoard(puzzle, state as MemoryState, ctx, modifier)
        is PatternPuzzle -> PatternBoard(puzzle, state as PatternState, ctx, modifier)
        is SortPuzzle -> ColorSortBoard(puzzle, state as SortState, ctx, modifier)
    }
}
