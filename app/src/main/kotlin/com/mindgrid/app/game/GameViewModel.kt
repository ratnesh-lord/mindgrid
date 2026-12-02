package com.mindgrid.app.game

import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mindgrid.app.AppContainer
import com.mindgrid.app.data.FinishResult
import com.mindgrid.app.data.Xp
import com.mindgrid.app.data.db.GameRecordEntity
import com.mindgrid.app.data.db.SavedGameEntity
import com.mindgrid.engine.catalog.ChallengeKind
import com.mindgrid.engine.catalog.GameCatalog
import com.mindgrid.engine.catalog.GeneratedPuzzle
import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.History
import com.mindgrid.engine.core.LevelSpec
import com.mindgrid.engine.dotconnect.DotPuzzle
import com.mindgrid.engine.dotconnect.DotState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What the player asked to play. */
sealed interface PlayRequest {
    val modeId: String
}

data class CareerPlay(override val modeId: String, val level: Int? = null) : PlayRequest
data class FreePlay(override val modeId: String, val difficulty: Difficulty, val variant: String?) : PlayRequest
data class DailyPlay(override val modeId: String, val epochDay: Long) : PlayRequest
data class WeeklyPlay(override val modeId: String, val weekIndex: Long, val slot: Int) : PlayRequest
data class SharedPlay(override val modeId: String, val code: String) : PlayRequest

enum class ToastKind { HINT, INFO, WARN }

data class Toast(val message: String, val cells: List<Int>, val token: Int, val kind: ToastKind)

data class FinishInfo(
    val solved: Boolean,
    val reason: String?,
    val timeMs: Long,
    val moves: Int,
    val mistakes: Int,
    val hints: Int,
    val perfect: Boolean,
    val stars: Int,
    val xp: Int,
    val result: FinishResult?,
    val shareCode: String,
    val rating: Int,
)

data class GameUi(
    val loading: Boolean = true,
    val generated: GeneratedPuzzle? = null,
    val state: Any? = null,
    /** Increments on every state change so boards redraw even if a state object is reused. */
    val version: Int = 0,
    val paused: Boolean = false,
    val hintsUsed: Int = 0,
    val undosUsed: Int = 0,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val toast: Toast? = null,
    val finish: FinishInfo? = null,
    val title: String = "",
    val subtitle: String = "",
    val showTutorial: Boolean = false,
    val newMechanics: List<String> = emptyList(),
    val error: String? = null,
)

const val GENERATOR_VERSION = 1

/** Hints allowed per puzzle. Restarting mid-game doesn't refill them; a new attempt after the result does. */
const val HINTS_PER_PUZZLE = 2

/**
 * One game session: generates (or resumes) the puzzle, keeps the immutable game state with undo/redo,
 * runs the timer, gives hints, autosaves, and records the result with XP and achievements.
 */
class GameViewModel(private val container: AppContainer, val request: PlayRequest) : ViewModel() {
    val mode = GameCatalog.mode(request.modeId)
    private val rules = mode.rules

    private val _ui = MutableStateFlow(GameUi(title = mode.title))
    val ui: StateFlow<GameUi> = _ui.asStateFlow()

    /** Elapsed play time, kept separate so the ticking clock doesn't recompose the board. */
    private val _elapsed = MutableStateFlow(0L)
    val elapsed: StateFlow<Long> = _elapsed.asStateFlow()

    private val history = History<Any>()
    private var strokeStart: Any? = null
    private var finished = false
    private var foreground = true
    private var lastTick = 0L
    private var toastToken = 0
    private var saveJob: Job? = null
    private var timerJob: Job? = null

