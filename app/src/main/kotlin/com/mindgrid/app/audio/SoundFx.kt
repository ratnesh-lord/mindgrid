package com.mindgrid.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

enum class Sfx { TAP, STEP, CONNECT, ERROR, PLACE, WIN, HINT, UNDO }

/**
 * Small synthesised sound effects. The waveforms are generated at first launch and written as WAV files to
 * the cache, then played through SoundPool, so the APK ships no audio assets.
 */
class SoundFx(private val context: Context) {
    private val pool: SoundPool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()
    private val ids = java.util.concurrent.ConcurrentHashMap<Sfx, Int>()
    @Volatile private var loaded = false

    fun load() {
        if (loaded) return
        loaded = true
        Thread {
            for (sfx in Sfx.entries) {
                try {
                    val file = File(context.cacheDir, "sfx_v1_${sfx.name.lowercase()}.wav")
                    if (!file.exists()) writeWav(file, synth(sfx))
                    ids[sfx] = pool.load(file.absolutePath, 1)
                } catch (_: Exception) {
                    // Sound is optional; failures are silent.
                }
            }
        }.start()
    }

    /** Plays [sfx]; [pitch] 0.5..2.0 shifts it (used to climb in pitch along a path). */
    fun play(sfx: Sfx, volume: Float = 0.6f, pitch: Float = 1f) {
        val id = ids[sfx] ?: return
        pool.play(id, volume, volume, 1, 0, pitch.coerceIn(0.5f, 2f))
    }

    fun release() = pool.release()

    private fun synth(sfx: Sfx): ShortArray {
        val rate = SAMPLE_RATE
        fun tone(notes: List<Pair<Double, Double>>, decay: Double, gain: Double, harmonics: Double = 0.25): ShortArray {
            val total = notes.sumOf { it.second }
            val out = ShortArray((total * rate).toInt())
            var offset = 0
            for ((freq, dur) in notes) {
                val n = (dur * rate).toInt()
                for (i in 0 until n) {
                    val t = i.toDouble() / rate
                    val env = exp(-t * decay) * minOf(1.0, i / (0.004 * rate))
                    val v = sin(2 * PI * freq * t) + harmonics * sin(4 * PI * freq * t)
                    if (offset + i < out.size) out[offset + i] = (v * env * gain * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
                }
                offset += n
            }
            return out
        }
        return when (sfx) {
            Sfx.TAP -> tone(listOf(880.0 to 0.05), 70.0, 0.35)
            Sfx.STEP -> tone(listOf(660.0 to 0.045), 80.0, 0.28, 0.1)
            Sfx.CONNECT -> tone(listOf(1046.5 to 0.07, 1318.5 to 0.12), 18.0, 0.32)
            Sfx.ERROR -> tone(listOf(196.0 to 0.11), 22.0, 0.35, 0.6)
            Sfx.PLACE -> tone(listOf(523.25 to 0.08), 40.0, 0.35)
            Sfx.WIN -> tone(listOf(523.25 to 0.09, 659.25 to 0.09, 783.99 to 0.09, 1046.5 to 0.32), 6.0, 0.3)
            Sfx.HINT -> tone(listOf(987.77 to 0.08, 1318.5 to 0.16), 14.0, 0.26)
            Sfx.UNDO -> tone(listOf(440.0 to 0.06), 50.0, 0.25)
        }
    }

    private fun writeWav(file: File, samples: ShortArray) {
        val dataSize = samples.size * 2
        val buffer = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray()).putInt(36 + dataSize).put("WAVE".toByteArray())
        buffer.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(SAMPLE_RATE).putInt(SAMPLE_RATE * 2).putShort(2).putShort(16)
        buffer.put("data".toByteArray()).putInt(dataSize)
        for (s in samples) buffer.putShort(s)
        FileOutputStream(file).use { it.write(buffer.array()) }
    }

    companion object {
        const val SAMPLE_RATE = 44_100
    }
}
