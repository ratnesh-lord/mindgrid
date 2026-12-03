package com.mindgrid.app.ui.boards

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mindgrid.app.audio.Feedback
import com.mindgrid.app.ui.theme.LocalBoardPalette
import com.mindgrid.app.ui.theme.Numeric
import com.mindgrid.app.ui.theme.pieceColor
import com.mindgrid.engine.colorsort.SortPuzzle
import com.mindgrid.engine.colorsort.SortRules
import com.mindgrid.engine.colorsort.SortState
import com.mindgrid.engine.lightup.LightUpPuzzle
import com.mindgrid.engine.lightup.LightUpRules
import com.mindgrid.engine.lightup.LightUpState
import com.mindgrid.engine.memory.MemoryPuzzle
import com.mindgrid.engine.memory.MemoryRules
import com.mindgrid.engine.memory.MemoryState
import com.mindgrid.engine.nonogram.NonogramLogic
import com.mindgrid.engine.nonogram.NonogramPuzzle
import com.mindgrid.engine.nonogram.NonogramRules
import com.mindgrid.engine.nonogram.NonogramState
import com.mindgrid.engine.pattern.Figure
import com.mindgrid.engine.pattern.PatternPuzzle
import com.mindgrid.engine.pattern.PatternRules
import com.mindgrid.engine.pattern.PatternState
import com.mindgrid.engine.queens.QueensPuzzle
import com.mindgrid.engine.queens.QueensRules
import com.mindgrid.engine.queens.QueensState
import com.mindgrid.engine.queens.QueensVariant
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

private fun tapCell(o: Offset, w: Int, h: Int, width: Int, height: Int): Int {
    val c = floor(o.x / (width.toFloat() / w)).toInt().coerceIn(0, w - 1)
    val r = floor(o.y / (height.toFloat() / h)).toInt().coerceIn(0, h - 1)
    return r * w + c
}

// ------------------------------------------------------------------------------------------------
// N-Queens
// ------------------------------------------------------------------------------------------------

