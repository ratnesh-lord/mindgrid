package com.mindgrid.engine.catalog

import com.mindgrid.engine.colorsort.ColorSortEngine
import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.GameRules
import com.mindgrid.engine.core.LevelSpec
import com.mindgrid.engine.core.Progression
import com.mindgrid.engine.core.PuzzleEngine
import com.mindgrid.engine.core.PuzzleInfo
import com.mindgrid.engine.core.Rng
import com.mindgrid.engine.core.Seeds
import com.mindgrid.engine.core.ShareCode
import com.mindgrid.engine.dotconnect.DotConnectEngine
import com.mindgrid.engine.game2048.Game2048Engine
import com.mindgrid.engine.lightup.LightUpEngine
import com.mindgrid.engine.maze.MazeEngine
import com.mindgrid.engine.memory.MemoryGridEngine
import com.mindgrid.engine.nonogram.NonogramEngine
import com.mindgrid.engine.numberpath.NumberPathEngine
import com.mindgrid.engine.numbertrail.NumberTrailEngine
import com.mindgrid.engine.oneline.OneLineEngine
import com.mindgrid.engine.patches.PatchesEngine
import com.mindgrid.engine.pattern.PatternLogicEngine
import com.mindgrid.engine.queens.QueensEngine
import com.mindgrid.engine.sudoku.SudokuEngine
import com.mindgrid.engine.zip.ZipEngine

enum class Category(val title: String, val blurb: String) {
    PATH("Path Puzzles", "Trace, connect and navigate."),
    NUMBER("Number Puzzles", "Sums, sequences and grids of digits."),
    LOGIC("Logic & Strategy", "Deduction, memory and planning."),
}

class Tutorial(
    val goal: String,
    val rules: List<String>,
    val controls: List<String>,
    val tips: List<String>,
)

class GameMode(
    val id: String,
    /** Short code used in share codes. */
    val code: String,
    val title: String,
    val tagline: String,
    val category: Category,
    val engine: PuzzleEngine<*, *>,
    val tutorial: Tutorial,
) {
    @Suppress("UNCHECKED_CAST")
    val anyEngine: PuzzleEngine<Any, Any> get() = engine as PuzzleEngine<Any, Any>

    @Suppress("UNCHECKED_CAST")
    val rules: GameRules<Any, Any> get() = engine.rules as GameRules<Any, Any>
}

/** A puzzle ready to play: the spec that reproduces it (seed included), the puzzle object and its metadata. */
class GeneratedPuzzle(val mode: GameMode, val spec: LevelSpec, val puzzle: Any, val info: PuzzleInfo) {
    val shareCode: String get() = ShareCode.encode(mode.code, spec.difficulty, spec.variant, spec.seed)
}

enum class ChallengeKind { CAREER, FREE_PLAY, DAILY, WEEKLY, SHARED }

object GameCatalog {

