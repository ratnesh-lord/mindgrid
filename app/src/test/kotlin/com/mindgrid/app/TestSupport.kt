package com.mindgrid.app

import android.content.Context
import com.mindgrid.app.billing.NoStore
import com.mindgrid.app.billing.Store
import android.os.Looper
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.test.core.app.ApplicationProvider
import com.mindgrid.app.data.Settings
import com.mindgrid.app.data.db.MindGridDatabase
import com.mindgrid.app.ui.LocalContainer
import com.mindgrid.app.ui.LocalNavigator
import com.mindgrid.app.ui.LocalSettings
import com.mindgrid.app.ui.nav.Navigator
import com.mindgrid.app.ui.theme.AccentTheme
import com.mindgrid.app.ui.theme.MindGridTheme
import com.mindgrid.app.ui.theme.ThemeMode
import com.mindgrid.engine.catalog.GameCatalog
import kotlinx.coroutines.runBlocking
import org.junit.Assert.fail
import org.robolectric.Shadows.shadowOf

object TestEnv {
    fun context(): Context = ApplicationProvider.getApplicationContext()

    /** A fresh container backed by an in-memory database; tutorials are marked as seen. */
    fun container(store: Store = NoStore): AppContainer {
        val ctx = context()
        val c = AppContainer(ctx, MindGridDatabase.inMemory(ctx), storeFactory = { store })
        runBlocking {
            c.settings.resetAll()
            GameCatalog.modes.forEach { c.settings.markTutorialSeen(it.id) }
        }
        return c
    }

    /** Runs the main looper (where ViewModel coroutines resume) until [condition] holds. */
    fun idleUntil(timeoutMs: Long = 30_000, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            shadowOf(Looper.getMainLooper()).idle()
            if (System.currentTimeMillis() > end) fail("Timed out waiting for condition")
            Thread.sleep(15)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }
}

/** Hosts a screen with the same composition locals as the real app. */
@Composable
fun TestHost(container: AppContainer, dark: Boolean = false, accent: AccentTheme = AccentTheme.AURORA, content: @Composable () -> Unit) {
    val settings = Settings(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT, accent = accent, sound = false, haptics = false)
    MindGridTheme(settings.themeMode, settings.accent) {
        CompositionLocalProvider(
            LocalContainer provides container,
            LocalNavigator provides Navigator(),
            LocalSettings provides settings,
        ) {
            androidx.compose.material3.Surface(
                androidx.compose.ui.Modifier.fillMaxSize(),
                color = androidx.compose.material3.MaterialTheme.colorScheme.background,
            ) { content() }
        }
    }
}
