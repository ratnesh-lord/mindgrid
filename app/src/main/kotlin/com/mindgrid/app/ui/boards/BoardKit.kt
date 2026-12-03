package com.mindgrid.app.ui.boards

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.mindgrid.app.audio.Feedback
import com.mindgrid.app.data.Settings
import com.mindgrid.app.game.GameViewModel
import com.mindgrid.app.game.Toast
import com.mindgrid.app.ui.theme.LocalBoardPalette
import com.mindgrid.app.ui.theme.Poppins
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sign
import kotlinx.coroutines.delay

/** Everything a board needs to report moves and give feedback. */
/**
 * Like [delay], but the clock only runs while [running] returns true, so a memorise phase doesn't
 * run out behind the tutorial sheet or the pause screen.
 */
suspend fun pausableDelay(millis: Long, running: () -> Boolean) {
    var left = millis
    while (left > 0) {
        val step = minOf(100L, left)
        delay(step)
        if (running()) left -= step
    }
}

class BoardContext(
    val vm: GameViewModel,
    val settings: Settings,
    val toast: Toast?,
    val enabled: Boolean,
    private val play: (Feedback, Float) -> Unit,
) {
    fun feedback(event: Feedback, pitch: Float = 1f) = play(event, pitch)

    /** Cells highlighted by the latest hint. */
    val hintCells: Set<Int> get() = toast?.cells?.toSet() ?: emptySet()
}

/**
 * Set by the game screen. The board records what it draws into this layer, so Share can turn the board
 * into a picture.
 */
val LocalBoardRecorder = staticCompositionLocalOf<GraphicsLayer?> { null }

/** Draws as usual while also recording the drawing into [layer], if there is one. */
fun Modifier.recordInto(layer: GraphicsLayer?): Modifier =
    if (layer == null) {
        this
    } else {
        drawWithContent {
            layer.record { this@drawWithContent.drawContent() }
            drawLayer(layer)
        }
    }

/**
 * Lays out a board with the given cell aspect inside the available space, on a rounded card. [content]
 * receives the modifier sized to the board.
 */
@Composable
fun BoardFrame(
    cols: Float,
    rows: Float,
    modifier: Modifier = Modifier,
    padding: Dp = 12.dp,
    framed: Boolean = true,
    content: @Composable (Modifier) -> Unit,
) {
    val palette = LocalBoardPalette.current
    val recorder = LocalBoardRecorder.current
    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val density = LocalDensity.current
        val availW = with(density) { (maxWidth - padding * 2).toPx() }
        val availH = with(density) { (maxHeight - padding * 2).toPx() }
        val cell = minOf(availW / cols, availH / rows).coerceAtLeast(1f)
        val w = with(density) { (cell * cols).toDp() }
        val h = with(density) { (cell * rows).toDp() }
        val shape = RoundedCornerShape(18.dp)
        if (framed) {
            Box(
                Modifier.size(w + 12.dp, h + 12.dp)
                    .shadow(if (palette.dark) 0.dp else 10.dp, shape, ambientColor = Color(0x26000000), spotColor = Color(0x26000000))
                    .clip(shape)
                    .background(palette.board),
                contentAlignment = Alignment.Center,
            ) { content(Modifier.size(w, h).testTag("board").recordInto(recorder)) }
        } else {
            content(Modifier.size(w, h).testTag("board").recordInto(recorder))
        }
    }
}

/**
 * Drag over grid cells. Reports the first cell, then every newly entered cell (filling in cells skipped by a
 * fast swipe so paths stay connected), then the release. A small inset around each cell's border keeps
 * diagonal swipes from clipping corner cells.
 */
fun Modifier.cellDrag(
    key: Any?,
    cols: Int,
    rows: Int,
    diagonal: Boolean = false,
    inset: Float = 0.16f,
    onDown: (Int) -> Unit,
    onMove: (Int) -> Unit,
    onUp: () -> Unit,
): Modifier = pointerInput(key, cols, rows) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val cw = size.width.toFloat() / cols
        val ch = size.height.toFloat() / rows
        fun exact(p: Offset): Int? {
            val c = floor(p.x / cw).toInt()
            val r = floor(p.y / ch).toInt()
            return if (c in 0 until cols && r in 0 until rows) r * cols + c else null
        }
        fun inner(p: Offset): Int? {
            val cell = exact(p) ?: return null
            val fx = p.x / cw - floor(p.x / cw)
            val fy = p.y / ch - floor(p.y / ch)
            return if (fx in inset..(1 - inset) && fy in inset..(1 - inset)) cell else null
        }
        var last = exact(down.position)
        last?.let(onDown)
        down.consume()
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) {
                change.consume()
                break
            }
            val cell = inner(change.position)
            if (cell != null && cell != last) {
                val from = last
                if (from == null) onMove(cell) else for (c in interpolate(from, cell, cols, diagonal)) onMove(c)
                last = cell
            }
            change.consume()
        }
        onUp()
    }
}

/** Cells from [from] (exclusive) to [to] (inclusive) along a straight line, 4- or 8-connected. */
fun interpolate(from: Int, to: Int, cols: Int, diagonal: Boolean): List<Int> {
    var r = from / cols
    var c = from % cols
    val tr = to / cols
    val tc = to % cols
    val out = ArrayList<Int>()
    var guard = 0
    while ((r != tr || c != tc) && guard++ < 64) {
        val dr = tr - r
        val dc = tc - c
        if (diagonal) {
            r += sign(dr.toFloat()).toInt()
            c += sign(dc.toFloat()).toInt()
        } else if (abs(dr) >= abs(dc)) {
            r += sign(dr.toFloat()).toInt()
        } else {
            c += sign(dc.toFloat()).toInt()
        }
        out += r * cols + c
    }
    return out
}

/** Caches measured text for canvas drawing (numbers on cells are re-drawn every frame during drags). */
class TextCache(private val measurer: TextMeasurer) {
    private val map = HashMap<String, TextLayoutResult>()

    fun layout(text: String, size: TextUnit, weight: FontWeight = FontWeight.SemiBold): TextLayoutResult =
        map.getOrPut("$text|${size.value}|${weight.weight}") {
            measurer.measure(text, TextStyle(fontFamily = Poppins, fontSize = size, fontWeight = weight, fontFeatureSettings = "tnum"))
        }
}

@Composable
fun rememberTextCache(): TextCache {
    val measurer = rememberTextMeasurer(cacheSize = 32)
    return remember(measurer) { TextCache(measurer) }
}

fun DrawScope.drawTextCentered(cache: TextCache, text: String, center: Offset, sizePx: Float, color: Color, weight: FontWeight = FontWeight.SemiBold) {
    val layout = cache.layout(text, sizePx.toSp(), weight)
    drawText(layout, color = color, topLeft = Offset(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f))
}

/** Centre of a grid cell. */
fun cellCenter(cell: Int, cols: Int, cw: Float, ch: Float = cw) = Offset((cell % cols) * cw + cw / 2f, (cell / cols) * ch + ch / 2f)
