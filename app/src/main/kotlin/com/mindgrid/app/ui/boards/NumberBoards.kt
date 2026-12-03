package com.mindgrid.app.ui.boards

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mindgrid.app.audio.Feedback
import com.mindgrid.app.ui.theme.LocalBoardPalette
import com.mindgrid.app.ui.theme.Numeric
import com.mindgrid.app.ui.theme.pieceColor
import com.mindgrid.engine.game2048.Puzzle2048
import com.mindgrid.engine.game2048.Rules2048
import com.mindgrid.engine.game2048.State2048
import com.mindgrid.engine.numberpath.SumPathPuzzle
import com.mindgrid.engine.numberpath.SumPathRules
import com.mindgrid.engine.numberpath.SumPathState
import com.mindgrid.engine.patches.PatchShape
import com.mindgrid.engine.patches.PatchStatus
import com.mindgrid.engine.patches.PatchesPuzzle
import com.mindgrid.engine.patches.PatchesRules
import com.mindgrid.engine.patches.PatchesState
import com.mindgrid.engine.patches.Rect
import com.mindgrid.engine.sudoku.SudokuPuzzle
import com.mindgrid.engine.sudoku.SudokuRules
import com.mindgrid.engine.sudoku.SudokuState
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.ln

// ------------------------------------------------------------------------------------------------
// Sudoku (Mini and Classic)
// ------------------------------------------------------------------------------------------------

