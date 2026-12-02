package com.mindgrid.app.ui.boards

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mindgrid.app.audio.Feedback
import com.mindgrid.app.ui.components.drawCrown
import com.mindgrid.app.ui.theme.BoardPalette
import com.mindgrid.app.ui.theme.LocalBoardPalette
import com.mindgrid.app.ui.theme.pieceColor
import com.mindgrid.app.ui.theme.pieceLetter
import com.mindgrid.engine.dotconnect.DotPuzzle
import com.mindgrid.engine.dotconnect.DotRules
import com.mindgrid.engine.dotconnect.DotState
import com.mindgrid.engine.maze.MazePuzzle
import com.mindgrid.engine.maze.MazeRules
import com.mindgrid.engine.maze.MazeState
import com.mindgrid.engine.numbertrail.TrailPuzzle
import com.mindgrid.engine.numbertrail.TrailRules
import com.mindgrid.engine.numbertrail.TrailState
import com.mindgrid.engine.oneline.OneLinePuzzle
import com.mindgrid.engine.oneline.OneLineRules
import com.mindgrid.engine.oneline.OneLineState
import com.mindgrid.engine.zip.ZipPuzzle
import com.mindgrid.engine.zip.ZipRules
import com.mindgrid.engine.zip.ZipState
import kotlinx.coroutines.delay
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Holds the working state of the current stroke (state can change faster than recomposition). */
class StrokeHolder<S> {
    var work: S? = null
}

@Composable
fun rememberPulse(): androidx.compose.runtime.State<Float> =
    rememberInfiniteTransition(label = "pulse").animateFloat(0.25f, 1f, infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "pulse")

fun DrawScope.drawCellBase(cols: Int, rows: Int, cw: Float, ch: Float, palette: BoardPalette, skip: (Int) -> Boolean = { false }) {
    val inset = cw * 0.05f
    val radius = CornerRadius(cw * 0.2f, cw * 0.2f)
    for (i in 0 until cols * rows) {
        if (skip(i)) continue
        val x = (i % cols) * cw
        val y = (i / cols) * ch
        drawRoundRect(palette.cell, Offset(x + inset, y + inset), Size(cw - 2 * inset, ch - 2 * inset), radius)
    }
}

fun DrawScope.drawBlockedCell(cell: Int, cols: Int, cw: Float, ch: Float, palette: BoardPalette) {
    val x = (cell % cols) * cw
    val y = (cell / cols) * ch
    val inset = cw * 0.05f
    drawRoundRect(palette.blocked, Offset(x + inset, y + inset), Size(cw - 2 * inset, ch - 2 * inset), CornerRadius(cw * 0.2f, cw * 0.2f))
    val stroke = cw * 0.05f
    for (k in 1..3) {
        val t = k / 4f
        drawLine(palette.board.copy(alpha = 0.12f), Offset(x + cw * t, y + inset * 2), Offset(x + inset * 2, y + ch * t), stroke)
        drawLine(palette.board.copy(alpha = 0.12f), Offset(x + cw - inset * 2, y + ch * t), Offset(x + cw * t, y + ch - inset * 2), stroke)
    }
}

fun DrawScope.drawHintCells(cells: Set<Int>, cols: Int, cw: Float, ch: Float, color: Color, alpha: Float) {
    for (c in cells) {
        val x = (c % cols) * cw
        val y = (c / cols) * ch
        drawRoundRect(color.copy(alpha = alpha), Offset(x + cw * 0.06f, y + ch * 0.06f), Size(cw * 0.88f, ch * 0.88f), CornerRadius(cw * 0.22f, cw * 0.22f), style = Stroke(cw * 0.08f))
    }
}

fun polyline(cells: IntArray, cols: Int, cw: Float, ch: Float): Path {
    val path = Path()
    cells.forEachIndexed { i, c ->
        val p = cellCenter(c, cols, cw, ch)
        if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
    }
    return path
}

// ------------------------------------------------------------------------------------------------
// Dot Connect
// ------------------------------------------------------------------------------------------------

