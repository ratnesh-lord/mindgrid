package com.mindgrid.app.ui.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.CornerPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import com.mindgrid.app.R
import com.mindgrid.app.ui.theme.LocalBoardPalette
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** What the share picture says about a finished game. */
data class ShareCard(
    val mode: String,
    val subtitle: String,
    val solved: Boolean,
    val stars: Int,
    val headline: String,
    val stats: String,
    val code: String,
)

/** Colours of the share picture, taken from the theme the player is using. */
data class ShareColors(
    val background: Int,
    val text: Int,
    val muted: Int,
    val codeBackground: Int,
    val codeText: Int,
    val board: Int,
    val starOff: Int,
    val dark: Boolean,
)

@Composable
fun shareColors(): ShareColors {
    val scheme = MaterialTheme.colorScheme
    val palette = LocalBoardPalette.current
    return ShareColors(
        background = scheme.background.toArgb(),
        text = scheme.onBackground.toArgb(),
        muted = scheme.onSurfaceVariant.toArgb(),
        codeBackground = scheme.primaryContainer.toArgb(),
        codeText = scheme.onPrimaryContainer.toArgb(),
        board = palette.board.toArgb(),
        starOff = scheme.surfaceVariant.toArgb(),
        dark = palette.dark,
    )
}

/**
 * Draws the picture that Share sends: the app's name, the game and level, the board as the player left it,
 * the result and the puzzle code, in the player's theme colours. Always 1080 pixels wide; the height
 * follows the board's shape.
 */
object ShareCardRenderer {
    const val WIDTH = 1080
    private const val PAD = 72f
    private const val MAX_BOARD_HEIGHT = 1240f
    private const val STAR_GOLD = 0xFFF5B82E.toInt()

    /**
     * [board] is the board as drawn on screen at [density] pixels per dp, so the card around it keeps the
     * on-screen proportions.
     */
    fun render(context: Context, card: ShareCard, colors: ShareColors, board: Bitmap, density: Float): Bitmap {
        val fonts = Fonts(context)
        val ops = mutableListOf<(Canvas) -> Unit>()
        fun draw(op: (Canvas) -> Unit) {
            ops.add(op)
        }
        val contentWidth = WIDTH - 2 * PAD

        /** One centred line, shrunk (and as a last resort shortened) to fit. Returns the y below it. */
        fun line(text: String, paint: TextPaint, top: Float): Float {
            fit(paint, text, contentWidth)
            val shown = TextUtils.ellipsize(text, paint, contentWidth, TextUtils.TruncateAt.END).toString()
            val fm = paint.fontMetrics
            draw { it.drawText(shown, WIDTH / 2f, top - fm.ascent, paint) }
            return top + fm.descent - fm.ascent
        }

        var y = PAD

        // The app's icon and name.
        val brand = textPaint(fonts.bold, 34f, colors.text).apply {
            letterSpacing = 0.16f
            textAlign = Paint.Align.LEFT
        }
        val brandText = "GRID GYM"
        val logo = 64f
        val brandLeft = (WIDTH - (logo + 20f + brand.measureText(brandText))) / 2f
        val brandTop = y
        draw { canvas ->
            drawLogo(canvas, brandLeft, brandTop, logo)
            val fm = brand.fontMetrics
            canvas.drawText(brandText, brandLeft + logo + 20f, brandTop + logo / 2f - (fm.ascent + fm.descent) / 2f, brand)
        }
        y += logo + 40f

        y = line(card.mode, textPaint(fonts.semibold, 66f, colors.text), y)
        if (card.subtitle.isNotBlank()) y = line(card.subtitle, textPaint(fonts.regular, 34f, colors.muted), y + 4f)
        y += 44f

        // The board on its rounded card, with 6dp of card around it as on screen.
        val inset = 6f * density
        val corner = 18f * density
        val frameW = board.width + 2 * inset
        val frameH = board.height + 2 * inset
        val scale = min(contentWidth / frameW, MAX_BOARD_HEIGHT / frameH)
        val frame = RectF((WIDTH - frameW * scale) / 2f, y, (WIDTH + frameW * scale) / 2f, y + frameH * scale)
        draw { canvas ->
            val r = corner * scale
            val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colors.board
                if (!colors.dark) setShadowLayer(30f, 0f, 10f, 0x26000000)
            }
            canvas.drawRoundRect(frame, r, r, cardPaint)
            canvas.save()
            canvas.clipPath(Path().apply { addRoundRect(frame, r, r, Path.Direction.CW) })
            val inner = RectF(frame.left + inset * scale, frame.top + inset * scale, frame.right - inset * scale, frame.bottom - inset * scale)
            canvas.drawBitmap(board, null, inner, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            canvas.restore()
        }
        y = frame.bottom + 52f

        if (card.solved) {
            val size = 60f
            val gap = 14f
            val left = (WIDTH - (3 * size + 2 * gap)) / 2f
            val top = y
            draw { canvas ->
                for (i in 0 until 3) {
                    drawStar(canvas, left + i * (size + gap) + size / 2f, top + size / 2f, size / 2f, if (i < card.stars) STAR_GOLD else colors.starOff)
                }
            }
            y += size + 22f
        }
        y = line(card.headline, textPaint(fonts.semibold, 54f, colors.text), y)
        y = line(card.stats, textPaint(fonts.regular, 32f, colors.muted), y + 6f)
        y += 40f

        // The code on a pill, then how to play it.
        val label = textPaint(fonts.semibold, 26f, colors.codeText).apply {
            letterSpacing = 0.14f
            textAlign = Paint.Align.LEFT
            alpha = 190
        }
        val code = textPaint(fonts.semibold, 40f, colors.codeText).apply {
            letterSpacing = 0.04f
            textAlign = Paint.Align.LEFT
        }
        val labelText = "CODE"
        val labelW = label.measureText(labelText)
        fit(code, card.code, contentWidth - 80f - labelW - 18f)
        val codeW = code.measureText(card.code)
        val codeFm = code.fontMetrics
        val pillW = 40f + labelW + 18f + codeW + 40f
        val pillH = codeFm.descent - codeFm.ascent + 40f
        val pill = RectF((WIDTH - pillW) / 2f, y, (WIDTH + pillW) / 2f, y + pillH)
        draw { canvas ->
            canvas.drawRoundRect(pill, pillH / 2f, pillH / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.codeBackground })
            val labelFm = label.fontMetrics
            canvas.drawText(labelText, pill.left + 40f, pill.centerY() - (labelFm.ascent + labelFm.descent) / 2f, label)
            canvas.drawText(card.code, pill.left + 40f + labelW + 18f, pill.centerY() - (codeFm.ascent + codeFm.descent) / 2f, code)
        }
        y = pill.bottom + 22f
        y = line("Open Grid Gym, tap Play a shared puzzle and enter the code", textPaint(fonts.regular, 28f, colors.muted), y)
        y += PAD