    val modes: List<GameMode> = listOf(
        // ---------- Path puzzles ----------
        GameMode(
            "dot_connect", "DOT", "Dot Connect", "Join every pair of colours.", Category.PATH, DotConnectEngine(),
            Tutorial(
                goal = "Connect each pair of same-coloured dots with a pipe.",
                rules = listOf(
                    "Pipes move between side-by-side cells, never diagonally.",
                    "Pipes can't cross, overlap, or run through another dot or a blocked cell.",
                    "From Normal on, the pipes must also fill every open cell on the board.",
                ),
                controls = listOf(
                    "Drag from a dot to draw its pipe. Drag back over a pipe to shorten it.",
                    "Drawing across another colour cuts that pipe.",
                    "Touch a pipe's middle to continue drawing from that point.",
                ),
                tips = listOf("Start with dots on the edges and corners: they have the fewest routes.", "Drawing each colour in one stroke earns a Perfect."),
            ),
        ),
        GameMode(
            "zip", "WAY", "Waypoints", "One path through every waypoint, in order.", Category.PATH, ZipEngine(),
            Tutorial(
                goal = "Draw one path that starts at 1 and visits the numbers in order, ending on the last number.",
                rules = listOf(
                    "Move between side-by-side cells; never visit a cell twice.",
                    "Thick lines are walls: the path can't cross them.",
                    "On fill boards the path must pass through every cell.",
                    "Must-visit boards mark cells with a dot that the path has to cover.",
                    "Time-attack boards add a countdown.",
                ),
                controls = listOf("Drag from 1. Drag back along your path to undo it.", "Touch any part of your path to cut it there."),
                tips = listOf("Corners and dead ends must be entered and left the only way they can.", "Think about which cell the path has to end on."),
            ),
        ),
        GameMode(
            "number_trail", "TRL", "Number Trail", "Follow the numbers through the grid.", Category.PATH, NumberTrailEngine(),
            Tutorial(
                goal = "Trace the sequence through the grid without lifting your finger.",
                rules = listOf(
                    "Start on the first number of the sequence (shown at the top).",
                    "Each step goes to a touching cell, diagonals included, holding the next number.",
                    "The trail can't use a cell twice.",
                    "Variations: odd only, even only, counting down, rocks, a move limit, a countdown, memory (numbers vanish) and hidden numbers (deduce the only trail that fits).",
                ),
                controls = listOf("Drag from the first number. Slide back one cell to step back."),
                tips = listOf("Look one step ahead: the next number is always right next to you.", "In hidden mode, find where a long gap between visible numbers has only one route."),
            ),
        ),
        GameMode(
            "one_line", "ONE", "One Line", "Trace the figure in a single stroke.", Category.PATH, OneLineEngine(),
            Tutorial(
                goal = "Trace every line of the figure in one continuous stroke.",
                rules = listOf(
                    "You may pass through a dot as often as you like, but each line only once.",
                    "Double lines must be traced twice.",
                    "Arrowed lines can only be traced in the arrow's direction.",
                ),
                controls = listOf("Touch a dot and drag along the lines. Drag back over the last line to undo it."),
                tips = listOf("If two dots have an odd number of lines, the stroke must start on one and end on the other.", "Save bridges (lines that would cut the figure in two) for last."),
            ),
        ),
        GameMode(
            "maze", "MAZ", "Maze Logic", "Find the way out.", Category.PATH, MazeEngine(),
            Tutorial(
                goal = "Get from the start to the exit.",
                rules = listOf(
                    "Walk through open passages; walls block you.",
                    "Coloured doors open only after you've walked over the key of the same colour.",
                    "In fog, you only see the cells near you and the ones you've already walked.",
                ),
                controls = listOf("Drag to walk. Walk back along your trail to retrace your steps (keys stay collected)."),
                tips = listOf("Keys sit in side passages that lead nowhere else.", "Following one wall can help, but loops in harder mazes can trap that strategy."),
            ),
        ),
        // ---------- Number puzzles ----------
        GameMode(
            "mini_sudoku", "SDM", "Mini Sudoku", "Quick Sudoku from 4×4 up.", Category.NUMBER, SudokuEngine("mini_sudoku", mini = true),
            Tutorial(
                goal = "Fill the grid so every row, column and box contains each digit exactly once.",
                rules = listOf(
                    "4×4 uses digits 1–4 in 2×2 boxes, 6×6 uses 1–6 in 2×3 boxes, and 9×9 uses 1–9 in 3×3 boxes.",
                    "On X boards, both long diagonals must contain each digit once as well.",
                    "Every puzzle has exactly one solution.",
                ),
                controls = listOf("Tap a cell, then a digit. Turn on Notes to pencil in candidates.", "Wrong digits count as mistakes; conflicts are highlighted."),
                tips = listOf("Scan each box for a digit that has only one possible place."),
            ),
        ),
        GameMode(
            "classic_sudoku", "SDK", "Classic Sudoku", "The 9×9 original, rated by technique.", Category.NUMBER, SudokuEngine("classic_sudoku", mini = false),
            Tutorial(
                goal = "Fill the 9×9 grid so every row, column and 3×3 box contains 1–9 exactly once.",
                rules = listOf(
                    "Every puzzle has exactly one solution.",
                    "Difficulty comes from the hardest technique needed: singles at first, then pairs, X-Wings and XY-Wings, then puzzles that need trial and error.",
                    "Diagonal puzzles also require 1–9 on both long diagonals.",
                ),
                controls = listOf("Tap a cell, then a digit. Notes, auto-notes, erase, undo and redo are on the toolbar."),
                tips = listOf("Hints explain the technique they use: read them to level up."),
            ),
        ),
        GameMode(
            "number_path", "SUM", "Number Path", "Find the route that adds up.", Category.NUMBER, NumberPathEngine(),
            Tutorial(
                goal = "Draw a path from the start cell to the goal whose numbers add up exactly to the target.",
                rules = listOf(
                    "Move between side-by-side cells and never revisit a cell.",
                    "Both the start and the goal count towards the sum.",
                    "Dark cells are blocked; star cells must be on your path.",
                ),
                controls = listOf("Drag from the start. The running total is shown above the board."),
                tips = listOf("Compare the target with the shortest route's sum to see how long the path must be."),
            ),
        ),
        GameMode(
            "game_2048", "TFE", "2048", "Merge tiles to reach the goal.", Category.NUMBER, Game2048Engine(),
            Tutorial(
                goal = "Combine tiles until one reaches the target value.",
                rules = listOf(
                    "Swipe to slide every tile. Two equal tiles that collide merge into their sum (once per move).",
                    "After each move a new 2 or 4 appears.",
                    "Dark cells are blocked: tiles stop against them.",
                    "Every level is checked by a solver before you see it, so the goal is always reachable.",
                ),
                controls = listOf("Swipe up, down, left or right. Undo is limited on harder levels."),
                tips = listOf("Keep your biggest tile in a corner and build towards it."),
            ),
        ),
        GameMode(
            "patches", "QLT", "Quilt", "Stitch the grid into rectangular patches.", Category.NUMBER, PatchesEngine(),
            Tutorial(
                goal = "Divide the whole grid into rectangular patches, one clue in each.",
                rules = listOf(
                    "Every cell belongs to exactly one patch, and every patch contains exactly one clue.",
                    "A clue's number is the patch's area (number of cells).",
                    "The clue's icon sets the shape: square, wide (wider than tall), tall (taller than wide), or any rectangle.",
                    "Some clues have no number: then only the shape is known.",
                    "Grey holes (from Hard) are not part of any patch.",
                ),
                controls = listOf("Drag from one corner of a patch to the opposite corner.", "Tap a patch to remove it. Drawing over patches replaces them."),
                tips = listOf("Squares and prime-sized wide or tall patches have very few ways to fit.", "Leave big any-shape clues for last."),
            ),
        ),
        // ---------- Logic & strategy ----------
        GameMode(
            "n_queens", "QNS", "N-Queens", "Place queens that never attack.", Category.LOGIC, QueensEngine(),
            Tutorial(
                goal = "Place one queen in every row so that no two queens attack each other.",
                rules = listOf(
                    "Classic boards: no two queens may share a row, column or diagonal. Crossed squares are restricted; crowned queens are pre-placed.",
                    "Open boards: the pure N-Queens problem. Any valid arrangement wins.",
                    "Region boards: one queen per row, column and colour region, and no two queens may touch, even diagonally.",
                ),
                controls = listOf("Classic: tap to place or remove a queen. Long-press to mark a square.", "Regions: tap once to mark ✕, twice for a queen, three times to clear."),
                tips = listOf("Turn on attack highlighting to see which squares are taken.", "On region boards, a region squeezed into one row or column claims it."),
            ),
        ),
        GameMode(
            "light_up", "LUP", "Light Up", "Light every cell with bulbs.", Category.LOGIC, LightUpEngine(),
            Tutorial(
                goal = "Place bulbs so that every white cell is lit.",
                rules = listOf(
                    "A bulb lights its own row and column until a black cell blocks the light.",
                    "No bulb may shine on another bulb.",
                    "A numbered black cell has exactly that many bulbs on its four sides.",
                ),
                controls = listOf("Tap a white cell: bulb → dot (no bulb) → empty."),
                tips = listOf("A 4 (or a 3 against an edge) fixes all its bulbs at once. A 0 rules out all four neighbours."),
            ),
        ),
        GameMode(
            "nonogram", "NON", "Nonogram", "Reveal the hidden picture.", Category.LOGIC, NonogramEngine(),
            Tutorial(
                goal = "Fill cells to reveal a picture.",
                rules = listOf(
                    "The numbers beside each row and above each column are the lengths of its runs of filled cells, in order.",
                    "Runs are separated by at least one empty cell.",
                    "Every puzzle has exactly one solution.",
                ),
                controls = listOf("Tap to fill; switch to ✕ mode to mark empty cells. Drag to paint a line."),
                tips = listOf("A run longer than half its line always covers the middle cells."),
            ),
        ),
        GameMode(
            "memory_grid", "MEM", "Memory Grid", "Remember the lit cells.", Category.LOGIC, MemoryGridEngine(),
            Tutorial(
                goal = "Memorise the cells that light up, then tap them all.",
                rules = listOf(
                    "The pattern shows for a moment, then hides.",
                    "Sequence levels light the cells one at a time: tap them in the same order.",
                    "Each wrong tap costs a life.",
                ),
                controls = listOf("Watch, then tap."),
                tips = listOf("Group lit cells into shapes or letters to remember them."),
            ),
        ),
        GameMode(
            "pattern_logic", "PTN", "Pattern Logic", "Spot the rule and complete it.", Category.LOGIC, PatternLogicEngine(),
            Tutorial(
                goal = "Find the rule and choose the missing piece.",
                rules = listOf(
                    "Matrices: each row of the 3×3 grid follows rules for shape, colour, count, fill and rotation. Pick the figure for the empty cell.",
                    "Sequences: choose the number that comes next.",
                    "Every question has exactly one answer; wrong picks cost a life.",
                ),
                controls = listOf("Tap an option to answer."),
                tips = listOf("Check one attribute at a time: shape, then colour, then count."),
            ),
        ),
        GameMode(
            "color_sort", "CSR", "Color Sort", "Sort every colour into its own tube.", Category.LOGIC, ColorSortEngine(),
            Tutorial(
                goal = "Sort the blocks so each tube holds one colour.",
                rules = listOf(
                    "Pour the top run of one colour onto an empty tube or onto the same colour.",
                    "A tube holds four blocks.",
                    "Every level is solved by the computer before you see it.",
                ),
                controls = listOf("Tap a tube to pick it up, then tap where to pour."),
                tips = listOf("Keep an empty tube free for as long as you can."),
            ),
        ),
    )

