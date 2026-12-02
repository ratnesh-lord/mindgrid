# Grid Gym (formerly MINDGRID) — Design

This document covers the architecture, data models, puzzle-generation algorithms, navigation and roadmap.
It describes the code as it is in this repository.

## 1. Architecture

```
┌──────────────────────────────── :app (Android) ───────────────────────────────┐
│  ui/screens   Splash · Home · Library · Mode · Game · Stats · Achievements ·   │
│               Daily · Settings          (Jetpack Compose, Material 3)          │
│  ui/boards    16 Canvas boards + gesture helpers (drag paths, taps, swipes)     │
│  ui/nav       Back stack; one ViewModelStore per entry                         │
│  game/        GameViewModel (session, undo/redo, hints, timer, autosave),      │
│               Prefetcher (next level generated in the background)              │
│  ui/viewmodels Home, Library, Mode, Stats, Daily, Settings ViewModels           │
│  data/        Room (records, progress, saves, achievements, seen puzzles),      │
│               DataStore (settings), XP, stats, achievements                    │
│  audio/       Synthesised SFX (SoundPool), haptics                             │
└───────────────────────────────────────┬───────────────────────────────────────┘
                                        │ depends on
┌───────────────────────────── :engine:catalog (Kotlin/JVM) ────────────────────┐
│  GameCatalog: the 16 modes, categories, tutorials, career/daily/weekly specs,  │
│  share codes, duplicate-avoiding generation                                    │
└───────────────────────────────────────┬───────────────────────────────────────┘
          ┌───────────────┬─────────────┼──────────────┬───────────────┐
   :engine:dotconnect  :engine:zip  … one module per game …  :engine:colorsort
          └───────────────┴─────────────┼──────────────┴───────────────┘
                                        │ depends on
┌────────────────────────────── :engine:core (Kotlin/JVM) ──────────────────────┐
│  Rng (xoshiro256**), Seeds, Grid, Paths (Hamiltonian/backbite), Fingerprint,   │
│  Progression, LevelSpec, PuzzleEngine/GameRules interfaces, History, Codec,    │
│  ShareCode, Budget                                                             │
└────────────────────────────────────────────────────────────────────────────────┘
```

* **Engines are pure Kotlin.** Each game is a separate Gradle module with no Android dependency. Its rules,
  generator, solver, hint logic and state codec are unit-tested on a plain JVM.
* **MVVM.** Screens observe `StateFlow`s from ViewModels. The ViewModels read repositories (Room flows,
  DataStore flows) and call the engines. Board composables are stateless renderers of an immutable game
  state. They report moves back to `GameViewModel` (`beginStroke`/`preview`/`endStroke` for drags,
  `commit` for taps).
* **Immutable states.** Every move produces a new state object, which makes undo/redo a stack of
  previous states (`History`). It also makes autosave and resume a matter of encoding a state.
* **Coroutines/Flow.** Generation and hints run on `Dispatchers.Default`; the database runs on Room's
  executors. The UI observes flows with `collectAsStateWithLifecycle`.

### Interfaces every game implements

```kotlin
interface PuzzleEngine<P, S> {
    val modeId: String
    val rules: GameRules<P, S>
    val variants: List<Variant>
    fun generate(spec: LevelSpec): P          // guaranteed solvable
    fun info(puzzle: P): PuzzleInfo           // fingerprint, rating, mechanics, limits
    fun verify(puzzle: P): Boolean            // independent re-check used by tests
}
interface GameRules<P, S> {
    fun initialState(p: P): S
    fun isSolved(p: P, s: S): Boolean         // full rule check, not "equals the stored answer"
    fun isFailed(p: P, s: S): Boolean         // lives / move limits / no moves
    fun progress(p: P, s: S): Float
    fun moves(s: S): Int; fun mistakes(s: S): Int
    fun hint(p: P, s: S): Hint<S>?            // new state + explanation + cells to highlight
    fun undoLimit(p: P): Int?
    fun encode(s: S): String; fun decode(p: P, data: String): S?
}
```

## 2. Data models

### Puzzle specification

`LevelSpec(modeId, difficulty, seed, variant?, progress)` describes a puzzle completely. Generation is a
pure function of the spec, so a puzzle never needs to be stored. Saves keep the spec plus the encoded
player state.

| Spec source | Seed |
|---|---|
| Career level *n* | `Seeds.career(mode, n)`: the same level for every player |
| Free play | `Seeds.freePlay(mode, tier, nonce)`; the nonce combines a per-install random salt with a counter |
| Daily | `Seeds.daily(mode, epochDay)`; the tier follows the weekday (Mon Easy → Sun Expert) |
| Weekly | `Seeds.weekly(mode, weekIndex, slot)`: 3 puzzles (Hard/Expert/Master), one per category |
| Shared | Decoded from a share code `MG1-<MODE>-<TIER>[-<VARIANT>]-<SEED36>` |

