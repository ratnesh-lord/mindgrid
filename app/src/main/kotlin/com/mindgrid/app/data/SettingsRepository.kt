package com.mindgrid.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mindgrid.app.ui.theme.AccentTheme
import com.mindgrid.app.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

data class Settings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accent: AccentTheme = AccentTheme.AURORA,
    val sound: Boolean = true,
    val haptics: Boolean = true,
    val showTimer: Boolean = true,
    val highlightAttacks: Boolean = true,
    val colorBlind: Boolean = false,
    val autoNotesCleanup: Boolean = true,
    val tutorialsSeen: Set<String> = emptySet(),
    val announcedMechanics: Set<String> = emptySet(),
    val playerName: String = "",
    val freePlayCounter: Long = 0,
    /** Grid Gym Plus (one-time, cosmetic) as last confirmed by Google Play; cached for offline use. */
    val plusOwned: Boolean = false,
)

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(private val store: DataStore<Preferences>) {
    constructor(context: Context) : this(context.applicationContext.settingsStore)

    private object Keys {
        val theme = stringPreferencesKey("theme")
        val accent = stringPreferencesKey("accent")
        val sound = booleanPreferencesKey("sound")
        val haptics = booleanPreferencesKey("haptics")
        val timer = booleanPreferencesKey("timer")
        val attacks = booleanPreferencesKey("highlight_attacks")
        val colorBlind = booleanPreferencesKey("color_blind")
        val autoNotes = booleanPreferencesKey("auto_notes_cleanup")
        val tutorials = stringSetPreferencesKey("tutorials_seen")
        val mechanics = stringSetPreferencesKey("announced_mechanics")
        val name = stringPreferencesKey("player_name")
        val freePlay = longPreferencesKey("free_play_counter")
        val salt = longPreferencesKey("install_salt")
        val plus = booleanPreferencesKey("plus_owned")
    }

    val settings: Flow<Settings> = store.data.map { p ->
        Settings(
            themeMode = p[Keys.theme]?.let { v -> ThemeMode.entries.firstOrNull { it.name == v } } ?: ThemeMode.SYSTEM,
            accent = AccentTheme.fromName(p[Keys.accent]),
            sound = p[Keys.sound] ?: true,
            haptics = p[Keys.haptics] ?: true,
            showTimer = p[Keys.timer] ?: true,
            highlightAttacks = p[Keys.attacks] ?: true,
            colorBlind = p[Keys.colorBlind] ?: false,
            autoNotesCleanup = p[Keys.autoNotes] ?: true,
            tutorialsSeen = p[Keys.tutorials] ?: emptySet(),
            announcedMechanics = p[Keys.mechanics] ?: emptySet(),
            playerName = p[Keys.name] ?: "",
            freePlayCounter = p[Keys.freePlay] ?: 0L,
            plusOwned = p[Keys.plus] ?: false,
        )
    }

    suspend fun current(): Settings = settings.first()

    suspend fun setThemeMode(mode: ThemeMode) = store.edit { it[Keys.theme] = mode.name }
    suspend fun setAccent(accent: AccentTheme) = store.edit { it[Keys.accent] = accent.name }
    suspend fun setSound(on: Boolean) = store.edit { it[Keys.sound] = on }
    suspend fun setHaptics(on: Boolean) = store.edit { it[Keys.haptics] = on }
    suspend fun setShowTimer(on: Boolean) = store.edit { it[Keys.timer] = on }
    suspend fun setHighlightAttacks(on: Boolean) = store.edit { it[Keys.attacks] = on }
    suspend fun setColorBlind(on: Boolean) = store.edit { it[Keys.colorBlind] = on }
    suspend fun setPlayerName(name: String) = store.edit { it[Keys.name] = name.take(24) }
    suspend fun setPlusOwned(owned: Boolean) = store.edit { it[Keys.plus] = owned }

    suspend fun markTutorialSeen(modeId: String) = store.edit { it[Keys.tutorials] = (it[Keys.tutorials] ?: emptySet()) + modeId }

    /** Returns the mechanics in [mechanics] that were not announced before, and records them. */
    suspend fun announce(modeId: String, mechanics: List<String>): List<String> {
        val keys = mechanics.map { "$modeId:$it" }
        var fresh: List<String> = emptyList()
        store.edit { p ->
            val seen = p[Keys.mechanics] ?: emptySet()
            fresh = mechanics.filterIndexed { i, _ -> keys[i] !in seen }
            p[Keys.mechanics] = seen + keys
        }
        return fresh
    }

    /** A new nonce for free play: a per-install random salt plus a counter, so every free-play puzzle differs. */
    suspend fun nextFreePlayNonce(): Long {
        var value = 0L
        store.edit { p ->
            val salt = p[Keys.salt] ?: java.security.SecureRandom().nextLong().also { s -> p[Keys.salt] = s }
            val counter = (p[Keys.freePlay] ?: 0L) + 1
            p[Keys.freePlay] = counter
            value = com.mindgrid.engine.core.Seeds.combine(salt, counter)
        }
        return value
    }

    suspend fun resetAll() = store.edit { it.clear() }
}