    private val byId = modes.associateBy { it.id }
    private val byCode = modes.associateBy { it.code }

    fun mode(id: String): GameMode = byId[id] ?: throw IllegalArgumentException("Unknown mode $id")
    fun modeOrNull(id: String): GameMode? = byId[id]
    fun byCode(code: String): GameMode? = byCode[code.uppercase()]
    fun byCategory(): Map<Category, List<GameMode>> = Category.entries.associateWith { c -> modes.filter { it.category == c } }

    /**
     * Generates the puzzle for [spec]. If its fingerprint is in [avoid] (puzzles the player has already seen),
     * the seed is advanced deterministically and generation retried, so repeats are skipped. The returned
     * spec holds the seed actually used, so share codes always reproduce the exact puzzle.
     */
    fun generate(spec: LevelSpec, avoid: Set<String> = emptySet(), retries: Int = 6): GeneratedPuzzle {
        val mode = mode(spec.modeId)
        var current = spec
        var fallback: GeneratedPuzzle? = null
        for (attempt in 0..retries) {
            val puzzle = mode.anyEngine.generate(current)
            val info = mode.anyEngine.info(puzzle)
            val generated = GeneratedPuzzle(mode, current, puzzle, info)
            if (info.fingerprint !in avoid) return generated
            if (fallback == null) fallback = generated
            current = current.copy(seed = Seeds.combine(spec.seed, attempt + 1L))
        }
        return fallback!!
    }

