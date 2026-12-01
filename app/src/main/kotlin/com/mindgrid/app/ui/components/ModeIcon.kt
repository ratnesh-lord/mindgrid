package com.mindgrid.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mindgrid.app.ui.theme.pieceColor

/** Small hand-drawn glyph for each game mode, on a tinted rounded tile. */
@Composable
fun ModeIcon(modeId: String, tint: Color, size: Dp = 48.dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(tint.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size).padding(size * 0.2f)) { drawGlyph(modeId, tint) }
    }
}

private fun DrawScope.drawGlyph(modeId: String, tint: Color) {
    val w = size.width
    val h = size.height
    val s = w / 12f
    val stroke = Stroke(width = s * 1.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun p(x: Float, y: Float) = Offset(x * w, y * h)
    fun poly(pts: List<Offset>, color: Color = tint, close: Boolean = false) {
        val path = Path()
        path.moveTo(pts[0].x, pts[0].y)
        for (i in 1 until pts.size) path.lineTo(pts[i].x, pts[i].y)
        if (close) path.close()
        drawPath(path, color, style = stroke)
    }
    when (modeId) {
        "dot_connect" -> {
            poly(listOf(p(0.15f, 0.2f), p(0.15f, 0.8f), p(0.85f, 0.8f)), color = pieceColor(0))
            poly(listOf(p(0.45f, 0.2f), p(0.85f, 0.2f), p(0.85f, 0.5f)), color = pieceColor(1))
            drawCircle(pieceColor(0), s * 1.6f, p(0.15f, 0.2f)); drawCircle(pieceColor(0), s * 1.6f, p(0.85f, 0.8f))
            drawCircle(pieceColor(1), s * 1.6f, p(0.45f, 0.2f)); drawCircle(pieceColor(1), s * 1.6f, p(0.85f, 0.5f))
        }
        "zip" -> {
            poly(listOf(p(0.15f, 0.15f), p(0.85f, 0.15f), p(0.85f, 0.5f), p(0.15f, 0.5f), p(0.15f, 0.85f), p(0.85f, 0.85f)))
            drawCircle(tint, s * 1.8f, p(0.15f, 0.15f)); drawCircle(tint, s * 1.8f, p(0.85f, 0.85f))
        }
        "number_trail" -> {
            poly(listOf(p(0.15f, 0.85f), p(0.5f, 0.5f), p(0.85f, 0.85f), p(0.85f, 0.15f)))
            for (pt in listOf(p(0.15f, 0.85f), p(0.5f, 0.5f), p(0.85f, 0.85f), p(0.85f, 0.15f))) drawCircle(tint, s * 1.5f, pt)
        }
        "one_line" -> poly(listOf(p(0.5f, 0.08f), p(0.92f, 0.4f), p(0.75f, 0.92f), p(0.25f, 0.92f), p(0.08f, 0.4f), p(0.5f, 0.08f), p(0.75f, 0.92f)), close = false)
        "maze" -> {
            poly(listOf(p(0.1f, 0.1f), p(0.9f, 0.1f), p(0.9f, 0.9f), p(0.35f, 0.9f)))
            poly(listOf(p(0.1f, 0.3f), p(0.1f, 0.9f)))
            poly(listOf(p(0.3f, 0.3f), p(0.7f, 0.3f), p(0.7f, 0.7f)))
            poly(listOf(p(0.3f, 0.5f), p(0.3f, 0.7f), p(0.5f, 0.7f)))
        }
        "mini_sudoku", "classic_sudoku" -> {
            val n = if (modeId == "mini_sudoku") 2 else 3
            for (i in 0..n) {
                val t = i / n.toFloat()
                drawLine(tint, p(t, 0f), p(t, 1f), strokeWidth = s * if (i == 0 || i == n) 1.4f else 0.8f)
                drawLine(tint, p(0f, t), p(1f, t), strokeWidth = s * if (i == 0 || i == n) 1.4f else 0.8f)
            }
            drawCircle(tint, s * 1.4f, p(0.5f / n, 0.5f / n))
        }
        "number_path" -> {
            drawLine(tint, p(0.5f, 0.15f), p(0.5f, 0.85f), strokeWidth = s * 1.6f, cap = StrokeCap.Round)
            drawLine(tint, p(0.15f, 0.5f), p(0.85f, 0.5f), strokeWidth = s * 1.6f, cap = StrokeCap.Round)
        }
        "game_2048" -> {
            val c = CornerRadius(s * 2, s * 2)
            drawRoundRect(tint, Offset(0f, 0f), Size(w * 0.45f, h * 0.45f), c)
            drawRoundRect(tint.copy(alpha = 0.6f), Offset(w * 0.55f, 0f), Size(w * 0.45f, h * 0.45f), c)
            drawRoundRect(tint.copy(alpha = 0.6f), Offset(0f, h * 0.55f), Size(w * 0.45f, h * 0.45f), c)
            drawRoundRect(tint.copy(alpha = 0.3f), Offset(w * 0.55f, h * 0.55f), Size(w * 0.45f, h * 0.45f), c)
        }
        "patches" -> {
            val c = CornerRadius(s * 1.2f, s * 1.2f)
            drawRoundRect(tint, Offset(0f, 0f), Size(w * 0.6f, h * 0.38f), c, style = stroke)
            drawRoundRect(tint, Offset(w * 0.7f, 0f), Size(w * 0.3f, h * 1f), c, style = stroke)
            drawRoundRect(tint, Offset(0f, h * 0.5f), Size(w * 0.6f, h * 0.5f), c, style = stroke)
        }
        "n_queens" -> drawCrown(tint, Offset(0f, h * 0.1f), Size(w, h * 0.8f))
        "light_up" -> {
            drawCircle(tint, w * 0.28f, p(0.5f, 0.42f))
            drawRoundRect(tint, Offset(w * 0.36f, h * 0.72f), Size(w * 0.28f, h * 0.18f), CornerRadius(s, s))
        }
        "nonogram" -> {
            val cells = listOf(1, 3, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 17, 18, 19, 23)
            val cs = w / 5f
            for (i in cells) drawRect(tint, Offset((i % 5) * cs + cs * 0.1f, (i / 5) * cs + cs * 0.1f), Size(cs * 0.8f, cs * 0.8f))
        }
        "memory_grid" -> {
            val cs = w / 3f
            for (i in 0 until 9) {
                val lit = i in listOf(0, 4, 5, 7)
                drawRoundRect(if (lit) tint else tint.copy(alpha = 0.25f), Offset((i % 3) * cs + cs * 0.1f, (i / 3) * cs + cs * 0.1f), Size(cs * 0.8f, cs * 0.8f), CornerRadius(s, s))
            }
        }
        "pattern_logic" -> {
            drawCircle(tint, w * 0.18f, p(0.25f, 0.25f))
            drawRect(tint.copy(alpha = 0.6f), Offset(w * 0.58f, h * 0.08f), Size(w * 0.34f, h * 0.34f))
            poly(listOf(p(0.25f, 0.6f), p(0.42f, 0.9f), p(0.08f, 0.9f)), close = true)
            drawCircle(tint.copy(alpha = 0.4f), w * 0.18f, p(0.75f, 0.75f), style = stroke)
        }
        "color_sort" -> {
            val tw = w * 0.24f
            for ((k, x) in listOf(0f, 0.38f, 0.76f).withIndex()) {
                drawRoundRect(tint, Offset(w * x, 0f), Size(tw, h), CornerRadius(s * 1.5f, s * 1.5f), style = Stroke(s))
                for (b in 0 until 3 - k) drawRoundRect(pieceColor(k + b), Offset(w * x + s, h - (b + 1) * h * 0.28f), Size(tw - 2 * s, h * 0.24f), CornerRadius(s, s))
            }
        }
        else -> drawCircle(tint, w * 0.3f)
    }
}

/** Five-point crown used for queens. */
fun DrawScope.drawCrown(color: Color, topLeft: Offset, size: Size) {
    val x = topLeft.x
    val y = topLeft.y
    val w = size.width
    val h = size.height
    val path = Path().apply {
        moveTo(x + w * 0.1f, y + h * 0.85f)
        lineTo(x + w * 0.05f, y + h * 0.25f)
        lineTo(x + w * 0.3f, y + h * 0.5f)
        lineTo(x + w * 0.5f, y + h * 0.1f)
        lineTo(x + w * 0.7f, y + h * 0.5f)
        lineTo(x + w * 0.95f, y + h * 0.25f)
        lineTo(x + w * 0.9f, y + h * 0.85f)
        close()
    }
    drawPath(path, color)
    drawRoundRect(color, Offset(x + w * 0.1f, y + h * 0.88f), Size(w * 0.8f, h * 0.12f), CornerRadius(h * 0.05f, h * 0.05f))
}
