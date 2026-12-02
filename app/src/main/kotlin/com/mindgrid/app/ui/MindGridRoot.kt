package com.mindgrid.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mindgrid.app.AppContainer
import com.mindgrid.app.data.Settings
import com.mindgrid.app.ui.theme.AccentTheme
import com.mindgrid.app.ui.nav.Navigator
import com.mindgrid.app.ui.nav.Screen
import com.mindgrid.app.ui.screens.AchievementsScreen
import com.mindgrid.app.ui.screens.DailyScreen
import com.mindgrid.app.ui.screens.GameScreen
import com.mindgrid.app.ui.screens.HomeScreen
import com.mindgrid.app.ui.screens.LibraryScreen
import com.mindgrid.app.ui.screens.ModeScreen
import com.mindgrid.app.ui.screens.SettingsScreen
import com.mindgrid.app.ui.screens.SplashScreen
import com.mindgrid.app.ui.screens.StatsScreen
import com.mindgrid.app.ui.theme.MindGridTheme

val LocalContainer = staticCompositionLocalOf<AppContainer> { error("No AppContainer") }
val LocalNavigator = staticCompositionLocalOf<Navigator> { error("No Navigator") }
val LocalSettings = staticCompositionLocalOf { Settings() }

@Composable
fun MindGridRoot(container: AppContainer) {
    val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = Settings())
    // A Plus-only theme falls back to the default if Plus is no longer owned (for example after a refund).
    val accent = if (settings.accent.plusOnly && !settings.plusOwned) AccentTheme.AURORA else settings.accent
    MindGridTheme(settings.themeMode, accent) {
        val navigator: Navigator = viewModel()
        BackHandler(enabled = navigator.stack.size > 1) { navigator.pop() }
        CompositionLocalProvider(
            LocalContainer provides container,
            LocalNavigator provides navigator,
            LocalSettings provides settings,
        ) {
            // Surface sets the default content colour (onBackground), so plain Text is readable in dark mode.
            // testTagsAsResourceId exposes test tags to UI Automator, which the emulator smoke test uses.
            Surface(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }, color = MaterialTheme.colorScheme.background) {
                // Side insets (the navigation bar in landscape, display cutouts) apply to every screen. Each
                // screen handles the top and bottom insets itself so its content can scroll under the bars.
                Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
                    AnimatedContent(
                        targetState = navigator.current,
                        contentKey = { it.id },
                        transitionSpec = {
                            val forward = targetState.id > initialState.id
                            val duration = 320
                            if (initialState.screen == Screen.Splash) {
                                fadeIn(tween(450)) togetherWith fadeOut(tween(300))
                            } else if (forward) {
                                (slideInHorizontally(tween(duration)) { it / 4 } + fadeIn(tween(duration))) togetherWith
                                    (slideOutHorizontally(tween(duration)) { -it / 8 } + fadeOut(tween(duration / 2)))
                            } else {
                                (slideInHorizontally(tween(duration)) { -it / 8 } + fadeIn(tween(duration))) togetherWith
                                    (slideOutHorizontally(tween(duration)) { it / 4 } + fadeOut(tween(duration / 2)))
                            }
                        },
                        label = "screens",
                    ) { entry ->
                        CompositionLocalProvider(LocalViewModelStoreOwner provides entry) {
                            ScreenContent(entry.screen)
                        }
                    }
                }
            }
        }
    }
}

/** One screen. Menus and lists keep a readable width on tablets and in landscape; games use the full width. */
@Composable
private fun ScreenContent(screen: Screen) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(if (screen is Screen.Game) Modifier.fillMaxSize() else Modifier.widthIn(max = 720.dp).fillMaxSize()) {
            when (screen) {
                Screen.Splash -> SplashScreen()
                Screen.Home -> HomeScreen()
                Screen.Library -> LibraryScreen()
                is Screen.Mode -> ModeScreen(screen.modeId)
                is Screen.Game -> GameScreen(screen.request)
                Screen.Stats -> StatsScreen()
                Screen.Achievements -> AchievementsScreen()
                Screen.Daily -> DailyScreen()
                Screen.Settings -> SettingsScreen()
            }
        }
    }
}
