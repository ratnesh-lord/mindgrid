package com.mindgrid.app.ui.nav

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewModelScope
import com.mindgrid.app.game.PlayRequest
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Splash : Screen
    data object Home : Screen
    data object Library : Screen
    data class Mode(val modeId: String) : Screen
    data class Game(val request: PlayRequest) : Screen
    data object Stats : Screen
    data object Achievements : Screen
    data object Daily : Screen
    data object Settings : Screen
}

/** A back-stack entry owns the ViewModels of its screen; they are cleared when the entry leaves the stack. */
class BackStackEntry(val screen: Screen, val id: Long) : ViewModelStoreOwner {
    override val viewModelStore: ViewModelStore = ViewModelStore()
}

/** Minimal navigator kept in an Activity-scoped ViewModel so the back stack survives configuration changes. */
class Navigator : ViewModel() {
    private var nextId = 0L
    var stack: List<BackStackEntry> by mutableStateOf(listOf(entry(Screen.Splash)))
        private set

    private fun entry(screen: Screen) = BackStackEntry(screen, nextId++)

    val current: BackStackEntry get() = stack.last()

    fun push(screen: Screen) {
        stack = stack + entry(screen)
    }

    /** Replaces the top screen (e.g. "Next level" replaces the finished game). */
    fun replace(screen: Screen) {
        val old = stack.last()
        stack = stack.dropLast(1) + entry(screen)
        dispose(old)
    }

    fun pop(): Boolean {
        if (stack.size <= 1) return false
        val old = stack.last()
        stack = stack.dropLast(1)
        dispose(old)
        return true
    }

    fun resetTo(screen: Screen) {
        val old = stack
        stack = listOf(entry(screen))
        old.forEach { dispose(it) }
    }

    /** ViewModels are cleared after the exit animation, while the old screen may still be drawn. */
    private fun dispose(entry: BackStackEntry) {
        viewModelScope.launch {
            delay(800)
            entry.viewModelStore.clear()
        }
    }

    override fun onCleared() {
        stack.forEach { it.viewModelStore.clear() }
    }
}
