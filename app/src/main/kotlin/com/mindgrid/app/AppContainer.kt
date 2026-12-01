package com.mindgrid.app

import android.content.Context
import com.mindgrid.app.audio.FeedbackPlayer
import com.mindgrid.app.audio.SoundFx
import com.mindgrid.app.data.ProgressRepository
import com.mindgrid.app.data.SettingsRepository
import com.mindgrid.app.data.db.MindGridDatabase
import com.mindgrid.app.game.Prefetcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers

/** Manual dependency injection: one instance per process. */
class AppContainer(context: Context, database: MindGridDatabase = MindGridDatabase.create(context)) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val progress = ProgressRepository(database)
    val settings = SettingsRepository(context)
    val sound = SoundFx(context.applicationContext)
    val feedback = FeedbackPlayer(context.applicationContext, sound)
    val prefetcher = Prefetcher(appScope)
}