@Composable
fun DotConnectBoard(p: DotPuzzle, s: DotState, ctx: BoardContext, modifier: Modifier) {
    val palette = LocalBoardPalette.current
    val text = rememberTextCache()
    val latest by rememberUpdatedState(s)
    val c by rememberUpdatedState(ctx)
    val stroke = remember(p) { StrokeHolder<DotState>() }
    val pulse by rememberPulse()
    BoardFrame(p.w.toFloat(), p.h.toFloat(), modifier) { m ->
        Canvas(
            m.cellDrag(
                key = p, cols = p.w, rows = p.h,
                onDown = { cell ->
                    if (!c.enabled) return@cellDrag
                    c.vm.beginStroke()
                    val next = DotRules.begin(p, latest, cell)
                    stroke.work = next
                    if (next !== latest) {
                        c.vm.preview(next)
                        c.feedback(Feedback.TAP)
                    }
                },
                onMove = { cell ->
                    val work = stroke.work ?: return@cellDrag
                    val next = DotRules.extend(p, work, cell)
                    if (next === work) return@cellDrag
                    stroke.work = next
                    c.vm.preview(next)
                    val color = next.active
                    if (color >= 0) {
                        val path = next.paths[color]
                        if (DotRules.isComplete(p, path, color) && !DotRules.isComplete(p, work.paths[color], color)) c.feedback(Feedback.CONNECT)
                        else if (path.size > work.paths[color].size) c.feedback(Feedback.STEP, 0.8f + 0.03f * path.size)
                    }
                },
                onUp = {
                    val work = stroke.work
                    stroke.work = null
                    if (work != null) c.vm.preview(DotRules.end(work))
                    c.vm.endStroke()
                },
            ),
        ) {
            val cw = size.width / p.w
            val ch = size.height / p.h
            drawCellBase(p.w, p.h, cw, ch, palette) { p.blocked[it] }
            for (i in 0 until p.w * p.h) if (p.blocked[i]) drawBlockedCell(i, p.w, cw, ch, palette)
            // Tint covered cells with their colour.
            for ((k, path) in s.paths.withIndex()) {
                val color = pieceColor(k)
                for (cell in path) {
                    val x = (cell % p.w) * cw
                    val y = (cell / p.w) * ch
                    drawRoundRect(color.copy(alpha = if (palette.dark) 0.22f else 0.18f), Offset(x + cw * 0.05f, y + ch * 0.05f), Size(cw * 0.9f, ch * 0.9f), CornerRadius(cw * 0.2f, cw * 0.2f))
                }
            }
            for ((k, path) in s.paths.withIndex()) {
                if (path.size < 2) continue
                drawPath(polyline(path, p.w, cw, ch), pieceColor(k), style = Stroke(cw * 0.34f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            for ((k, e) in p.endpoints.withIndex()) {
                val color = pieceColor(k)
                val complete = DotRules.isComplete(p, s.paths[k], k)
                for (cell in e) {
                    val center = cellCenter(cell, p.w, cw, ch)
                    drawCircle(color, cw * 0.34f, center)
                    if (complete) drawCircle(Color.White.copy(alpha = 0.85f), cw * 0.12f, center)
                    if (c.settings.colorBlind) drawTextCentered(text, pieceLetter(k), center, cw * 0.36f, if (complete) color else Color.White, FontWeight.Bold)
                }
            }
            val active = s.active
            if (active >= 0 && s.paths[active].isNotEmpty()) {
                val head = cellCenter(s.paths[active].last(), p.w, cw, ch)
                drawCircle(pieceColor(active).copy(alpha = 0.3f), cw * 0.48f, head)
            }
            drawHintCells(c.hintCells, p.w, cw, ch, palette.accent, pulse)
        }
    }
}

// ------------------------------------------------------------------------------------------------
// Zip
// ------------------------------------------------------------------------------------------------

@Composable
fun ZipBoard(p: ZipPuzzle, s: ZipState, ctx: BoardContext, modifier: Modifier) {
    val palette = LocalBoardPalette.current
    val text = rememberTextCache()
    val latest by rememberUpdatedState(s)
    val c by rememberUpdatedState(ctx)
    val stroke = remember(p) { StrokeHolder<ZipState>() }
    val pulse by rememberPulse()
    BoardFrame(p.w.toFloat(), p.h.toFloat(), modifier) { m ->
        Canvas(
            m.cellDrag(
                key = p, cols = p.w, rows = p.h,
                onDown = { cell ->
                    if (!c.enabled) return@cellDrag
                    c.vm.beginStroke()
                    val base = latest
                    val next = if (base.path.isNotEmpty() && cell == p.checkpoints[0]) ZipRules.dragTo(p, base.copy(path = IntArray(0)), cell) else ZipRules.dragTo(p, base, cell)
                    stroke.work = next
                    if (next !== base) {
                        c.vm.preview(next)
                        c.feedback(Feedback.TAP)
                    }
                },
                onMove = { cell ->
                    val work = stroke.work ?: return@cellDrag
                    val next = ZipRules.dragTo(p, work, cell)
                    if (next === work) return@cellDrag
                    stroke.work = next
                    c.vm.preview(next)
                    when {
                        next.mistakes > work.mistakes -> c.feedback(Feedback.ERROR)
                        next.path.size > work.path.size && p.numberAt[cell] != 0 -> c.feedback(Feedback.CONNECT)
                        next.path.size > work.path.size -> c.feedback(Feedback.STEP, 0.8f + 0.02f * next.path.size)
                    }
                },
                onUp = {
                    stroke.work = null
                    c.vm.endStroke()
                },
            ),
        ) {
            val cw = size.width / p.w
            val ch = size.height / p.h
            drawCellBase(p.w, p.h, cw, ch, palette) { !p.active[it] }
            val onPath = s.path.toSet()
            val accent = palette.path
            for (cell in onPath) {
                val x = (cell % p.w) * cw
                val y = (cell / p.w) * ch
                drawRoundRect(accent.copy(alpha = 0.18f), Offset(x + cw * 0.05f, y + ch * 0.05f), Size(cw * 0.9f, ch * 0.9f), CornerRadius(cw * 0.2f, cw * 0.2f))
            }
            if (s.path.size >= 2) drawPath(polyline(s.path, p.w, cw, ch), accent, style = Stroke(cw * 0.3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            // Mandatory cells.
            for (i in p.mandatory.indices) if (p.mandatory[i]) {
                drawCircle(if (i in onPath) Color.White else palette.muted, cw * 0.1f, cellCenter(i, p.w, cw, ch))
            }
            // Walls.
            for (e in p.walls) {
                val a = e / 4096
                val b = e % 4096
                val ra = a / p.w
                val ca = a % p.w
                val rb = b / p.w
                val cb = b % p.w
                val wallColor = palette.ink
                if (ra == rb) {
                    val x = maxOf(ca, cb) * cw
                    drawLine(wallColor, Offset(x, ra * ch + ch * 0.06f), Offset(x, (ra + 1) * ch - ch * 0.06f), cw * 0.11f, StrokeCap.Round)
                } else {
                    val y = maxOf(ra, rb) * ch
                    drawLine(wallColor, Offset(ca * cw + cw * 0.06f, y), Offset((ca + 1) * cw - cw * 0.06f, y), cw * 0.11f, StrokeCap.Round)
                }
            }
            // Numbers.
            val next = ZipRules.nextNumber(p, s.path)
            for ((k, cell) in p.checkpoints.withIndex()) {
                val center = cellCenter(cell, p.w, cw, ch)
                val reached = k + 1 < next
                drawCircle(if (reached) accent else palette.ink, cw * 0.3f, center)
                drawTextCentered(text, "${k + 1}", center, cw * 0.3f, if (reached) Color.White else palette.board, FontWeight.Bold)
            }
            if (s.path.isNotEmpty()) drawCircle(accent.copy(alpha = 0.35f * pulse), cw * 0.45f, cellCenter(s.path.last(), p.w, cw, ch))
            drawHintCells(c.hintCells, p.w, cw, ch, palette.accent, pulse)
        }
    }
}

// ------------------------------------------------------------------------------------------------
// Number Trail
// ------------------------------------------------------------------------------------------------

@Composable
fun NumberTrailBoard(p: TrailPuzzle, s: TrailState, ctx: BoardContext, modifier: Modifier) {
    val palette = LocalBoardPalette.current
    val text = rememberTextCache()
    val latest by rememberUpdatedState(s)
    val c by rememberUpdatedState(ctx)
    val stroke = remember(p) { StrokeHolder<TrailState>() }
    val pulse by rememberPulse()
    // Memory variation: show the numbers for a few seconds before play starts.
    var memorizeLeft by remember(p) { mutableIntStateOf(if (p.memorizeSeconds != null && s.trail.isEmpty()) p.memorizeSeconds!! else 0) }
    LaunchedEffect(p) {
        while (memorizeLeft > 0) {
            pausableDelay(1000) { c.enabled } // the countdown waits for the tutorial and pauses
            memorizeLeft--
        }
    }
    val hideNumbers = p.memorizeSeconds != null && memorizeLeft == 0
    Column(modifier.fillMaxSize()) {
        val nextIndex = s.trail.size
        val header = when {
            memorizeLeft > 0 -> "Memorise the board: $memorizeLeft"
            nextIndex >= p.length -> "Trail complete"
            else -> "Next: ${p.sequence[nextIndex]}" + when (p.variant) {
                "odd" -> "  ·  odd numbers only"
                "even" -> "  ·  even numbers only"
                "desc" -> "  ·  counting down"
                else -> ""
            }
        }
        Text(header, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
        BoardFrame(p.size.toFloat(), p.size.toFloat(), Modifier.weight(1f)) { m ->
            Canvas(
                m.cellDrag(
                    key = p, cols = p.size, rows = p.size, diagonal = true, inset = 0.2f,
                    onDown = { cell ->
                        if (!c.enabled || memorizeLeft > 0) return@cellDrag
                        c.vm.beginStroke()
                        val base = latest
                        val next = TrailRules.enter(p, base, cell)
                        stroke.work = next
                        if (next !== base) {
                            c.vm.preview(next)
                            c.feedback(if (next.mistakes > base.mistakes) Feedback.ERROR else Feedback.TAP)
                        }
                    },
                    onMove = { cell ->
                        val work = stroke.work ?: return@cellDrag
                        val next = TrailRules.enter(p, work, cell)
                        if (next === work) return@cellDrag
                        stroke.work = next
                        c.vm.preview(next)
                        when {
                            next.mistakes > work.mistakes -> c.feedback(Feedback.ERROR)
                            next.trail.size > work.trail.size -> c.feedback(Feedback.STEP, 0.7f + 0.025f * next.trail.size)
                        }
                    },
                    onUp = {
                        stroke.work = null
                        c.vm.endStroke()
                    },
                ),
            ) {
                val n = p.size
                val cw = size.width / n
                drawCellBase(n, n, cw, cw, palette) { p.blocked[it] }
                for (i in 0 until n * n) if (p.blocked[i]) drawBlockedCell(i, n, cw, cw, palette)
                val accent = palette.path
                val onTrail = s.trail.toSet()
                for (cell in onTrail) {
                    val x = (cell % n) * cw
                    val y = (cell / n) * cw
                    drawRoundRect(accent.copy(alpha = 0.22f), Offset(x + cw * 0.05f, y + cw * 0.05f), Size(cw * 0.9f, cw * 0.9f), CornerRadius(cw * 0.2f, cw * 0.2f))
                }
                if (s.trail.size >= 2) drawPath(polyline(s.trail, n, cw, cw), accent.copy(alpha = 0.75f), style = Stroke(cw * 0.14f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                for (i in 0 until n * n) {
                    if (p.blocked[i]) continue
                    val center = cellCenter(i, n, cw, cw)
                    val shown = TrailRules.shownNumber(p, s, i)
                    val visible = when {
                        i in onTrail -> true
                        hideNumbers -> i == p.startCell
                        else -> shown != null
                    }
                    if (visible && shown != null) {
                        val isNext = s.trail.size < p.length && p.sequence[s.trail.size] == shown && !p.hidden[i] && !hideNumbers
                        val color = when {
                            i in onTrail -> palette.ink
                            p.variant == "odd" && shown % 2 == 0 -> palette.muted.copy(alpha = 0.55f)
                            p.variant == "even" && shown % 2 == 1 -> palette.muted.copy(alpha = 0.55f)
                            else -> palette.ink
                        }
                        if (i == p.startCell && s.trail.isEmpty()) drawCircle(accent.copy(alpha = 0.25f + 0.25f * pulse), cw * 0.42f, center)
                        drawTextCentered(text, shown.toString(), center, cw * if (shown >= 100) 0.3f else 0.38f, color, if (isNext) FontWeight.Bold else FontWeight.Medium)
                    } else if (p.hidden[i]) {
                        drawCircle(palette.muted.copy(alpha = 0.35f), cw * 0.07f, center)
                    }
                }
                if (s.trail.isNotEmpty()) drawCircle(accent, cw * 0.1f, cellCenter(s.trail.last(), n, cw, cw))
                drawHintCells(c.hintCells, n, cw, cw, palette.accent, pulse)
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------
// One Line
// ------------------------------------------------------------------------------------------------

@Composable
fun OneLineBoard(p: OneLinePuzzle, s: OneLineState, ctx: BoardContext, modifier: Modifier) {
    val palette = LocalBoardPalette.current
    val latest by rememberUpdatedState(s)
    val c by rememberUpdatedState(ctx)
    val stroke = remember(p) { StrokeHolder<OneLineState>() }
    val pulse by rememberPulse()
    // Dots sit at cell centres of a cols×rows grid; hit-testing uses the same grid with a generous inset.
    BoardFrame(p.cols.toFloat(), p.rows.toFloat(), modifier) { m ->
        Canvas(
            m.cellDrag(
                key = p, cols = p.cols, rows = p.rows, diagonal = true, inset = 0.24f,
                onDown = { node ->
                    if (!c.enabled) return@cellDrag
                    c.vm.beginStroke()
                    val base = latest
                    val next = if (base.trail.isEmpty() || base.trail.size == 1) OneLineRules.begin(p, base, node) else OneLineRules.moveTo(p, base, node)
                    stroke.work = next
                    if (next !== base) {
                        c.vm.preview(next)
                        c.feedback(Feedback.TAP)
                    }
                },
                onMove = { node ->
                    val work = stroke.work ?: return@cellDrag
                    val next = OneLineRules.moveTo(p, work, node)
                    if (next === work) return@cellDrag
                    stroke.work = next
                    c.vm.preview(next)
                    when {
                        next.mistakes > work.mistakes -> c.feedback(Feedback.ERROR)
                        next.trail.size > work.trail.size -> c.feedback(Feedback.STEP, 0.8f + 0.02f * next.trail.size)
                        else -> c.feedback(Feedback.UNDO)
                    }
                },
                onUp = {
                    stroke.work = null
                    c.vm.endStroke()
                },
            ),
        ) {
            val cw = size.width / p.cols
            val ch = size.height / p.rows
            fun center(node: Int) = cellCenter(node, p.cols, cw, ch)
            val used = OneLineRules.usage(p, s.trail)
            val lineW = cw * 0.1f
            val accent = palette.path
            for ((i, e) in p.edges.withIndex()) {
                val a = center(e.a)
                val b = center(e.b)
                val dx = b.x - a.x
                val dy = b.y - a.y
                val len = hypot(dx, dy)
                val nx = -dy / len
                val ny = dx / len
                val offsets = if (e.times == 2) listOf(-1f, 1f) else listOf(0f)
                for ((k, o) in offsets.withIndex()) {
                    val shift = Offset(nx * o * lineW * 1.1f, ny * o * lineW * 1.1f)
                    val done = used[i] > k
                    drawLine(if (done) accent else palette.ink.copy(alpha = 0.3f), a + shift, b + shift, if (done) lineW * 1.25f else lineW, StrokeCap.Round)
                }
                if (e.directed) {
                    val mid = Offset((a.x + b.x) / 2, (a.y + b.y) / 2)
                    val angle = atan2(dy, dx)
                    val head = cw * 0.16f
                    val color = if (used[i] > 0) accent else palette.muted
                    val tip = mid + Offset(cos(angle) * head, sin(angle) * head)
                    val left = mid + Offset(cos(angle + 2.5f) * head, sin(angle + 2.5f) * head)
                    val right = mid + Offset(cos(angle - 2.5f) * head, sin(angle - 2.5f) * head)
                    val path = Path().apply { moveTo(tip.x, tip.y); lineTo(left.x, left.y); lineTo(right.x, right.y); close() }
                    drawPath(path, color)
                }
            }
            for (node in p.nodes) {
                val atHead = s.trail.isNotEmpty() && s.trail.last() == node
                drawCircle(if (node in s.trail) accent else palette.ink, cw * 0.11f, center(node))
                if (atHead) drawCircle(accent.copy(alpha = 0.3f * pulse + 0.15f), cw * 0.25f, center(node))
            }
            for (cell in c.hintCells) drawCircle(palette.accent.copy(alpha = pulse), cw * 0.2f, center(cell), style = Stroke(cw * 0.05f))
        }
    }
}

// ------------------------------------------------------------------------------------------------
// Maze
// ------------------------------------------------------------------------------------------------

@Composable
fun MazeBoard(p: MazePuzzle, s: MazeState, ctx: BoardContext, modifier: Modifier) {
    val palette = LocalBoardPalette.current
    val latest by rememberUpdatedState(s)
    val c by rememberUpdatedState(ctx)
    val stroke = remember(p) { StrokeHolder<MazeState>() }
    val pulse by rememberPulse()
    BoardFrame(p.w.toFloat(), p.h.toFloat(), modifier, padding = 10.dp) { m ->
        Canvas(
            m.cellDrag(
                key = p, cols = p.w, rows = p.h, inset = 0.12f,
                onDown = { cell ->
                    if (!c.enabled) return@cellDrag
                    c.vm.beginStroke()
                    stroke.work = latest
                    // Touching the trail's head (or any trail cell) starts a walk from there.
                    val base = latest
                    if (cell != MazeRules.position(base) && cell in base.trail) {
                        val cut = base.copy(trail = base.trail.copyOf(base.trail.lastIndexOf(cell) + 1))
                        stroke.work = cut
                        c.vm.preview(cut)
                    }
                },
                onMove = { cell ->
                    val work = stroke.work ?: return@cellDrag
                    val next = MazeRules.step(p, work, cell)
                    if (next === work) return@cellDrag
                    stroke.work = next
                    c.vm.preview(next)
                    when {
                        next.bumps > work.bumps -> {}
                        next.keyMask != work.keyMask -> c.feedback(Feedback.CONNECT)
                        next.trail.size > work.trail.size -> c.feedback(Feedback.STEP, 0.9f)
                    }
                },
                onUp = {
                    stroke.work = null
                    c.vm.endStroke()
                },
            ),
        ) {
            val cw = size.width / p.w
            val ch = size.height / p.h
            val visible = MazeRules.visible(p, s)
            val accent = palette.path
            // Floor.
            for (i in 0 until p.w * p.h) {
                if (!visible[i]) continue
                drawRect(palette.cellAlt, Offset((i % p.w) * cw, (i / p.w) * ch), Size(cw, ch))
            }
            // Trail.
            if (s.trail.size >= 2) drawPath(polyline(s.trail, p.w, cw, ch), accent.copy(alpha = 0.8f), style = Stroke(cw * 0.32f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            // Walls: draw the right and bottom side of each cell when closed; plus the outer border.
            val wallW = cw * 0.12f
            for (i in 0 until p.w * p.h) {
                val r = i / p.w
                val col = i % p.w
                if (!visible[i]) continue
                if (col + 1 < p.w && !p.open(i, i + 1)) drawLine(palette.ink, Offset((col + 1) * cw, r * ch), Offset((col + 1) * cw, (r + 1) * ch), wallW, StrokeCap.Round)
                if (r + 1 < p.h && !p.open(i, i + p.w)) drawLine(palette.ink, Offset(col * cw, (r + 1) * ch), Offset((col + 1) * cw, (r + 1) * ch), wallW, StrokeCap.Round)
            }
            drawRect(palette.ink, Offset.Zero, size, style = Stroke(wallW * 1.4f))
            // Doors.
            for ((edge, color) in p.doors) {
                val a = edge / 4096
                val b = edge % 4096
                if (!visible[a] && !visible[b]) continue
                val open = s.keyMask and (1 shl color) != 0
                val ca = cellCenter(a, p.w, cw, ch)
                val cb = cellCenter(b, p.w, cw, ch)
                val mid = Offset((ca.x + cb.x) / 2, (ca.y + cb.y) / 2)
                val horizontal = a / p.w == b / p.w
                val half = if (horizontal) Offset(0f, ch * 0.42f) else Offset(cw * 0.42f, 0f)
                drawLine(pieceColor(color).copy(alpha = if (open) 0.3f else 1f), mid - half, mid + half, cw * 0.22f, StrokeCap.Round)
            }
            // Keys.
            for ((cell, color) in p.keys) {
                if (!visible[cell]) continue
                val taken = s.keyMask and (1 shl color) != 0
                if (taken) continue
                val center = cellCenter(cell, p.w, cw, ch)
                drawCircle(pieceColor(color), cw * 0.2f, center + Offset(-cw * 0.1f, 0f), style = Stroke(cw * 0.08f))
                drawLine(pieceColor(color), center + Offset(cw * 0.08f, 0f), center + Offset(cw * 0.34f, 0f), cw * 0.08f, StrokeCap.Round)
            }
            // Exit flag and start.
            val exit = cellCenter(p.exit, p.w, cw, ch)
            if (visible[p.exit]) {
                drawLine(palette.ink, exit + Offset(-cw * 0.15f, ch * 0.3f), exit + Offset(-cw * 0.15f, -ch * 0.3f), cw * 0.07f, StrokeCap.Round)
                val flag = Path().apply {
                    moveTo(exit.x - cw * 0.15f, exit.y - ch * 0.3f)
                    lineTo(exit.x + cw * 0.28f, exit.y - ch * 0.15f)
                    lineTo(exit.x - cw * 0.15f, exit.y)
                    close()
                }
                drawPath(flag, palette.bad)
            }
            drawCircle(accent, cw * 0.3f, cellCenter(MazeRules.position(s), p.w, cw, ch))
            drawCircle(Color.White.copy(alpha = 0.5f + 0.5f * pulse), cw * 0.12f, cellCenter(MazeRules.position(s), p.w, cw, ch))
            for (h in c.hintCells) drawCircle(palette.accent.copy(alpha = pulse), cw * 0.15f, cellCenter(h, p.w, cw, ch))
            if (p.fogRadius != null) {
                for (i in 0 until p.w * p.h) if (!visible[i]) drawRect(palette.blocked.copy(alpha = 0.92f), Offset((i % p.w) * cw, (i / p.w) * ch), Size(cw + 1f, ch + 1f))
            }
        }
    }
}

/** Crown marker reused by the Queens board. */
fun DrawScope.drawQueen(center: Offset, cell: Float, color: Color) {
    drawCrown(color, Offset(center.x - cell * 0.3f, center.y - cell * 0.26f), Size(cell * 0.6f, cell * 0.52f))
}