@Composable
fun QueensBoard(p: QueensPuzzle, s: QueensState, ctx: BoardContext, modifier: Modifier) {
    val palette = LocalBoardPalette.current
    val latest by rememberUpdatedState(s)
    val c by rememberUpdatedState(ctx)
    val pulse by rememberPulse()
    val n = p.n
    val attacked = remember(s) { QueensRules.attacked(p, s) }
    val conflicts = remember(s) { QueensRules.conflicts(p, s) }
    Column(modifier.fillMaxSize()) {
        val hintText = when (p.variant) {
            QueensVariant.REGIONS -> "One queen per row, column and colour. Queens can't touch. Tap: ✕ → queen → clear."
            QueensVariant.CLASSIC -> if (p.unique) "No two queens on a row, column or diagonal. Tap for a queen, hold to mark ✕." else "Open board: place $n queens that don't attack each other."
        }
        Text(hintText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp))
        BoardFrame(n.toFloat(), n.toFloat(), Modifier.weight(1f)) { m ->
            Canvas(
                m.pointerInput(p) {
                    detectTapGestures(
                        onTap = { o ->
                            if (!c.enabled) return@detectTapGestures
                            val cell = tapCell(o, n, n, size.width, size.height)
                            val base = latest
                            val next = QueensRules.cycle(p, base, cell)
                            if (next === base) return@detectTapGestures
                            c.vm.commit(next)
                            c.feedback(
                                when {
                                    next.mistakes > base.mistakes -> Feedback.ERROR
                                    next.queens.size > base.queens.size -> Feedback.PLACE
                                    next.queens.size < base.queens.size -> Feedback.REMOVE
                                    else -> Feedback.TAP
                                },
                            )
                        },
                        onLongPress = { o ->
                            if (!c.enabled) return@detectTapGestures
                            val cell = tapCell(o, n, n, size.width, size.height)
                            val next = QueensRules.toggleMark(p, latest, cell)
                            if (next !== latest) {
                                c.vm.commit(next)
                                c.feedback(Feedback.TAP)
                            }
                        },
                    )
                },
            ) {
                val cw = size.width / n
                val all = s.queens + p.fixed
                for (i in 0 until n * n) {
                    val r = i / n
                    val col = i % n
                    val base = when (p.variant) {
                        QueensVariant.REGIONS -> pieceColor(p.regions!![i]).copy(alpha = if (palette.dark) 0.42f else 0.33f)
                        QueensVariant.CLASSIC -> if ((r + col) % 2 == 0) palette.cell else palette.cellAlt
                    }
                    drawRect(if (p.variant == QueensVariant.REGIONS) palette.board else base, Offset(col * cw, r * cw), Size(cw, cw))
                    if (p.variant == QueensVariant.REGIONS) drawRect(base, Offset(col * cw, r * cw), Size(cw, cw))
                    if (c.settings.highlightAttacks && attacked[i]) drawRect(palette.bad.copy(alpha = 0.08f), Offset(col * cw, r * cw), Size(cw, cw))
                    if (p.blocked[i]) {
                        drawRect(palette.blocked.copy(alpha = 0.75f), Offset(col * cw, r * cw), Size(cw, cw))
                        drawLine(palette.board.copy(alpha = 0.5f), Offset(col * cw + cw * 0.3f, r * cw + cw * 0.3f), Offset(col * cw + cw * 0.7f, r * cw + cw * 0.7f), cw * 0.05f)
                        drawLine(palette.board.copy(alpha = 0.5f), Offset(col * cw + cw * 0.7f, r * cw + cw * 0.3f), Offset(col * cw + cw * 0.3f, r * cw + cw * 0.7f), cw * 0.05f)
                    }
                    val center = Offset(col * cw + cw / 2, r * cw + cw / 2)
                    if (i in s.marks) {
                        val k = cw * 0.12f
                        drawLine(palette.muted, center + Offset(-k, -k), center + Offset(k, k), cw * 0.05f)
                        drawLine(palette.muted, center + Offset(k, -k), center + Offset(-k, k), cw * 0.05f)
                    }
                    if (i in all) {
                        val color = when {
                            i in conflicts -> palette.bad
                            i in p.fixed -> palette.ink.copy(alpha = 0.75f)
                            else -> palette.ink
                        }
                        drawQueen(center, cw, color)
                        if (i in p.fixed) drawCircle(palette.board, cw * 0.06f, center + Offset(0f, cw * 0.05f))
                    }
                }
                // Region borders (thick where neighbouring cells differ).
                if (p.variant == QueensVariant.REGIONS) {
                    val regions = p.regions!!
                    for (i in 0 until n * n) {
                        val r = i / n
                        val col = i % n
                        if (col + 1 < n && regions[i] != regions[i + 1]) drawLine(palette.ink, Offset((col + 1) * cw, r * cw), Offset((col + 1) * cw, (r + 1) * cw), cw * 0.06f)
                        if (r + 1 < n && regions[i] != regions[i + n]) drawLine(palette.ink, Offset(col * cw, (r + 1) * cw), Offset((col + 1) * cw, (r + 1) * cw), cw * 0.06f)
                    }
                } else {
                    for (k in 0..n) {
                        drawLine(palette.line, Offset(k * cw, 0f), Offset(k * cw, size.height), cw * 0.015f)
                        drawLine(palette.line, Offset(0f, k * cw), Offset(size.width, k * cw), cw * 0.015f)
                    }
                }
                drawRect(palette.ink, Offset.Zero, size, style = Stroke(cw * 0.06f))
                drawHintCells(c.hintCells, n, cw, cw, palette.accent, pulse)
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------
// Light Up
// ------------------------------------------------------------------------------------------------

@Composable
fun LightUpBoard(p: LightUpPuzzle, s: LightUpState, ctx: BoardContext, modifier: Modifier) {
    val palette = LocalBoardPalette.current
    val text = rememberTextCache()
    val latest by rememberUpdatedState(s)
    val c by rememberUpdatedState(ctx)
    val pulse by rememberPulse()
    val lit = remember(s) { LightUpRules.lit(p, s) }
    val clashes = remember(s) { LightUpRules.clashingBulbs(p, s) }
    BoardFrame(p.w.toFloat(), p.h.toFloat(), modifier) { m ->
        Canvas(
            m.pointerInput(p) {
                detectTapGestures { o ->
                    if (!c.enabled) return@detectTapGestures
                    val cell = tapCell(o, p.w, p.h, size.width, size.height)
                    val base = latest
                    val next = LightUpRules.cycle(p, base, cell)
                    if (next === base) return@detectTapGestures
                    c.vm.commit(next)
                    c.feedback(if (next.bulbs[cell]) Feedback.PLACE else Feedback.TAP)
                }
            },
        ) {
            val cw = size.width / p.w
            val glow = Color(0xFFFFD45C)
            // White cells need clear contrast with the black walls in both themes.
            val white = if (palette.dark) Color(0xFF323C4B) else palette.cell
            for (i in 0 until p.w * p.h) {
                val x = (i % p.w) * cw
                val y = (i / p.w) * cw
                if (p.isWhite(i)) {
                    drawRect(white, Offset(x, y), Size(cw, cw))
                    if (lit[i]) drawRect(glow.copy(alpha = if (palette.dark) 0.32f else 0.38f), Offset(x, y), Size(cw, cw))
                    val center = Offset(x + cw / 2, y + cw / 2)
                    if (s.bulbs[i]) {
                        drawCircle(if (clashes[i]) palette.bad else glow, cw * 0.3f, center)
                        drawCircle(Color.White.copy(alpha = 0.6f), cw * 0.1f, center + Offset(-cw * 0.08f, -cw * 0.08f))
                    } else if (s.marks[i]) {
                        drawCircle(palette.muted, cw * 0.07f, center)
                    }
                } else {
                    drawRect(palette.blocked, Offset(x, y), Size(cw, cw))
                    val number = p.number(i)
                    if (number != null) {
                        val status = LightUpRules.numberStatus(p, s, i)
                        val color = when (status) {
                            0 -> palette.good
                            1 -> palette.bad
                            else -> Color.White
                        }
                        drawTextCentered(text, number.toString(), Offset(x + cw / 2, y + cw / 2), cw * 0.45f, color, FontWeight.Bold)
                    }
                }
            }
            for (k in 0..p.w) drawLine(palette.line, Offset(k * cw, 0f), Offset(k * cw, size.height), cw * 0.02f)
            for (k in 0..p.h) drawLine(palette.line, Offset(0f, k * cw), Offset(size.width, k * cw), cw * 0.02f)
            drawHintCells(c.hintCells, p.w, cw, cw, palette.accent, pulse)
        }
    }
}

// ------------------------------------------------------------------------------------------------
// Nonogram
// ------------------------------------------------------------------------------------------------

@Composable
fun NonogramBoard(p: NonogramPuzzle, s: NonogramState, ctx: BoardContext, modifier: Modifier) {
    val palette = LocalBoardPalette.current
    val text = rememberTextCache()
    val latest by rememberUpdatedState(s)
    val c by rememberUpdatedState(ctx)
    var crossMode by remember(p) { mutableStateOf(false) }
    val pulse by rememberPulse()
    val maxRow = p.rowClues.maxOf { maxOf(it.size, 1) }
    val maxCol = p.colClues.maxOf { maxOf(it.size, 1) }
    // Clue gutters are measured in cells (each clue number gets ~0.62 of a cell).
    val gutterX = maxRow * 0.62f + 0.3f
    val gutterY = maxCol * 0.62f + 0.3f
    val solved = NonogramRules.isSolved(p, s)
    val picture = pieceColor(p.palette)
    Column(modifier.fillMaxSize()) {
        BoardFrame(p.w + gutterX, p.h + gutterY, Modifier.weight(1f), padding = 8.dp) { m ->
            Canvas(
                m.pointerInput(p) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val cell = size.width / (p.w + gutterX)
                        val ox = gutterX * cell
                        val oy = gutterY * cell
                        fun cellOf(o: Offset): Int? {
                            val col = floor((o.x - ox) / cell).toInt()
                            val row = floor((o.y - oy) / cell).toInt()
                            return if (col in 0 until p.w && row in 0 until p.h) row * p.w + col else null
                        }
                        val first = cellOf(down.position) ?: return@awaitEachGesture
                        if (!c.enabled) return@awaitEachGesture
                        val mode = if (crossMode) NonogramLogic.EMPTY else NonogramLogic.FILLED
                        val value = NonogramRules.dragValue(latest, first, mode)
                        c.vm.beginStroke()
                        var work = NonogramRules.paint(p, latest, listOf(first), value)
                        c.vm.preview(work)
                        c.feedback(Feedback.TAP)
                        var axis = -1 // 0 = row, 1 = column, locked after the first move
                        var last = first
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            val raw = cellOf(change.position)
                            if (raw != null && raw != last) {
                                if (axis < 0) axis = if (raw / p.w == first / p.w) 0 else 1
                                val target = if (axis == 0) (first / p.w) * p.w + raw % p.w else (raw / p.w) * p.w + first % p.w
                                if (target != last) {
                                    val line = if (axis == 0) {
                                        val a = minOf(first % p.w, target % p.w)
                                        val b = maxOf(first % p.w, target % p.w)
                                        (a..b).map { (first / p.w) * p.w + it }
                                    } else {
                                        val a = minOf(first / p.w, target / p.w)
                                        val b = maxOf(first / p.w, target / p.w)
                                        (a..b).map { it * p.w + first % p.w }
                                    }
                                    val next = NonogramRules.paint(p, work, line, value)
                                    if (next !== work) {
                                        work = next
                                        c.vm.preview(work)
                                        c.feedback(Feedback.STEP, 1f)
                                    }
                                    last = target
                                }
                            }
                            change.consume()
                        }
                        c.vm.endStroke()
                    }
                },
            ) {
                val cell = size.width / (p.w + gutterX)
                val ox = gutterX * cell
                val oy = gutterY * cell
                // Clues.
                for (r in 0 until p.h) {
                    val done = NonogramRules.rowDone(p, s, r)
                    val clue = p.rowClues[r].let { if (it.isEmpty()) intArrayOf(0) else it }
                    clue.forEachIndexed { k, v ->
                        val x = ox - (clue.size - k) * cell * 0.62f + cell * 0.12f
                        drawTextCentered(text, v.toString(), Offset(x, oy + r * cell + cell / 2), cell * 0.42f, if (done) palette.muted else palette.ink, FontWeight.SemiBold)
                    }
                }
                for (col in 0 until p.w) {
                    val done = NonogramRules.colDone(p, s, col)
                    val clue = p.colClues[col].let { if (it.isEmpty()) intArrayOf(0) else it }
                    clue.forEachIndexed { k, v ->
                        val y = oy - (clue.size - k) * cell * 0.62f + cell * 0.12f
                        drawTextCentered(text, v.toString(), Offset(ox + col * cell + cell / 2, y), cell * 0.42f, if (done) palette.muted else palette.ink, FontWeight.SemiBold)
                    }
                }
                // Cells.
                for (i in 0 until p.w * p.h) {
                    val x = ox + (i % p.w) * cell
                    val y = oy + (i / p.w) * cell
                    val v = s.cells[i]
                    drawRect(palette.cell, Offset(x, y), Size(cell, cell))
                    when (v) {
                        NonogramLogic.FILLED -> drawRoundRect(if (solved) picture else palette.ink, Offset(x + cell * 0.06f, y + cell * 0.06f), Size(cell * 0.88f, cell * 0.88f), CornerRadius(cell * 0.12f, cell * 0.12f))
                        NonogramLogic.EMPTY -> {
                            val k = cell * 0.2f
                            val center = Offset(x + cell / 2, y + cell / 2)
                            drawLine(palette.muted, center + Offset(-k, -k), center + Offset(k, k), cell * 0.06f)
                            drawLine(palette.muted, center + Offset(k, -k), center + Offset(-k, k), cell * 0.06f)
                        }
                    }
                }
                for (k in 0..p.w) drawLine(if (k % 5 == 0) palette.ink.copy(alpha = 0.6f) else palette.line, Offset(ox + k * cell, oy), Offset(ox + k * cell, oy + p.h * cell), if (k % 5 == 0) cell * 0.05f else cell * 0.02f)
                for (k in 0..p.h) drawLine(if (k % 5 == 0) palette.ink.copy(alpha = 0.6f) else palette.line, Offset(ox, oy + k * cell), Offset(ox + p.w * cell, oy + k * cell), if (k % 5 == 0) cell * 0.05f else cell * 0.02f)
                for (h in c.hintCells) drawRect(palette.accent.copy(alpha = pulse), Offset(ox + (h % p.w) * cell, oy + (h / p.w) * cell), Size(cell, cell), style = Stroke(cell * 0.08f))
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.Center) {
            FilterChip(selected = !crossMode, onClick = { crossMode = false }, label = { Text("Fill") }, leadingIcon = { Icon(Icons.Rounded.Stop, contentDescription = null) })
            Spacer(Modifier.size(10.dp))
            FilterChip(selected = crossMode, onClick = { crossMode = true }, label = { Text("Mark ✕") }, leadingIcon = { Icon(Icons.Rounded.Close, contentDescription = null) })
        }
    }
}

// ------------------------------------------------------------------------------------------------
// Memory Grid
// ------------------------------------------------------------------------------------------------

@Composable
fun MemoryBoard(p: MemoryPuzzle, s: MemoryState, ctx: BoardContext, modifier: Modifier) {
    val palette = LocalBoardPalette.current
    val latest by rememberUpdatedState(s)
    val c by rememberUpdatedState(ctx)
    var showing by remember(p) { mutableIntStateOf(if (s.recalling) -2 else -1) } // -1 all, k = k-th of a sequence, -2 hidden
    LaunchedEffect(p, s.recalling) {
        if (s.recalling) return@LaunchedEffect
        // Waits while the tutorial is open or the game is paused, so the pattern is never missed.
        pausableDelay(500) { c.enabled }
        if (p.ordered) {
            for (k in p.pattern.indices) {
                showing = k
                pausableDelay(p.showMillis.toLong()) { c.enabled }
            }
        } else {
            showing = -1
            pausableDelay(p.showMillis.toLong()) { c.enabled }
        }
        showing = -2
        c.vm.commit(MemoryRules.startRecall(latest))
    }
    val lastWrong = s.wrong.lastOrNull()
    val shake = remember { Animatable(0f) }
    LaunchedEffect(s.wrong.size) {
        if (s.wrong.isNotEmpty()) {
            shake.snapTo(1f)
            shake.animateTo(0f, tween(400))
        }
    }
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                when {
                    !s.recalling -> if (p.ordered) "Watch the order…" else "Memorise the lit cells…"
                    p.ordered -> "Tap them in order: ${s.found.size}/${p.pattern.size}"
                    else -> "Tap every lit cell: ${s.found.size}/${p.pattern.size}"
                },
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            repeat(p.lives) { i ->
                Icon(Icons.Rounded.Favorite, contentDescription = null, tint = if (i < p.lives - s.wrong.size) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.size(20.dp))
            }
        }
        BoardFrame(p.size.toFloat(), p.size.toFloat(), Modifier.weight(1f).graphicsLayer { translationX = shake.value * 18f * sin(shake.value * 20f) }) { m ->
            Canvas(
                m.pointerInput(p) {
                    detectTapGestures { o ->
                        if (!c.enabled || !latest.recalling) return@detectTapGestures
                        val cell = tapCell(o, p.size, p.size, size.width, size.height)
                        val base = latest
                        val next = MemoryRules.tap(p, base, cell)
                        if (next === base) return@detectTapGestures
                        c.vm.commit(next)
                        c.feedback(if (next.wrong.size > base.wrong.size) Feedback.ERROR else Feedback.PLACE, 0.8f + 0.05f * next.found.size)
                    }
                },
            ) {
                val n = p.size
                val cw = size.width / n
                val accent = palette.logic
                for (i in 0 until n * n) {
                    val x = (i % n) * cw + cw * 0.07f
                    val y = (i / n) * cw + cw * 0.07f
                    val litNow = when {
                        showing == -1 -> i in p.pattern
                        showing >= 0 -> p.pattern[showing] == i
                        else -> false
                    }
                    val color = when {
                        litNow -> accent
                        i in s.found -> accent.copy(alpha = 0.75f)
                        i == lastWrong -> palette.bad.copy(alpha = 0.7f)
                        i in s.wrong -> palette.bad.copy(alpha = 0.25f)
                        else -> palette.cell
                    }
                    drawRoundRect(color, Offset(x, y), Size(cw * 0.86f, cw * 0.86f), CornerRadius(cw * 0.18f, cw * 0.18f))
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------
// Pattern Logic
// ------------------------------------------------------------------------------------------------

private fun DrawScope.drawFigure(f: Figure, topLeft: Offset, box: Float, ink: Color) {
    val color = listOf(Color(0xFF7C6CF2), Color(0xFF13B8A6), Color(0xFFF5A524), Color(0xFFF2545B), Color(0xFF2F80ED))[f.color % 5]
    val count = f.count + 1
    val positions = when (count) {
        1 -> listOf(Offset(0.5f, 0.5f))
        2 -> listOf(Offset(0.28f, 0.5f), Offset(0.72f, 0.5f))
        3 -> listOf(Offset(0.5f, 0.27f), Offset(0.27f, 0.72f), Offset(0.73f, 0.72f))
        else -> listOf(Offset(0.28f, 0.28f), Offset(0.72f, 0.28f), Offset(0.28f, 0.72f), Offset(0.72f, 0.72f))
    }
    val r = box * if (count == 1) 0.3f else 0.17f
    for (pos in positions) {
        val center = Offset(topLeft.x + pos.x * box, topLeft.y + pos.y * box)
        val path = shapePath(f.shape, center, r)
        rotate(f.rotation * 45f, center) {
            when (f.fill) {
                0 -> drawPath(path, color)
                1 -> drawPath(path, color, style = Stroke(r * 0.22f))
                else -> {
                    drawPath(path, color, style = Stroke(r * 0.18f))
                    clipPath(path) {
                        var k = -2f
                        while (k <= 2f) {
                            drawLine(color, Offset(center.x + k * r, center.y - 2 * r), Offset(center.x + k * r + 2 * r, center.y + 2 * r), r * 0.14f)
                            k += 0.45f
                        }
                    }
                }
            }
        }
    }
}

private fun shapePath(shape: Int, c: Offset, r: Float): Path {
    val path = Path()
    fun polygon(points: Int, rotation: Double, radius: (Int) -> Float) {
        for (i in 0 until points) {
            val a = rotation + 2 * PI * i / points
            val pt = Offset(c.x + (cos(a) * radius(i)).toFloat(), c.y + (sin(a) * radius(i)).toFloat())
            if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
        }
        path.close()
    }
    when (shape) {
        0 -> path.addOval(androidx.compose.ui.geometry.Rect(c.x - r, c.y - r, c.x + r, c.y + r))
        1 -> path.addRect(androidx.compose.ui.geometry.Rect(c.x - r * 0.88f, c.y - r * 0.88f, c.x + r * 0.88f, c.y + r * 0.88f))
        2 -> polygon(3, -PI / 2) { r * 1.1f }
        3 -> polygon(4, -PI / 2) { r * 1.1f }
        4 -> polygon(6, 0.0) { r }
        else -> polygon(10, -PI / 2) { i -> if (i % 2 == 0) r * 1.15f else r * 0.5f }
    }
    return path
}

@Composable
fun PatternBoard(p: PatternPuzzle, s: PatternState, ctx: BoardContext, modifier: Modifier) {
    val palette = LocalBoardPalette.current
    val c by rememberUpdatedState(ctx)
    val latest by rememberUpdatedState(s)
    val solved = PatternRules.isSolved(p, s)
    Column(modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (p.kind == "matrix") "Which figure completes the grid?" else "What comes next?", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            repeat(p.lives) { i ->
                Icon(Icons.Rounded.Favorite, contentDescription = null, tint = if (i < p.lives - s.wrong.size) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.size(18.dp))
            }
        }
        if (p.kind == "matrix") {
            BoardFrame(3f, 3f, Modifier.weight(1f)) { m ->
                Canvas(m) {
                    val cw = size.width / 3
                    for (i in 0 until 9) {
                        val tl = Offset((i % 3) * cw, (i / 3) * cw)
                        drawRoundRect(palette.cell, tl + Offset(cw * 0.04f, cw * 0.04f), Size(cw * 0.92f, cw * 0.92f), CornerRadius(cw * 0.12f, cw * 0.12f))
                        if (i < 8 || solved) {
                            drawFigure(p.cells[i], tl + Offset(cw * 0.08f, cw * 0.08f), cw * 0.84f, palette.ink)
                        } else {
                            drawRoundRect(palette.accent, tl + Offset(cw * 0.12f, cw * 0.12f), Size(cw * 0.76f, cw * 0.76f), CornerRadius(cw * 0.12f, cw * 0.12f), style = Stroke(cw * 0.03f))
                        }
                    }
                }
            }
        } else {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                // Wraps onto a second line when long terms don't fit the width.
                FlowRow(
                    Modifier.testTag("board").recordInto(LocalBoardRecorder.current),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    (p.terms.map { it.toString() } + if (solved) p.numberOptions[p.answer].toString() else "?").forEach { t ->
                        Box(
                            Modifier.clip(RoundedCornerShape(14.dp)).background(if (t == "?") MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
                                .padding(horizontal = 12.dp, vertical = 14.dp),
                        ) { Text(t, style = MaterialTheme.typography.titleLarge.merge(Numeric)) }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        val perRow = if (p.optionCount <= 4) 2 else if (p.optionCount <= 6) 3 else 4
        val rows = (0 until p.optionCount).chunked(perRow)
        Column(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { o ->
                        val wrong = o in s.wrong
                        val gone = o in s.eliminated
                        val right = solved && o == p.answer
                        val border = when {
                            right -> palette.good
                            wrong -> palette.bad
                            else -> Color.Transparent
                        }
                        Box(
                            Modifier.weight(1f).then(if (p.kind == "matrix") Modifier.aspectRatio(1f) else Modifier.height(56.dp))
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = if (gone || wrong) 0.45f else 1f))
                                .border(2.dp, border, RoundedCornerShape(16.dp))
                                .clickable(enabled = !gone && !wrong && !solved && c.enabled) {
                                    val base = latest
                                    val next = PatternRules.choose(p, base, o)
                                    if (next === base) return@clickable
                                    c.vm.commit(next)
                                    c.feedback(if (next.wrong.size > base.wrong.size) Feedback.ERROR else Feedback.CONNECT)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (p.kind == "matrix") {
                                Canvas(Modifier.fillMaxSize().padding(8.dp).graphicsLayer { alpha = if (gone || wrong) 0.35f else 1f }) {
                                    drawFigure(p.figureOptions[o], Offset.Zero, size.minDimension, palette.ink)
                                }
                            } else {
                                Text(p.numberOptions[o].toString(), style = MaterialTheme.typography.titleLarge.merge(Numeric), color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (gone || wrong) 0.35f else 1f))
                            }
                        }
                    }
                    repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------
// Color Sort
// ------------------------------------------------------------------------------------------------

@Composable
fun ColorSortBoard(p: SortPuzzle, s: SortState, ctx: BoardContext, modifier: Modifier) {
    val palette = LocalBoardPalette.current
    val text = rememberTextCache()
    val latest by rememberUpdatedState(s)
    val c by rememberUpdatedState(ctx)
    var selected by remember(p) { mutableIntStateOf(-1) }
    val tubes = s.tubes.size
    val perRow = if (tubes <= 6) tubes else (tubes + 1) / 2
    val rows = (tubes + perRow - 1) / perRow
    // Each tube occupies a 1 × (capacity + 1.4) slot.
    val slotH = p.capacity + 1.6f
    BoardFrame(perRow.toFloat(), rows * slotH, modifier, framed = false) { m ->
        Canvas(
            m.pointerInput(p) {
                detectTapGestures { o ->
                    if (!c.enabled) return@detectTapGestures
                    val unit = size.width.toFloat() / perRow
                    val col = floor(o.x / unit).toInt().coerceIn(0, perRow - 1)
                    val row = floor(o.y / (unit * slotH)).toInt().coerceIn(0, rows - 1)
                    val tube = row * perRow + col
                    if (tube >= tubes) return@detectTapGestures
                    val sel = selected
                    when {
                        sel < 0 -> if (latest.tubes[tube].isNotEmpty()) {
                            selected = tube
                            c.feedback(Feedback.TAP)
                        }
                        sel == tube -> selected = -1
                        else -> {
                            val base = latest
                            val next = SortRules.pour(p, base, sel, tube)
                            if (next.moves > base.moves) {
                                c.vm.commit(next)
                                val t = next.tubes[tube]
                                val full = t.size == p.capacity && t.all { it == t[0] }
                                c.feedback(if (full) Feedback.CONNECT else Feedback.PLACE)
                                selected = -1
                            } else {
                                c.feedback(Feedback.ERROR)
                                selected = if (latest.tubes[tube].isNotEmpty()) tube else -1
                            }
                        }
                    }
                }
            },
        ) {
            val unit = size.width / perRow
            for (t in 0 until tubes) {
                val col = t % perRow
                val row = t / perRow
                val lift = if (t == selected) unit * 0.35f else 0f
                val x = col * unit + unit * 0.18f
                val w = unit * 0.64f
                val top = row * unit * slotH + unit * 0.6f
                val h = unit * p.capacity
                val tube = s.tubes[t]
                val full = tube.size == p.capacity && tube.all { it == tube[0] }
                drawRoundRect(palette.cell, Offset(x - unit * 0.05f, top - unit * 0.1f), Size(w + unit * 0.1f, h + unit * 0.2f), CornerRadius(w / 2, w / 2))
                drawRoundRect(if (full) palette.good else palette.line, Offset(x - unit * 0.05f, top - unit * 0.1f), Size(w + unit * 0.1f, h + unit * 0.2f), CornerRadius(w / 2, w / 2), style = Stroke(unit * 0.05f))
                tube.forEachIndexed { k, color ->
                    val isTopRun = t == selected && (k until tube.size).all { tube[it] == tube.last() }
                    val y = top + h - (k + 1) * unit + unit * 0.06f - if (isTopRun) lift else 0f
                    drawRoundRect(pieceColor(color), Offset(x + unit * 0.04f, y), Size(w - unit * 0.08f, unit * 0.88f), CornerRadius(unit * 0.22f, unit * 0.22f))
                    if (c.settings.colorBlind) drawTextCentered(text, ('A' + color).toString(), Offset(x + w / 2, y + unit * 0.44f), unit * 0.36f, Color.White, FontWeight.Bold)
                }
                if (t in c.hintCells) drawRoundRect(palette.accent, Offset(x - unit * 0.1f, top - unit * 0.15f), Size(w + unit * 0.2f, h + unit * 0.3f), CornerRadius(w / 2, w / 2), style = Stroke(unit * 0.06f))
            }
        }
    }
}