@Composable
fun SudokuBoard(p: SudokuPuzzle, s: SudokuState, ctx: BoardContext, modifier: Modifier) {
    val palette = LocalBoardPalette.current
    val text = rememberTextCache()
    val c by rememberUpdatedState(ctx)
    val latest by rememberUpdatedState(s)
    var selected by remember(p) { mutableIntStateOf(p.givens.indexOfFirst { it == 0 }) }
    var notesMode by remember(p) { mutableStateOf(false) }
    val n = p.layout.size
    val conflicts = remember(s) { SudokuRules.conflicts(p, s) }
    val grid: @Composable (Modifier) -> Unit = { m ->
        Canvas(
            m.pointerInput(p) {
                detectTapGestures { o ->
                    val cell = (floor(o.y / (size.height / n.toFloat())).toInt().coerceIn(0, n - 1)) * n + floor(o.x / (size.width / n.toFloat())).toInt().coerceIn(0, n - 1)
                    selected = cell
                    c.feedback(Feedback.TAP)
                }
            },
        ) {
            val cw = size.width / n
            // No selection on a finished (or paused) board: it isn't part of the solution, and the share
            // picture shows this board.
            val sel = if (c.enabled) selected else -1
            val selValue = if (sel >= 0) SudokuRules.valueAt(p, s, sel) else 0
            for (i in 0 until n * n) {
                val r = i / n
                val col = i % n
                val related = sel >= 0 && (r == sel / n || col == sel % n || p.layout.boxOf[i] == p.layout.boxOf[sel])
                val v = SudokuRules.valueAt(p, s, i)
                val bg = when {
                    i == sel -> palette.accent.copy(alpha = 0.32f)
                    v != 0 && v == selValue -> palette.accent.copy(alpha = 0.16f)
                    related -> palette.accent.copy(alpha = 0.07f)
                    p.layout.diagonals && (r == col || r + col == n - 1) -> palette.number.copy(alpha = 0.1f)
                    else -> Color.Transparent
                }
                if (bg != Color.Transparent) drawRect(bg, Offset(col * cw, r * cw), Size(cw, cw))
                if (conflicts[i]) drawRect(palette.bad.copy(alpha = 0.16f), Offset(col * cw, r * cw), Size(cw, cw))
                val center = Offset(col * cw + cw / 2, r * cw + cw / 2)
                if (v != 0) {
                    val given = p.givens[i] != 0
                    val color = when {
                        given -> palette.ink
                        conflicts[i] || v != p.solution[i] -> palette.bad
                        else -> palette.accent
                    }
                    drawTextCentered(text, v.toString(), center, cw * 0.52f, color, if (given) FontWeight.SemiBold else FontWeight.Medium)
                } else if (s.notes[i] != 0) {
                    val cols = if (n == 4) 2 else 3
                    val rows = (n + cols - 1) / cols
                    for (d in 1..n) {
                        if (s.notes[i] and (1 shl d) == 0) continue
                        val k = d - 1
                        val nx = col * cw + cw * ((k % cols) + 0.5f) / cols
                        val ny = r * cw + cw * ((k / cols) + 0.5f) / rows
                        drawTextCentered(text, d.toString(), Offset(nx, ny), cw * 0.22f, palette.muted, FontWeight.Medium)
                    }
                }
            }
            // Grid lines: thin for cells, thick for boxes.
            for (k in 0..n) {
                val thickV = k % p.layout.boxCols == 0
                val thickH = k % p.layout.boxRows == 0
                drawLine(if (thickV) palette.ink else palette.line, Offset(k * cw, 0f), Offset(k * cw, size.height), if (thickV) cw * 0.05f else cw * 0.015f)
                drawLine(if (thickH) palette.ink else palette.line, Offset(0f, k * cw), Offset(size.width, k * cw), if (thickH) cw * 0.05f else cw * 0.015f)
            }
            for (h in c.hintCells) drawRect(palette.number, Offset((h % n) * cw, (h / n) * cw), Size(cw, cw), style = Stroke(cw * 0.07f))
        }
    }
    val notesAndErase: @Composable RowScope.() -> Unit = {
        FilterChip(selected = notesMode, onClick = { notesMode = !notesMode }, label = { Text("Notes") }, leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) })
        FilterChip(selected = false, onClick = {
            c.vm.commit(SudokuRules.autoNotes(p, latest))
            c.feedback(Feedback.TAP)
        }, label = { Text("Auto notes") }, leadingIcon = { Icon(Icons.Rounded.AutoFixHigh, contentDescription = null) })
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickable {
                val sel = selected
                if (sel >= 0) {
                    c.vm.commit(SudokuRules.erase(p, latest, sel))
                    c.feedback(Feedback.REMOVE)
                }
            }.padding(horizontal = 14.dp, vertical = 8.dp),
        ) { Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = "Erase") }
    }
    val keypad: @Composable (perRow: Int, keyAspect: Float) -> Unit = { perRow, keyAspect ->
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            (1..n).chunked(perRow).forEach { rowDigits ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    rowDigits.forEach { d ->
                        val remaining = n - (0 until n * n).count { SudokuRules.valueAt(p, s, it) == d }
                        Box(
                            Modifier.weight(1f).aspectRatio(keyAspect).testTag("digit-$d").clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .clickable(enabled = remaining > 0 || notesMode) {
                                    val sel = selected
                                    if (sel < 0 || !c.enabled) return@clickable
                                    if (notesMode) {
                                        c.vm.commit(SudokuRules.toggleNote(p, latest, sel, d))
                                        c.feedback(Feedback.TAP)
                                    } else {
                                        val next = SudokuRules.place(p, latest, sel, d)
                                        c.vm.commit(next)
                                        c.feedback(if (next.mistakes > latest.mistakes) Feedback.ERROR else Feedback.PLACE, 0.8f + d * 0.05f)
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(d.toString(), style = MaterialTheme.typography.headlineSmall.merge(Numeric), color = if (remaining > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
                                Text(if (remaining > 0) "$remaining" else "✓", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    // Keeps the keys of a short last row the same width as the others.
                    repeat(perRow - rowDigits.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        if (maxWidth > maxHeight * 1.25f) {
            // Landscape and wide screens: the grid fills the height, the keypad sits beside it.
            val keypadWidth = minOf(maxWidth * 0.42f, 320.dp)
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                BoardFrame(n.toFloat(), n.toFloat(), Modifier.weight(1f).fillMaxHeight()) { m -> grid(m) }
                Column(Modifier.width(keypadWidth).padding(end = 12.dp), verticalArrangement = Arrangement.Center) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { notesAndErase() }
                    Spacer(Modifier.height(8.dp))
                    keypad(if (n == 4) 2 else 3, 1.4f)
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                BoardFrame(n.toFloat(), n.toFloat(), Modifier.weight(1f)) { m -> grid(m) }
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    notesAndErase()
                }
                Spacer(Modifier.height(8.dp))
                Box(Modifier.padding(horizontal = 12.dp)) { keypad(n, 0.8f) }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------
// Number Path (sum path)
// ------------------------------------------------------------------------------------------------

@Composable
fun NumberPathBoard(p: SumPathPuzzle, s: SumPathState, ctx: BoardContext, modifier: Modifier) {
    val palette = LocalBoardPalette.current
    val text = rememberTextCache()
    val latest by rememberUpdatedState(s)
    val c by rememberUpdatedState(ctx)
    val stroke = remember(p) { StrokeHolder<SumPathState>() }
    val pulse by rememberPulse()
    val sum = SumPathRules.sum(p, s.path)
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Text("Sum ", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("$sum", style = MaterialTheme.typography.headlineSmall.merge(Numeric), color = if (sum > p.target && p.values.all { it >= 0 }) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            Text(" / ${p.target}", style = MaterialTheme.typography.headlineSmall.merge(Numeric))
            if (p.stars.isNotEmpty()) Text("   ★ ${s.path.count { it in p.stars }}/${p.stars.size}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.tertiary)
        }
        BoardFrame(p.w.toFloat(), p.h.toFloat(), Modifier.weight(1f)) { m ->
            Canvas(
                m.cellDrag(
                    key = p, cols = p.w, rows = p.h,
                    onDown = { cell ->
                        if (!c.enabled) return@cellDrag
                        c.vm.beginStroke()
                        val base = latest
                        val next = if (cell == p.start) SumPathRules.enter(p, base.copy(path = IntArray(0)), cell) else SumPathRules.enter(p, base, cell)
                        stroke.work = next
                        if (next !== base) {
                            c.vm.preview(next)
                            c.feedback(Feedback.TAP)
                        }
                    },
                    onMove = { cell ->
                        val work = stroke.work ?: return@cellDrag
                        val next = SumPathRules.enter(p, work, cell)
                        if (next === work) return@cellDrag
                        stroke.work = next
                        c.vm.preview(next)
                        if (next.mistakes > work.mistakes) c.feedback(Feedback.ERROR)
                        else if (next.path.size > work.path.size) c.feedback(Feedback.STEP, 0.7f + 0.03f * next.path.size)
                    },
                    onUp = {
                        stroke.work = null
                        c.vm.endStroke()
                    },
                ),
            ) {
                val cw = size.width / p.w
                val ch = size.height / p.h
                drawCellBase(p.w, p.h, cw, ch, palette) { p.blocked[it] }
                for (i in 0 until p.w * p.h) if (p.blocked[i]) drawBlockedCell(i, p.w, cw, ch, palette)
                val accent = palette.number
                val on = s.path.toSet()
                for (cell in on) {
                    drawRoundRect(accent.copy(alpha = 0.25f), Offset((cell % p.w) * cw + cw * 0.05f, (cell / p.w) * ch + ch * 0.05f), Size(cw * 0.9f, ch * 0.9f), CornerRadius(cw * 0.2f, cw * 0.2f))
                }
                if (s.path.size >= 2) drawPath(polyline(s.path, p.w, cw, ch), accent.copy(alpha = 0.7f), style = Stroke(cw * 0.12f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                for (i in 0 until p.w * p.h) {
                    if (p.blocked[i]) continue
                    val center = cellCenter(i, p.w, cw, ch)
                    if (i == p.start || i == p.end) {
                        drawRoundRect(if (i == p.start) palette.good else palette.accent, Offset((i % p.w) * cw + cw * 0.08f, (i / p.w) * ch + ch * 0.08f), Size(cw * 0.84f, ch * 0.84f), CornerRadius(cw * 0.22f, cw * 0.22f), style = Stroke(cw * 0.07f))
                    }
                    if (i in p.stars) drawTextCentered(text, "★", center + Offset(cw * 0.27f, -ch * 0.27f), cw * 0.22f, palette.number, FontWeight.Bold)
                    drawTextCentered(text, p.values[i].toString(), center, cw * 0.4f, if (i in on) palette.ink else palette.ink.copy(alpha = 0.85f), FontWeight.SemiBold)
                    if (i == p.start) drawTextCentered(text, "START", center + Offset(0f, ch * 0.32f), cw * 0.13f, palette.good, FontWeight.Bold)
                    if (i == p.end) drawTextCentered(text, "GOAL", center + Offset(0f, ch * 0.32f), cw * 0.13f, palette.accent, FontWeight.Bold)
                }
                drawHintCells(c.hintCells, p.w, cw, ch, palette.accent, pulse)
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------
// 2048
// ------------------------------------------------------------------------------------------------

private fun tileColor(value: Int, dark: Boolean): Color {
    if (value == 0) return Color.Transparent
    val k = (ln(value.toDouble()) / ln(2.0)).toInt()
    val ramp = listOf(
        Color(0xFFEDE6DA), Color(0xFFE8DCC4), Color(0xFFF3B27A), Color(0xFFF59563), Color(0xFFF67C5F), Color(0xFFF65E3B),
        Color(0xFFEDCF72), Color(0xFFEDCC61), Color(0xFFEDC850), Color(0xFFEDC53F), Color(0xFFEDC22E), Color(0xFF7C6CF2), Color(0xFF5B4BD6),
    )
    val base = ramp[(k - 1).coerceIn(0, ramp.lastIndex)]
    return if (dark && k <= 2) Color(0xFF3A3F4A) else base
}

@Composable
fun Game2048Board(p: Puzzle2048, s: State2048, ctx: BoardContext, modifier: Modifier) {
    val palette = LocalBoardPalette.current
    val text = rememberTextCache()
    val latest by rememberUpdatedState(s)
    val c by rememberUpdatedState(ctx)
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Goal ${p.target}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Text("Score ${s.score}", style = MaterialTheme.typography.titleMedium.merge(Numeric))
        }
        BoardFrame(p.size.toFloat(), p.size.toFloat(), Modifier.weight(1f)) { m ->
            Canvas(
                m.pointerInput(p) {
                    var total = Offset.Zero
                    detectDragGestures(
                        onDragStart = { _ -> total = Offset.Zero },
                        onDragEnd = {
                            if (!c.enabled) return@detectDragGestures
                            val min = size.width * 0.06f
                            if (abs(total.x) < min && abs(total.y) < min) return@detectDragGestures
                            val dir = if (abs(total.x) > abs(total.y)) (if (total.x > 0) 1 else 3) else (if (total.y > 0) 2 else 0)
                            val next = Rules2048.swipe(p, latest, dir)
                            if (next.moveIndex != latest.moveIndex) {
                                c.vm.commit(next)
                                val merged = next.score > latest.score
                                c.feedback(if (merged) Feedback.PLACE else Feedback.STEP, if (merged) 1.1f else 0.9f)
                            } else {
                                c.feedback(Feedback.ERROR)
                            }
                        },
                    ) { change, amount ->
                        change.consume()
                        total += amount
                    }
                },
            ) {
                val n = p.size
                val cw = size.width / n
                val gap = cw * 0.06f
                for (i in 0 until n * n) {
                    val x = (i % n) * cw + gap
                    val y = (i / n) * cw + gap
                    val v = s.tiles[i]
                    if (p.blocked[i]) {
                        drawBlockedCell(i, n, cw, cw, palette)
                        continue
                    }
                    drawRoundRect(palette.cell, Offset(x, y), Size(cw - 2 * gap, cw - 2 * gap), CornerRadius(cw * 0.14f, cw * 0.14f))
                    if (v == 0) continue
                    drawRoundRect(tileColor(v, palette.dark), Offset(x, y), Size(cw - 2 * gap, cw - 2 * gap), CornerRadius(cw * 0.14f, cw * 0.14f))
                    val digits = v.toString().length
                    val fs = cw * when (digits) {
                        1, 2 -> 0.42f
                        3 -> 0.34f
                        4 -> 0.27f
                        else -> 0.22f
                    }
                    val ink = if (v <= 4 && !palette.dark) Color(0xFF5F5548) else Color.White
                    drawTextCentered(text, v.toString(), Offset(x + (cw - 2 * gap) / 2, y + (cw - 2 * gap) / 2), fs, ink, FontWeight.Bold)
                }
            }
        }
        Text("Swipe to move the tiles", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp))
    }
}

// ------------------------------------------------------------------------------------------------
// Patches
// ------------------------------------------------------------------------------------------------

@Composable
fun PatchesBoard(p: PatchesPuzzle, s: PatchesState, ctx: BoardContext, modifier: Modifier) {
    val palette = LocalBoardPalette.current
    val text = rememberTextCache()
    val latest by rememberUpdatedState(s)
    val c by rememberUpdatedState(ctx)
    var dragStart by remember(p) { mutableIntStateOf(-1) }
    var dragEnd by remember(p) { mutableIntStateOf(-1) }
    val pulse by rememberPulse()
    BoardFrame(p.w.toFloat(), p.h.toFloat(), modifier) { m ->
        Canvas(
            m.pointerInput(p) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val cw = size.width.toFloat() / p.w
                    val ch = size.height.toFloat() / p.h
                    fun cellOf(o: Offset): Int {
                        val col = floor(o.x / cw).toInt().coerceIn(0, p.w - 1)
                        val row = floor(o.y / ch).toInt().coerceIn(0, p.h - 1)
                        return row * p.w + col
                    }
                    val start = cellOf(down.position)
                    if (!c.enabled) return@awaitEachGesture
                    dragStart = start
                    dragEnd = start
                    var moved = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val cell = cellOf(change.position)
                        if (cell != dragEnd) {
                            dragEnd = cell
                            moved = true
                            c.feedback(Feedback.STEP, 1f)
                        }
                        change.consume()
                    }
                    val a = dragStart
                    val b = dragEnd
                    dragStart = -1
                    dragEnd = -1
                    val base = latest
                    if (!moved && a == b && PatchesRules.patchAt(p, base, a) != null) {
                        c.vm.commit(PatchesRules.removeAt(p, base, a))
                        c.feedback(Feedback.REMOVE)
                    } else {
                        val next = PatchesRules.draw(p, base, a, b)
                        if (next !== base) {
                            c.vm.commit(next)
                            val rect = Rect.spanning(a, b, p.w)
                            c.feedback(if (PatchesRules.status(p, rect) == PatchStatus.VALID) Feedback.CONNECT else Feedback.PLACE)
                        } else {
                            c.feedback(Feedback.ERROR)
                        }
                    }
                }
            },
        ) {
            val cw = size.width / p.w
            val ch = size.height / p.h
            drawCellBase(p.w, p.h, cw, ch, palette) { p.blocked[it] }
            for (i in 0 until p.w * p.h) if (p.blocked[i]) drawBlockedCell(i, p.w, cw, ch, palette)
            fun drawPatch(rect: Rect, color: Color, fillAlpha: Float, dashed: Boolean = false) {
                val x = rect.left * cw + cw * 0.06f
                val y = rect.top * ch + ch * 0.06f
                val w = rect.width * cw - cw * 0.12f
                val h = rect.height * ch - ch * 0.12f
                drawRoundRect(color.copy(alpha = fillAlpha), Offset(x, y), Size(w, h), CornerRadius(cw * 0.22f, cw * 0.22f))
                drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(cw * 0.22f, cw * 0.22f), style = Stroke(if (dashed) cw * 0.04f else cw * 0.07f))
            }
            for (rect in s.patches) {
                val status = PatchesRules.status(p, rect)
                val clueCell = rect.cells(p.w).firstOrNull { p.clueAt[it] >= 0 }
                val color = when (status) {
                    PatchStatus.VALID -> pieceColor(p.clueAt[clueCell!!])
                    else -> palette.bad
                }
                drawPatch(rect, color, if (status == PatchStatus.VALID) 0.28f else 0.14f)
            }
            if (dragStart >= 0 && dragEnd >= 0) {
                val rect = Rect.spanning(dragStart, dragEnd, p.w)
                val ok = PatchesRules.status(p, rect) == PatchStatus.VALID
                drawPatch(rect, if (ok) palette.good else palette.accent, 0.18f, dashed = true)
                drawTextCentered(text, "${rect.width}×${rect.height}", Offset((rect.left + rect.width / 2f) * cw, rect.top * ch + ch * 0.18f), cw * 0.22f, palette.ink, FontWeight.Bold)
            }
            for ((k, clue) in p.clues.withIndex()) {
                val center = cellCenter(clue.cell, p.w, cw, ch)
                val color = pieceColor(k)
                // Shape icon.
                val iw = when (clue.shape) {
                    PatchShape.SQUARE -> 0.36f
                    PatchShape.WIDE -> 0.5f
                    PatchShape.TALL -> 0.26f
                    PatchShape.ANY -> 0.4f
                }
                val ih = when (clue.shape) {
                    PatchShape.SQUARE -> 0.36f
                    PatchShape.WIDE -> 0.26f
                    PatchShape.TALL -> 0.5f
                    PatchShape.ANY -> 0.4f
                }
                val tl = Offset(center.x - cw * iw / 2, center.y - ch * ih / 2)
                if (clue.shape == PatchShape.ANY) {
                    drawCircle(color, cw * 0.24f, center, style = Stroke(cw * 0.05f))
                } else {
                    drawRoundRect(color, tl, Size(cw * iw, ch * ih), CornerRadius(cw * 0.06f, cw * 0.06f), style = Stroke(cw * 0.05f))
                }
                drawTextCentered(text, clue.area?.toString() ?: "?", center, cw * 0.3f, palette.ink, FontWeight.Bold)
            }
            drawHintCells(c.hintCells, p.w, cw, ch, palette.accent, pulse)
        }
    }
}
