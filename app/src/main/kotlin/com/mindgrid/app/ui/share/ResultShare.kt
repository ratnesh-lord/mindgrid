package com.mindgrid.app.ui.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.core.content.FileProvider
import com.mindgrid.app.game.FinishInfo
import com.mindgrid.app.ui.components.formatTime
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Share from the results card: a picture of the board with the result and the puzzle code, plus the same
 * as text so the code can be copied. If the picture can't be made, the text is shared on its own.
 */
object ResultShare {
    private const val TAG = "MindGrid"
    private const val FOLDER = "shared"

    suspend fun share(context: Context, board: GraphicsLayer, card: ShareCard, colors: ShareColors, text: String) {
        val picture = makePicture(context, board, card, colors)
        val send = Intent(Intent.ACTION_SEND).apply {
            putExtra(Intent.EXTRA_TEXT, text)
            if (picture != null) {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, picture)
                // Lets the share sheet show a preview and the chosen app read the picture.
                clipData = ClipData.newUri(context.contentResolver, "Grid Gym result", picture)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else {
                type = "text/plain"
            }
        }
        context.startActivity(Intent.createChooser(send, "Share result"))
    }

    private suspend fun makePicture(context: Context, board: GraphicsLayer, card: ShareCard, colors: ShareColors): Uri? {
        val started = SystemClock.elapsedRealtime()
        return try {
            // Normally takes a few milliseconds; never keep the player waiting on it.
            val shot = (withTimeoutOrNull(5_000) { board.toImageBitmap() } ?: error("the board picture timed out")).asAndroidBitmap()
            withContext(Dispatchers.Default) {
                // Hardware bitmaps can't be drawn into a software canvas.
                val readable = (if (shot.config == Bitmap.Config.HARDWARE) shot.copy(Bitmap.Config.ARGB_8888, false) else shot)
                    ?: error("could not read the board picture")
                require(readable.width > 0 && readable.height > 0) { "the board has not been drawn" }
                val image = ShareCardRenderer.render(context, card, colors, readable, context.resources.displayMetrics.density)
                val file = save(context, image, card.code)
                Log.i(TAG, "share: picture ${image.width}x${image.height}, ${file.length() / 1024} KB in ${SystemClock.elapsedRealtime() - started} ms")
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "share: no picture (${e.javaClass.simpleName}: ${e.message}), sharing the text only", e)
            null
        }
    }

    private fun save(context: Context, image: Bitmap, code: String): File {
        val dir = File(context.cacheDir, FOLDER).apply { mkdirs() }
        // A picture is only needed until the chosen app has read it, so clear out old ones.
        val dayAgo = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        dir.listFiles()?.filter { it.lastModified() < dayAgo }?.forEach { it.delete() }
        val file = File(dir, "grid-gym-" + code.filter { it.isLetterOrDigit() || it == '-' } + ".png")
        FileOutputStream(file).use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return file
    }
}

/** The picture's wording for a finished game. */
fun resultCard(mode: String, subtitle: String, info: FinishInfo): ShareCard = ShareCard(
    mode = mode,
    subtitle = subtitle,
    solved = info.solved,
    stars = info.stars.coerceIn(0, 3),
    headline = if (info.solved) "Solved in ${formatTime(info.timeMs)}" else info.reason ?: "Not this time",
    stats = buildList {
        if (!info.solved) add(formatTime(info.timeMs))
        add(plural(info.moves, "move"))
        add(plural(info.hints, "hint"))
        add(plural(info.mistakes, "mistake"))
    }.joinToString("  ·  "),
    code = info.shareCode,
)

/** The message sent with the picture (or on its own, if the picture can't be made). */
fun shareText(mode: String, subtitle: String, info: FinishInfo): String = buildString {
    if (info.solved) {
        val stars = info.stars.coerceIn(0, 3)
        append("I solved this $mode puzzle in ${formatTime(info.timeMs)} on Grid Gym ")
        append("★".repeat(stars)).append("☆".repeat(3 - stars))
    } else {
        append("This $mode puzzle beat me on Grid Gym. Can you solve it?")
    }
    if (subtitle.isNotBlank()) append('\n').append(subtitle)
    append("\nPlay it with code ").append(info.shareCode)
}

private fun plural(n: Int, word: String) = "$n $word" + if (n == 1) "" else "s"
