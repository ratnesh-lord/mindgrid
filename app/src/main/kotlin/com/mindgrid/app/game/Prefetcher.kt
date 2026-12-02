package com.mindgrid.app.game

import com.mindgrid.engine.catalog.GameCatalog
import com.mindgrid.engine.catalog.GeneratedPuzzle
import com.mindgrid.engine.core.LevelSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import android.os.SystemClock
import android.util.Log

/** Logcat tag for generation timings (read by the emulator smoke test). */
const val LOG_TAG = "MindGrid"

/** Generates the next level in the background so "Next level" is instant. */
class Prefetcher(private val scope: CoroutineScope) {
    private val cache = LinkedHashMap<String, Deferred<GeneratedPuzzle>>()

    private fun key(spec: LevelSpec) = "${spec.modeId}|${spec.difficulty}|${spec.seed}|${spec.variant}|${spec.progress}"

    fun prefetch(spec: LevelSpec, avoid: Set<String>) {
        synchronized(cache) {
            if (cache.containsKey(key(spec))) return
            cache[key(spec)] = scope.async(Dispatchers.Default) {
                val started = SystemClock.elapsedRealtime()
                GameCatalog.generate(spec, avoid).also {
                    Log.i(LOG_TAG, "prefetch mode=${spec.modeId} tier=${spec.difficulty.name} ms=${SystemClock.elapsedRealtime() - started}")
                }
            }
            while (cache.size > 6) cache.remove(cache.keys.first())?.cancel()
        }
    }

    /** The prefetched puzzle for [spec] (waiting if it is still being generated), or null. */
    suspend fun take(spec: LevelSpec, avoid: Set<String>): GeneratedPuzzle? {
        val deferred = synchronized(cache) { cache.remove(key(spec)) } ?: return null
        val result = runCatching { deferred.await() }.getOrNull() ?: return null
        return if (result.info.fingerprint in avoid) null else result
    }
}