    /** Career level [level] (1-based): the same puzzle for every player. */
    fun careerSpec(modeId: String, level: Int): LevelSpec =
        LevelSpec(modeId, Progression.tierFor(level), Seeds.career(modeId, level), null, Progression.progressInTier(level))

    fun freePlaySpec(modeId: String, tier: Difficulty, variant: String?, nonce: Long): LevelSpec {
        val rng = Rng(nonce)
        return LevelSpec(modeId, tier, Seeds.freePlay(modeId, tier, nonce), variant?.takeIf { it != "mixed" }, rng.nextDouble())
    }

    /** Daily difficulty follows the week like LinkedIn's games: gentle on Monday, hardest on Sunday. */
    fun dailyTier(epochDay: Long): Difficulty {
        val dayOfWeek = Math.floorMod(epochDay + 3, 7L).toInt() // 0 = Monday (1970-01-01 was a Thursday)
        return listOf(Difficulty.EASY, Difficulty.NORMAL, Difficulty.NORMAL, Difficulty.MEDIUM, Difficulty.MEDIUM, Difficulty.HARD, Difficulty.EXPERT)[dayOfWeek]
    }

    fun dailySpec(modeId: String, epochDay: Long): LevelSpec =
        LevelSpec(modeId, dailyTier(epochDay), Seeds.daily(modeId, epochDay), null, 0.5)

    /** Three featured modes for the day, the same for everyone. */
    fun featuredDaily(epochDay: Long): List<GameMode> = Rng(Seeds.combine(Seeds.hash("featured"), epochDay)).shuffled(modes).take(3)

    /** Monday-based week number. */
    fun weekIndex(epochDay: Long): Long = Math.floorDiv(epochDay - 4, 7L)

    /** The weekly challenge: three harder puzzles from different categories. */
    fun weeklySpecs(weekIndex: Long): List<LevelSpec> {
        val rng = Rng(Seeds.combine(Seeds.hash("weekly-set"), weekIndex))
        val picks = Category.entries.map { c -> rng.pick(modes.filter { it.category == c }) }
        val tiers = listOf(Difficulty.HARD, Difficulty.EXPERT, Difficulty.MASTER)
        return picks.mapIndexed { i, m -> LevelSpec(m.id, tiers[i], Seeds.weekly(m.id, weekIndex, i), null, 0.5) }
    }

    fun shareCode(spec: LevelSpec): String = ShareCode.encode(mode(spec.modeId).code, spec.difficulty, spec.variant, spec.seed)

    /** Mode codes used before Zip and Patches were renamed, so old share codes keep working. */
    private val RENAMED_CODES = mapOf("ZIP" to "WAY", "PAT" to "QLT")

    fun specFromShareCode(code: String): LevelSpec? {
        val decoded = ShareCode.decode(code) ?: return null
        val mode = byCode(decoded.modeCode) ?: byCode(RENAMED_CODES[decoded.modeCode] ?: return null) ?: return null
        return LevelSpec(mode.id, decoded.difficulty, decoded.seed, decoded.variant, 0.5)
    }
}
