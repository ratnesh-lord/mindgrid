package com.mindgrid.app.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mindgrid.app.AppContainer
import com.mindgrid.app.data.Settings
import com.mindgrid.app.data.StatsSummary
import com.mindgrid.app.data.Xp
import com.mindgrid.app.data.db.ModeProgressEntity
import com.mindgrid.app.data.db.SavedGameEntity
import com.mindgrid.app.ui.theme.AccentTheme
import com.mindgrid.app.ui.theme.ThemeMode
import com.mindgrid.engine.catalog.GameCatalog
import com.mindgrid.engine.catalog.GameMode
import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.Progression
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ModeCard(val mode: GameMode, val careerLevel: Int, val tier: Difficulty, val tierProgress: Float, val solved: Int)

data class HomeUi(
    val stats: StatsSummary = StatsSummary(),
    val level: Int = 1,
    val levelProgress: Float = 0f,
    val title: String = Xp.title(1),
    val continueGame: SavedGameEntity? = null,
    val featured: List<GameMode> = emptyList(),
    val featuredDone: Set<String> = emptySet(),
    val today: Long = 0,
    val recommended: GameMode? = null,
    val playerName: String = "",
    val loaded: Boolean = false,
)

class HomeViewModel(container: AppContainer) : ViewModel() {
    private val today = container.progress.todayEpoch()
    val ui: StateFlow<HomeUi> = combine(
        container.progress.stats,
        container.progress.saves,
        container.progress.solvedChallenges,
        container.settings.settings,
    ) { stats, saves, solved, settings ->
        val featured = GameCatalog.featuredDaily(today)
        val leastPlayed = GameCatalog.modes.minByOrNull { stats.perMode[it.id]?.played ?: 0 }
        HomeUi(
            stats = stats,
            level = Xp.levelFor(stats.totalXp),
            levelProgress = Xp.levelProgress(stats.totalXp),
            title = Xp.title(Xp.levelFor(stats.totalXp)),
            continueGame = saves.firstOrNull { !it.slot.startsWith("daily") || it.challengeKey?.startsWith("daily:$today") == true },
            featured = featured,
            featuredDone = featured.filter { "daily:$today:${it.id}" in solved }.map { it.id }.toSet(),
            today = today,
            recommended = leastPlayed,
            playerName = settings.playerName,
            loaded = true,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeUi())
}

class LibraryViewModel(container: AppContainer) : ViewModel() {
    val cards: StateFlow<List<ModeCard>> = combine(container.progress.progress, container.progress.stats) { progress, stats ->
        GameCatalog.modes.map { mode -> card(mode, progress[mode.id], stats) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), GameCatalog.modes.map { ModeCard(it, 1, Difficulty.BEGINNER, 0f, 0) })

    companion object {
        fun card(mode: GameMode, p: ModeProgressEntity?, stats: StatsSummary): ModeCard {
            val level = p?.careerLevel ?: 1
            return ModeCard(mode, level, Progression.tierFor(level), Progression.progressInTier(level).toFloat(), stats.perMode[mode.id]?.solved ?: 0)
        }
    }
}

data class ModeUi(
    val card: ModeCard,
    val stats: com.mindgrid.app.data.ModeStats?,
    val hasSave: Boolean,
    val saveCompletion: Float,
)

class ModeViewModel(container: AppContainer, modeId: String) : ViewModel() {
    private val mode = GameCatalog.mode(modeId)
    val ui: StateFlow<ModeUi> = combine(container.progress.progress, container.progress.stats, container.progress.saves) { progress, stats, saves ->
        val save = saves.firstOrNull { it.slot == "career:$modeId" }
        ModeUi(LibraryViewModel.card(mode, progress[modeId], stats), stats.perMode[modeId], save != null, save?.completion ?: 0f)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ModeUi(ModeCard(mode, 1, Difficulty.BEGINNER, 0f, 0), null, false, 0f))
}

class StatsViewModel(container: AppContainer) : ViewModel() {
    val stats: StateFlow<StatsSummary> = container.progress.stats.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StatsSummary())
    val unlocked: StateFlow<Map<String, Long>> = container.progress.achievements.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())
}

data class DailyUi(
    val today: Long = 0,
    val week: Long = 0,
    val featured: List<GameMode> = emptyList(),
    val solved: Set<String> = emptySet(),
    val streak: Int = 0,
    val weekly: List<com.mindgrid.engine.core.LevelSpec> = emptyList(),
)

class DailyViewModel(container: AppContainer) : ViewModel() {
    private val today = container.progress.todayEpoch()
    val ui: StateFlow<DailyUi> = combine(container.progress.solvedChallenges, container.progress.stats) { solved, stats ->
        val week = GameCatalog.weekIndex(today)
        DailyUi(today, week, GameCatalog.featuredDaily(today), solved, stats.currentStreak, GameCatalog.weeklySpecs(week))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DailyUi(today = today))
}

class SettingsViewModel(private val container: AppContainer) : ViewModel() {
    val settings: StateFlow<Settings> = container.settings.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Settings())
    val level: StateFlow<Int> = container.progress.stats.map { Xp.levelFor(it.totalXp) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 1)

    fun setTheme(mode: ThemeMode) = viewModelScope.launch { container.settings.setThemeMode(mode) }
    fun setAccent(accent: AccentTheme) = viewModelScope.launch { container.settings.setAccent(accent) }
    fun setSound(on: Boolean) = viewModelScope.launch { container.settings.setSound(on) }
    fun setHaptics(on: Boolean) = viewModelScope.launch { container.settings.setHaptics(on) }
    fun setTimer(on: Boolean) = viewModelScope.launch { container.settings.setShowTimer(on) }
    fun setAttacks(on: Boolean) = viewModelScope.launch { container.settings.setHighlightAttacks(on) }
    fun setColorBlind(on: Boolean) = viewModelScope.launch { container.settings.setColorBlind(on) }
    fun setName(name: String) = viewModelScope.launch { container.settings.setPlayerName(name) }
    fun resetProgress() = viewModelScope.launch {
        container.progress.resetAll()
        container.settings.resetAll()
    }
}