The random generator is our own xoshiro256** seeded with SplitMix64, not a platform RNG. Puzzles are
therefore identical on every device and in every app version that keeps the same generator.

### Room (database `mindgrid.db`, version 1)

| Table | Purpose | Key fields |
|---|---|---|
| `game_records` | One row per finished game; all statistics are derived from these rows | mode, variant, difficulty, seed, kind, challengeKey, levelNumber, solved, durationMs, moves, mistakes, hintsUsed, perfect, rating, xp, finishedAt, dayEpoch |
| `mode_progress` | Career position per mode | careerLevel, highestTier, lastPlayedAt |
| `saved_games` | Autosave slot per mode/challenge (`career:zip`, `daily:20423:zip`, …) | spec fields, encoded state, elapsedMs, hints, undos, completion |
| `achievements` | Unlocked achievement ids | unlockedAt |
| `seen_puzzles` | Fingerprints of seen puzzles (duplicate avoidance) | (modeId, fingerprint) |

### DataStore (Preferences)

Theme mode, accent theme, sound, haptics, timer visibility, attack highlighting, colour-blind labels,
tutorials seen, mechanics already announced, player name, and the free-play counter and install salt.

### Derived statistics

`StatsCalculator` computes: played, solved, current and best day streak, best and average time, hints,
accuracy (= 1 − mistakes/moves), highest tier, XP, perfect solves, daily and weekly counts, per-mode and
per-category numbers, best time per tier (personal bests) and the last 14 days of activity.
XP: base 10/15/20/30/45/65/90/120 by tier, ×1.2 without hints, ×1.2 for Perfect, ×1.5 for daily, ×2 for
weekly. The level-*L* threshold is 60·(L−1)^1.55.

## 3. Puzzle generation

The general rule is that **the generator either constructs a solution first or certifies one with a
solver**. When a puzzle type depends on a unique solution, an exact solver counts solutions up to two,
and the generator repairs the puzzle until exactly one remains. Every engine has a `verify()` used by tests
at scale. `CatalogScaleTest` additionally generates every mode at every tier, checks determinism, share
codes, duplicate avoidance, and that difficulty ratings rise with the tiers.

| Mode | Construction | Guarantee | Difficulty rating |
|---|---|---|---|
| **Dot Connect** | Random Hamiltonian path over the board (snake + *backbite* moves) cut into segments of ≥3 cells; each segment is one colour; on Hard+ a few short segments become blocked cells | A full-coverage solution exists by construction | Board size, colours, path length, bends, detour factor, obstacles |
| **Waypoints** (`zip`) | Random Hamiltonian path (also on irregular shapes, via Warnsdorff search); numbers along it; walls only on edges the path doesn't use | Fill boards: exact solver (connectivity and dead-end pruning) proves uniqueness; ambiguity is repaired with walls/extra numbers | Solver work, size, clue sparsity, walls |
| **Number Trail** | Hamiltonian king-move path (backbite on the 8-neighbour graph); odd/even trails take a prefix and scatter the other parity as distractors | Trail exists by construction; hidden-number boards are made unique with a Hidato solver | Trail length and variation (hidden boards add solver work) |
| **One Line** | Random walk on a dot lattice (no crossing diagonals) whose edges become the figure; some edges doubled or one-way | The walk itself is a valid stroke (Euler trail) | Lines, average degree, doubles, one-way edges |
| **Maze Logic** | Recursive backtracker with light braiding; exit = farthest cell; doors on the solution route, each key in a dead end reachable before its door | BFS over (cell, keys) state proves the route | Size, route length, dead ends, keys, fog |
| **Mini / Classic Sudoku** | Random full grid, then clue removal in random (symmetric) order | Every removal keeps exactly one solution (bitmask solver); lower tiers also require solvability with allowed techniques | Hardest human technique needed (singles → locked candidates → pairs → triples → X-Wing → XY-Wing → trial) |
| **Number Path** | Random self-avoiding path; target = its sum; blocked cells and stars added off/on the path | Path exists by construction; boards with too many alternative routes are re-rolled | Path length, solver work, number of alternative routes |
| **2048** | Seeded spawns indexed by move number | A beam-search bot that sees the seeded spawns must reach the goal before the level is used (otherwise the goal is lowered) | Target tile, blocked cells, undo limit |
| **Quilt** (`patches`) | Random rectangle partition (and holes on Hard+); clue = area + shape icon; information removed clue by clue | Exact-cover solver keeps exactly one solution after each removal | Solver work, candidates per clue, hidden sizes, any-shape clues |
| **N-Queens** | Classic: random solution, then restricted squares/pre-placed queens until unique (minimised on harder tiers). Regions: regions grown from a no-touch placement, repaired by greedy cell reassignment until unique | Exact bitmask solvers; open boards accept any valid arrangement | Solver work, constraint density, number of probing deductions |
| **Light Up** | Symmetric black cells; greedy bulbs (a bulb on an unlit cell never sees another); all numbers shown, then removed | Exact solver with propagation; alternative solutions removed by turning one of their bulbs into a numbered black cell | Solver work and share of hidden numbers |
| **Nonogram** | Procedural pixel art (mirrored creatures, emblems, landscapes, blobs) smoothed by a cellular automaton | Line solver must fully solve the picture (Master+ may need branching but must still be unique) | Size, clue count, deep-logic share |
| **Memory Grid** | Random cells (or a sequence) | Always solvable | Pattern size, grid, sequence, display time |
| **Pattern Logic** | Matrix: per-attribute row rules (constant, progression, distribution, arithmetic). Sequence: rule families | Every rule family that fits the visible cells is evaluated; a question is used only if they agree on one answer, and every wrong option breaks a rule | Varying attributes, rule types, option count |
| **Color Sort** | Shuffled full tubes plus two empty | DFS solver with memoised positions must find a solution | Colours, solution length, search work |