    private val kind: ChallengeKind = when (request) {
        is CareerPlay -> ChallengeKind.CAREER
        is FreePlay -> ChallengeKind.FREE_PLAY
        is DailyPlay -> ChallengeKind.DAILY
        is WeeklyPlay -> ChallengeKind.WEEKLY
        is SharedPlay -> ChallengeKind.SHARED
    }
    private val slot: String = when (request) {
        is CareerPlay -> "career:${request.modeId}"
        is FreePlay -> "free:${request.modeId}:${request.difficulty.name}:${request.variant ?: "mixed"}"
        is DailyPlay -> "daily:${request.epochDay}:${request.modeId}"
        is WeeklyPlay -> "weekly:${request.weekIndex}:${request.slot}"
        is SharedPlay -> "shared:${request.code}"
    }
    val challengeKey: String? = when (request) {
        is DailyPlay -> "daily:${request.epochDay}:${request.modeId}"
        is WeeklyPlay -> "weekly:${request.weekIndex}:${request.slot}"
        else -> null
    }
    private var levelNumber: Int? = null

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        try {
            val settings = container.settings.current()
            val save = container.progress.loadSave(slot)?.takeIf { it.generatorVersion == GENERATOR_VERSION && it.modeId == mode.id }
            val spec: LevelSpec = when (request) {
                is CareerPlay -> {
                    val level = request.level ?: container.progress.careerLevel(mode.id)
                    levelNumber = level
                    if (save != null && save.levelNumber == level) save.toSpec() else GameCatalog.careerSpec(mode.id, level)
                }
                is FreePlay -> save?.toSpec() ?: GameCatalog.freePlaySpec(mode.id, request.difficulty, request.variant, container.settings.nextFreePlayNonce())
                is DailyPlay -> GameCatalog.dailySpec(mode.id, request.epochDay)
                is WeeklyPlay -> GameCatalog.weeklySpecs(request.weekIndex)[request.slot]
                is SharedPlay -> GameCatalog.specFromShareCode(request.code) ?: throw IllegalArgumentException("Invalid puzzle code")
            }
            val resumed = save != null && save.seed == spec.seed && save.difficulty == spec.difficulty.ordinal
            val avoid = if (!resumed && (kind == ChallengeKind.CAREER || kind == ChallengeKind.FREE_PLAY)) container.progress.seenFingerprints(mode.id) else emptySet()
            val started = SystemClock.elapsedRealtime()
            var source = "generated"
            val generated = withContext(Dispatchers.Default) {
                if (resumed) {
                    source = "resumed"
                    GameCatalog.generate(spec)
                } else {
                    container.prefetcher.take(spec, avoid)?.also { source = "prefetched" } ?: GameCatalog.generate(spec, avoid)
                }
            }
            Log.i(LOG_TAG, "load mode=${mode.id} tier=${spec.difficulty.name} variant=${generated.spec.variant} source=$source ms=${SystemClock.elapsedRealtime() - started}")
            val initial = rules.initialState(generated.puzzle)
            val state = if (resumed) rules.decode(generated.puzzle, save!!.state) ?: initial else initial
            if (resumed) _elapsed.value = save!!.elapsedMs
            container.progress.markSeen(mode.id, generated.info.fingerprint)
            val firstTime = mode.id !in settings.tutorialsSeen
            val fresh = container.settings.announce(mode.id, generated.info.mechanics)
            _ui.value = GameUi(
                loading = false,
                generated = generated,
                state = state,
                hintsUsed = if (resumed) save!!.hintsUsed else 0,
                undosUsed = if (resumed) save!!.undosUsed else 0,
                title = mode.title,
                subtitle = subtitle(generated),
                showTutorial = firstTime,
                newMechanics = if (firstTime) emptyList() else fresh.filter { it in MECHANIC_LABELS }.map { MECHANIC_LABELS.getValue(it) },
            )
            startTimer()
            prefetchNext()
        } catch (e: Exception) {
            _ui.update { it.copy(loading = false, error = e.message ?: "This puzzle couldn't be created.") }
        }
    }

    private fun SavedGameEntity.toSpec() = LevelSpec(modeId, Difficulty.entries[difficulty], seed, variantId, progress)

    private fun subtitle(g: GeneratedPuzzle): String {
        val tier = g.spec.difficulty.label
        return when (request) {
            is CareerPlay -> "Level ${levelNumber ?: 1} · $tier · ${g.info.sizeLabel}"
            is FreePlay -> "Free play · $tier · ${g.info.sizeLabel}"
            is DailyPlay -> "Daily · " + LocalDate.ofEpochDay(request.epochDay).format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())) + " · $tier"
            is WeeklyPlay -> "Weekly challenge · $tier"
            is SharedPlay -> "Shared puzzle · $tier"
        }
    }

    private fun prefetchNext() {
        val level = levelNumber ?: return
        if (kind != ChallengeKind.CAREER) return
        viewModelScope.launch {
            val avoid = container.progress.seenFingerprints(mode.id)
            container.prefetcher.prefetch(GameCatalog.careerSpec(mode.id, level + 1), avoid)
        }
    }

    private fun startTimer() {
        timerJob?.cancel()
        lastTick = SystemClock.elapsedRealtime()
        timerJob = viewModelScope.launch {
            while (isActive) {
                delay(200)
                val now = SystemClock.elapsedRealtime()
                val dt = now - lastTick
                lastTick = now
                val ui = _ui.value
                if (ui.loading || ui.paused || finished || ui.showTutorial || !foreground) continue
                _elapsed.value += dt
                val limit = ui.generated?.info?.timeLimitSeconds
                if (limit != null && _elapsed.value >= limit * 1000L) finish(false, "Time's up!")
            }
        }
    }

    // ---------- Board actions ----------

    fun beginStroke() {
        if (finished) return
        strokeStart = _ui.value.state
    }

    /** Updates the state during a gesture without creating an undo step for every cell. */
    fun preview(state: Any) {
        if (finished) return
        setState(state)
    }

    fun endStroke() {
        val start = strokeStart ?: return
        strokeStart = null
        val current = _ui.value.state ?: return
        if (current !== start) {
            history.push(start)
            refreshHistory()
        }
    }

    /** A discrete move (tap, swipe): records an undo step. */
    fun commit(state: Any) {
        if (finished) return
        val current = _ui.value.state ?: return
        if (state === current) return
        history.push(current)
        setState(state)
        refreshHistory()
    }

    private fun setState(state: Any) {
        _ui.update { it.copy(state = state, version = it.version + 1) }
        scheduleSave()
        checkEnd(state)
    }

    private fun refreshHistory() = _ui.update { it.copy(canUndo = history.canUndo, canRedo = history.canRedo) }

    private fun checkEnd(state: Any) {
        val g = _ui.value.generated ?: return
        if (rules.isSolved(g.puzzle, state)) finish(true, null)
        else if (rules.isFailed(g.puzzle, state)) finish(false, failureText())
    }

    private fun failureText(): String = when (mode.id) {
        "memory_grid", "pattern_logic" -> "Out of lives"
        "number_trail" -> if (_ui.value.generated?.info?.moveLimit != null) "Out of moves" else "Out of lives"
        "game_2048" -> "No moves left"
        else -> "Not this time"
    }

    fun undo() {
        val ui = _ui.value
        val g = ui.generated ?: return
        if (finished) return
        val limit = rules.undoLimit(g.puzzle)
        if (limit != null && ui.undosUsed >= limit) {
            toast("No undos left on this level.", ToastKind.WARN)
            return
        }
        val previous = history.undo(ui.state ?: return) ?: return
        _ui.update { it.copy(undosUsed = it.undosUsed + 1) }
        setState(previous)
        refreshHistory()
    }

    fun redo() {
        if (finished) return
        val next = history.redo(_ui.value.state ?: return) ?: return
        setState(next)
        refreshHistory()
    }

    fun restart() {
        val g = _ui.value.generated ?: return
        if (finished) return
        val current = _ui.value.state ?: return
        history.push(current)
        setState(rules.initialState(g.puzzle))
        refreshHistory()
    }

    fun hint() {
        val ui = _ui.value
        val g = ui.generated ?: return
        val state = ui.state ?: return
        if (finished) return
        if (ui.hintsUsed >= HINTS_PER_PUZZLE) {
            toast("No hints left for this puzzle.", ToastKind.INFO)
            return
        }
        viewModelScope.launch {
            val hint = withContext(Dispatchers.Default) { rules.hint(g.puzzle, state) }
            if (hint == null) {
                toast("Nothing to hint here.", ToastKind.INFO)
                return@launch
            }
            // A second tap while the first hint was being worked out finds the state already changed.
            if (_ui.value.state !== state || _ui.value.hintsUsed >= HINTS_PER_PUZZLE) return@launch
            history.push(state)
            _ui.update { it.copy(hintsUsed = it.hintsUsed + 1, toast = Toast(hint.message, hint.cells, ++toastToken, ToastKind.HINT)) }
            setState(hint.state)
            refreshHistory()
        }
    }

    fun toast(message: String, kind: ToastKind = ToastKind.INFO, cells: List<Int> = emptyList()) =
        _ui.update { it.copy(toast = Toast(message, cells, ++toastToken, kind)) }

    fun dismissToast() = _ui.update { it.copy(toast = null) }

    fun setPaused(paused: Boolean) {
        if (finished) return
        _ui.update { it.copy(paused = paused) }
        if (paused) saveNow()
    }

    fun onForeground(visible: Boolean) {
        foreground = visible
        lastTick = SystemClock.elapsedRealtime()
        if (!visible) saveNow()
    }

    fun showTutorial(show: Boolean) {
        _ui.update { it.copy(showTutorial = show) }
        if (!show) viewModelScope.launch { container.settings.markTutorialSeen(mode.id) }
    }

    fun dismissMechanics() = _ui.update { it.copy(newMechanics = emptyList()) }

    /** Plays the same puzzle again from the start (after a failure or from the completion screen). */
    fun retry() {
        val g = _ui.value.generated ?: return
        finished = false
        history.clear()
        _elapsed.value = 0
        _ui.update { it.copy(state = rules.initialState(g.puzzle), version = it.version + 1, finish = null, hintsUsed = 0, undosUsed = 0, canUndo = false, canRedo = false, paused = false) }
    }

    /** Where "Next" goes after a win, or null when the session should return to the previous screen. */
    fun nextRequest(): PlayRequest? = when (request) {
        is CareerPlay -> CareerPlay(mode.id, (levelNumber ?: 1) + 1)
        is FreePlay -> request.copy()
        else -> null
    }

    // ---------- Finishing ----------

    private fun finish(solved: Boolean, reason: String?) {
        if (finished) return
        finished = true
        val ui = _ui.value
        val g = ui.generated ?: return
        val state = ui.state ?: return
        val moves = rules.moves(state)
        val mistakes = rules.mistakes(state)
        val hints = ui.hintsUsed
        val perfect = solved && hints == 0 && mistakes == 0 && flowPerfect(g, state)
        val xp = Xp.reward(g.spec.difficulty, kind, hints, perfect, solved)
        val stars = when {
            !solved -> 0
            perfect -> 3
            hints <= 1 && mistakes <= 2 -> 2
            else -> 1
        }
        val time = _elapsed.value
        val info = FinishInfo(solved, reason, time, moves, mistakes, hints, perfect, stars, xp, null, g.shareCode, g.info.rating)
        _ui.update { it.copy(finish = info, toast = null) }
        val record = GameRecordEntity(
            modeId = mode.id,
            variantId = g.info.variantId,
            difficulty = g.spec.difficulty.ordinal,
            seed = g.spec.seed,
            kind = kind.name,
            challengeKey = challengeKey,
            levelNumber = levelNumber,
            solved = solved,
            durationMs = time,
            moves = moves,
            mistakes = mistakes,
            hintsUsed = hints,
            perfect = perfect,
            rating = g.info.rating,
            xp = xp,
            finishedAt = System.currentTimeMillis(),
            dayEpoch = container.progress.todayEpoch(),
        )
        container.appScope.launch {
            container.progress.deleteSave(slot)
            val result = container.progress.recordFinish(record, advanceCareer = kind == ChallengeKind.CAREER)
            _ui.update { u -> u.copy(finish = u.finish?.copy(result = result)) }
        }
    }

    /** Dot Connect's "perfect" also needs one stroke per colour. */
    private fun flowPerfect(g: GeneratedPuzzle, state: Any): Boolean {
        val p = g.puzzle as? DotPuzzle ?: return true
        return (state as DotState).moves <= p.colors
    }

    // ---------- Saving ----------

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(800)
            saveNow()
        }
    }

    fun saveNow() {
        val ui = _ui.value
        val g = ui.generated ?: return
        val state = ui.state ?: return
        if (finished) return
        val entity = SavedGameEntity(
            slot = slot,
            modeId = mode.id,
            variantId = g.spec.variant,
            difficulty = g.spec.difficulty.ordinal,
            seed = g.spec.seed,
            progress = g.spec.progress,
            kind = kind.name,
            challengeKey = challengeKey,
            levelNumber = levelNumber,
            state = rules.encode(state),
            elapsedMs = _elapsed.value,
            hintsUsed = ui.hintsUsed,
            undosUsed = ui.undosUsed,
            completion = rules.progress(g.puzzle, state),
            updatedAt = System.currentTimeMillis(),
            generatorVersion = GENERATOR_VERSION,
        )
        container.appScope.launch { container.progress.save(entity) }
    }

    override fun onCleared() {
        saveNow()
        super.onCleared()
    }

    companion object {
        val MECHANIC_LABELS = mapOf(
            "fill" to "Fill the board: every cell must be used.",
            "obstacles" to "Obstacles: blocked cells can't be used.",
            "walls" to "Walls: the path can't cross the thick lines.",
            "shapes" to "New board shapes.",
            "mandatory" to "Must-visit cells: pass through every dotted cell.",
            "timed" to "Against the clock: finish before time runs out.",
            "keys" to "Keys and doors: collect a key to open its door.",
            "fog" to "Fog: you only see what's near you.",
            "double-lines" to "Double lines must be traced twice.",
            "one-way" to "Arrowed lines go one way only.",
            "any-shape" to "Any-shape clues: the patch can be any rectangle.",
            "hidden-size" to "Hidden sizes: some clues show only a shape.",
            "stars" to "Stars: your path must pass through every star.",
            "blocked" to "Blocked cells can't be used.",
            "regions" to "Region boards: one queen per colour, and queens can't touch.",
            "restricted" to "Restricted squares can't hold a queen.",
            "pre-placed" to "Some queens are already placed.",
            "diagonals" to "Diagonals: both long diagonals need every digit too.",
            "odd" to "Odd numbers only.",
            "even" to "Even numbers only.",
            "desc" to "Count down from the top.",
            "moves" to "Limited moves.",
            "timer" to "Countdown timer.",
            "memory" to "Memorise the board before the numbers vanish.",
            "hidden" to "Hidden numbers: deduce the only trail.",
            "sequence" to "Sequences: remember the order.",
            "deep-logic" to "Deep logic: this picture needs more than line-by-line reasoning.",
        )
    }
}