        val bitmap = Bitmap.createBitmap(WIDTH, ceil(y).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(colors.background)
        ops.forEach { it(canvas) }
        return bitmap
    }

    private fun fit(paint: TextPaint, text: String, maxWidth: Float) {
        val smallest = paint.textSize * 0.7f
        while (paint.measureText(text) > maxWidth && paint.textSize > smallest) paint.textSize -= 1f
    }

    private fun textPaint(typeface: Typeface, size: Float, color: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        this.typeface = typeface
        textSize = size
        this.color = color
        textAlign = Paint.Align.CENTER
    }

    private fun drawStar(canvas: Canvas, cx: Float, cy: Float, radius: Float, color: Int) {
        val outer = radius * 0.9f
        val path = Path()
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) outer else outer * 0.48f
            val angle = -PI / 2 + i * PI / 5
            val x = cx + (r * cos(angle)).toFloat()
            val y = cy + (r * sin(angle)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.FILL_AND_STROKE
            strokeJoin = Paint.Join.ROUND
            strokeWidth = radius * 0.14f
            pathEffect = CornerPathEffect(radius * 0.12f)
        }
        canvas.drawPath(path, paint)
    }

    /** The launcher icon: a "G" traced through a 3×3 grid of dots, on the icon's dark gradient. */
    private fun drawLogo(canvas: Canvas, left: Float, top: Float, size: Float) {
        val background = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(left, top, left + size, top + size, 0xFF1B1840.toInt(), 0xFF0E0C22.toInt(), Shader.TileMode.CLAMP)
        }
        canvas.drawRoundRect(RectF(left, top, left + size, top + size), size * 0.28f, size * 0.28f, background)
        // The icon is drawn on a 108-unit square; this shows units 24 to 84 of it.
        val k = size / 60f
        fun px(u: Float) = left + (u - 24f) * k
        fun py(u: Float) = top + (u - 24f) * k
        val g = Path().apply {
            moveTo(px(72f), py(36f))
            lineTo(px(36f), py(36f))
            lineTo(px(36f), py(72f))
            lineTo(px(72f), py(72f))
            lineTo(px(72f), py(54f))
            lineTo(px(54f), py(54f))
        }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 7f * k
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = 0xFFF2F0FF.toInt()
        }
        canvas.drawPath(g, stroke)
        val dot = Paint(Paint.ANTI_ALIAS_FLAG)
        dot.color = 0xFF5EE6C8.toInt()
        canvas.drawCircle(px(72f), py(36f), 6f * k, dot)
        dot.color = 0xFFFFB547.toInt()
        canvas.drawCircle(px(36f), py(72f), 5f * k, dot)
        dot.color = 0xFFB18CFF.toInt()
        canvas.drawCircle(px(54f), py(54f), 6f * k, dot)
    }

    private class Fonts(context: Context) {
        val regular = load(context, R.font.poppins_regular, Typeface.NORMAL)
        val semibold = load(context, R.font.poppins_semibold, Typeface.BOLD)
        val bold = load(context, R.font.poppins_bold, Typeface.BOLD)

        private fun load(context: Context, id: Int, fallbackStyle: Int): Typeface =
            runCatching { ResourcesCompat.getFont(context, id) }.getOrNull() ?: Typeface.defaultFromStyle(fallbackStyle)
    }
}