### Difficulty progression

Each mode has its own endless career. Level *n* maps to a tier through `Progression.tierStarts =
[1, 9, 21, 41, 71, 111, 161, 231]` (Beginner … Insane), and to a position 0..1 inside the tier that
ramps board size and density. Insane never ends: its position approaches 1 asymptotically. New mechanics
are introduced by tier (fill rule, walls, shapes, obstacles, keys, fog, hidden numbers, diagonal Sudoku,
region Queens, …). The app announces each mechanic the first time it appears.

### Duplicates and near-duplicates

`Fingerprint.grid` hashes a puzzle's clue grid under every rotation/reflection (8 for square boards) and,
where colours or digits are interchangeable, after relabelling values by first appearance. It keeps the
minimum, so mirror images and recoloured copies collide. Career and free-play generation skip any
fingerprint already in `seen_puzzles`: the seed is advanced deterministically and the effective seed is
saved and shared.

## 4. Navigation flow

```
Splash ──▶ Home ─┬─▶ Library ──▶ Mode (career · difficulty · variation · stats · rules) ──▶ Game
                 ├─▶ Daily (featured 3 · weekly set · all dailies) ────────────────────────▶ Game
                 ├─▶ Continue (resumes the latest autosave) ──────────────────────────────▶ Game
                 ├─▶ Shared code dialog ──────────────────────────────────────────────────▶ Game
                 ├─▶ Statistics
                 ├─▶ Achievements
                 └─▶ Settings
Game ── solved ──▶ Level complete (stars, XP, level-up, personal best, achievements)
                     ├─ Next level / New puzzle  (replaces the game screen)
                     ├─ Replay · Share · Back
Game ── failed ──▶ Try again (same puzzle)
```

The back stack lives in an Activity-scoped ViewModel, so it survives rotation. Each entry owns a
`ViewModelStore`, which is cleared after the exit animation when the entry is popped.

## 5. Roadmap

Done in this version:

1. Engine core and all 16 engines, with verified generation and scale tests.
2. Catalog: categories, tutorials, career/daily/weekly/free-play specs, share codes.
3. Android app: all screens, 16 boards, MVVM, Room, DataStore, autosave/resume, XP, achievements,
   cosmetic themes unlocked by level, haptics, synthesised sound, dark/light mode, landscape and
   wide-screen game layout (board left, controls right).
4. CI: engine tests, Robolectric app tests (persistence, touch interactions, screenshots), an emulator
   smoke test of the release APK on Android 10 and 15 (every screen and game, process death, rotation),
   and a signed APK published to GitHub Releases only when all of that passes.

Next candidates:

* Global leaderboards (needs a backend: e.g. Firebase or Play Games Services, opt-in).
* Optional cloud sync beyond Android Auto Backup (e.g. Play Games saved games).
* Richer tablet layouts (e.g. library and mode details side by side), more Pattern Logic rule families,
  more Nonogram picture styles.
* Optional rewarded-ad hint top-ups or a one-time "supporter" unlock (cosmetic only), if ever needed.
