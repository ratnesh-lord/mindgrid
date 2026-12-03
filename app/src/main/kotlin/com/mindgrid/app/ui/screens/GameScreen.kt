package com.mindgrid.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mindgrid.app.audio.Feedback
import com.mindgrid.app.data.Xp
import com.mindgrid.app.game.FinishInfo
import com.mindgrid.app.game.GameUi
import com.mindgrid.app.game.GameViewModel
import com.mindgrid.app.game.HINTS_PER_PUZZLE
import com.mindgrid.app.game.PlayRequest
import com.mindgrid.app.game.ToastKind
import com.mindgrid.app.ui.LocalContainer
import com.mindgrid.app.ui.LocalNavigator
import com.mindgrid.app.ui.LocalSettings
import com.mindgrid.app.ui.boards.BoardContext
import com.mindgrid.app.ui.boards.LocalBoardRecorder
import com.mindgrid.app.ui.boards.PuzzleBoard
import com.mindgrid.app.ui.components.LinearMeter
import com.mindgrid.app.ui.components.Pill
import com.mindgrid.app.ui.components.SoftCard
import com.mindgrid.app.ui.components.TierBadge
import com.mindgrid.app.ui.components.formatTime
import com.mindgrid.app.ui.nav.Screen
import com.mindgrid.app.ui.share.ResultShare
import com.mindgrid.app.ui.share.resultCard
import com.mindgrid.app.ui.share.shareColors
import com.mindgrid.app.ui.share.shareText
import com.mindgrid.app.ui.theme.LocalBoardPalette
import com.mindgrid.app.ui.theme.Numeric
import com.mindgrid.app.ui.theme.pieceColor
import com.mindgrid.engine.catalog.GameMode
import com.mindgrid.engine.queens.QueensExplainer
import com.mindgrid.engine.queens.QueensPuzzle
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun GameScreen(request: PlayRequest) {
    val container = LocalContainer.current
    val nav = LocalNavigator.current
    val settings = LocalSettings.current
    val vm: GameViewModel = viewModel(key = "game:$request") { GameViewModel(container, request) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    val view = LocalView.current
    val context = LocalContext.current

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { vm.onForeground(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onForeground(true) }

    val play: (Feedback, Float) -> Unit = { event, pitch -> container.feedback.play(view, event, settings.haptics, settings.sound, pitch) }
    val finish = ui.finish
    // After a game ends the results card can be put aside to look over the finished board.
    var reviewing by rememberSaveable(finish != null) { mutableStateOf(false) }
    val onNext: (() -> Unit)? = vm.nextRequest()?.let { next -> { nav.replace(Screen.Game(next)) } }
    val controls: @Composable () -> Unit = {
        if (finish != null && reviewing) {
            ReviewBar(vm, ui, finish, onNext = onNext, onRetry = { vm.retry() }, onExit = { nav.pop() }, onResults = { reviewing = false })
        } else {
            Toolbar(vm, ui)
        }
    }
    LaunchedEffect(finish?.solved, finish != null) {
        if (finish != null) play(if (finish.solved) Feedback.WIN else Feedback.ERROR, 1f)
    }
    val toastToken = ui.toast?.token
    LaunchedEffect(toastToken) {
        if (ui.toast?.kind == ToastKind.HINT) play(Feedback.HINT, 1f)
        if (toastToken != null) {
            delay(4500)
            vm.dismissToast()
        }
    }

    // The board records what it draws, so Share can send a picture of the finished board.
    val boardRecording = rememberGraphicsLayer()
    val pictureColors = shareColors()
    val scope = rememberCoroutineScope()
    var sharing by remember { mutableStateOf(false) }
    val share: () -> Unit = share@{
        val info = finish ?: return@share
        if (sharing) return@share
        sharing = true
        val card = resultCard(vm.mode.title, ui.subtitle, info)
        val text = shareText(vm.mode.title, ui.subtitle, info)
        scope.launch {
            try {
                ResultShare.share(context, boardRecording, card, pictureColors, text)
            } finally {
                sharing = false
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            GameHeader(vm, ui, onBack = { nav.pop() }, onTutorial = { vm.showTutorial(true) })
            when {
                ui.error != null -> ErrorState(ui.error!!, onBack = { nav.pop() })
                ui.loading -> LoadingState(vm.mode)
                else -> BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val boardPane: @Composable (Modifier) -> Unit = { m ->
                        Box(m) {
                            val ctx = BoardContext(vm, settings, ui.toast, enabled = finish == null && !ui.paused && !ui.showTutorial, play = play)
                            CompositionLocalProvider(LocalBoardRecorder provides boardRecording) {
                                PuzzleBoard(ui, ctx, Modifier.fillMaxSize())
                            }
                            if (ui.paused) PausedOverlay(onResume = { vm.setPaused(false) })
                        }
                    }
                    if (maxWidth >= 560.dp && maxWidth > maxHeight * 1.2f) {
                        // Landscape and wide screens: board on the left, status and controls on the right.
                        // Both panes stay above the navigation bar.
                        Row(Modifier.fillMaxSize().navigationBarsPadding()) {
                            boardPane(Modifier.weight(1f).fillMaxHeight())
                            Column(Modifier.width(320.dp).fillMaxHeight()) {
                                StatusArea(vm, ui)
                                Spacer(Modifier.weight(1f))
                                controls()
                            }
                        }
                    } else {
                        Column(Modifier.fillMaxSize()) {
                            StatusArea(vm, ui)
                            boardPane(Modifier.weight(1f).fillMaxWidth())
                            controls()
                        }
                    }
                }
            }
        }
        if (finish != null && !reviewing) {
            FinishOverlay(
                vm = vm,
                info = finish,
                onNext = onNext,
                onRetry = { vm.retry() },
                onShare = share,
                onExit = { nav.pop() },
                onReview = { reviewing = true },
            )
        }
    }

    if (ui.showTutorial && ui.generated != null) {
        TutorialSheet(vm.mode, onDismiss = { vm.showTutorial(false) })
    }
}

@Composable
private fun GameHeader(vm: GameViewModel, ui: GameUi, onBack: () -> Unit, onTutorial: () -> Unit) {
    val elapsed by vm.elapsed.collectAsStateWithLifecycle()
    val settings = LocalSettings.current
    com.mindgrid.app.ui.components.TopBar(vm.mode.title, onBack = onBack, subtitle = ui.subtitle.ifEmpty { null }) {
        val limit = ui.generated?.info?.timeLimitSeconds
        if (limit != null) {
            val left = (limit * 1000L - elapsed).coerceAtLeast(0)
            Pill(formatTime(left), color = if (left < 10_000) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary, icon = Icons.Rounded.Timer)
        } else if (settings.showTimer && !ui.loading) {
            Text(formatTime(elapsed), style = MaterialTheme.typography.titleMedium.merge(Numeric), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = onTutorial) { Icon(Icons.AutoMirrored.Rounded.HelpOutline, contentDescription = "How to play") }
        if (!ui.loading && ui.finish == null) {
            IconButton(onClick = { vm.setPaused(!ui.paused) }) {
                Icon(if (ui.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, contentDescription = if (ui.paused) "Resume" else "Pause")
            }
        }
    }
}

/**
 * Messages (hints, new mechanics) replace the info strip above the board instead of covering the board,
 * so they never block a tap.
 */
@Composable
private fun StatusArea(vm: GameViewModel, ui: GameUi) {
    val toast = ui.toast
    LaunchedEffect(ui.newMechanics) {
        if (ui.newMechanics.isNotEmpty()) {
            delay(7000)
            vm.dismissMechanics()
        }
    }
    Box(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).animateContentSize().padding(horizontal = 16.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            toast != null -> ToastCard(toast.message, toast.kind, onDismiss = vm::dismissToast)
            ui.newMechanics.isNotEmpty() -> MechanicsBanner(ui.newMechanics, onDismiss = vm::dismissMechanics)
            else -> InfoStrip(vm, ui)
        }
    }
}

@Composable
private fun InfoStrip(vm: GameViewModel, ui: GameUi) {
    val g = ui.generated ?: return
    val state = ui.state ?: return
    val rules = vm.mode.rules
    val progress = rules.progress(g.puzzle, state)
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TierBadge(g.spec.difficulty)
            Text(g.info.variantLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text("Moves ${rules.moves(state)}", style = MaterialTheme.typography.labelMedium.merge(Numeric), color = MaterialTheme.colorScheme.onSurfaceVariant)
            val limit = g.info.moveLimit
            if (limit != null) Text("/ $limit", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val mistakes = rules.mistakes(state)
            if (mistakes > 0) Text("✕ $mistakes", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
            if (ui.hintsUsed > 0) Text("💡${ui.hintsUsed}/$HINTS_PER_PUZZLE", style = MaterialTheme.typography.labelMedium)
        }
        Spacer(Modifier.height(8.dp))
        LinearMeter(progress, color = MaterialTheme.colorScheme.primary, height = 5.dp)
    }
}

/** Undo is off where it would refund lives or a wrong answer. */
private fun undoAllowed(vm: GameViewModel, ui: GameUi): Boolean {
    val id = vm.mode.id
    if (id == "memory_grid" || id == "pattern_logic") return false
    if (id == "number_trail") {
        val info = ui.generated?.info ?: return true
        if (info.moveLimit != null || info.variantId == "memory") return false
    }
    return true
}

@Composable
private fun Toolbar(vm: GameViewModel, ui: GameUi) {
    val allowUndo = undoAllowed(vm, ui)
    var explain by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (allowUndo) {
            val limit = ui.generated?.let { vm.mode.rules.undoLimit(it.puzzle) }
            val label = if (limit != null) "Undo ${(limit - ui.undosUsed).coerceAtLeast(0)}" else "Undo"
            com.mindgrid.app.ui.components.CircleIconButton(Icons.AutoMirrored.Rounded.Undo, label, vm::undo, enabled = ui.canUndo && ui.finish == null)
            com.mindgrid.app.ui.components.CircleIconButton(Icons.AutoMirrored.Rounded.Redo, "Redo", vm::redo, enabled = ui.canRedo && ui.finish == null)
        }
        val hintsLeft = (HINTS_PER_PUZZLE - ui.hintsUsed).coerceAtLeast(0)
        com.mindgrid.app.ui.components.CircleIconButton(
            Icons.Rounded.Lightbulb, "Hint $hintsLeft", vm::hint,
            enabled = ui.finish == null && hintsLeft > 0, tint = MaterialTheme.colorScheme.tertiary,
        )
        com.mindgrid.app.ui.components.CircleIconButton(Icons.Rounded.RestartAlt, "Restart", vm::restart, enabled = ui.finish == null && allowUndo)
        if (ui.generated?.puzzle is QueensPuzzle) {
            com.mindgrid.app.ui.components.CircleIconButton(Icons.Rounded.AutoAwesome, "Explain", { explain = true })
        }
    }
    val queens = ui.generated?.puzzle as? QueensPuzzle
    if (explain && queens != null) QueensExplanationSheet(queens, onDismiss = { explain = false })
}

@Composable
private fun LoadingState(mode: GameMode) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(strokeWidth = 3.dp)
            Spacer(Modifier.height(16.dp))
            Text("Generating a fresh ${mode.title} puzzle…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Every puzzle is checked for a solution first.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ErrorState(message: String, onBack: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Something went wrong", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            Button(onClick = onBack) { Text("Go back") }
        }
    }
}

@Composable
private fun PausedOverlay(onResume: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background.copy(alpha = 0.97f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onResume),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Paused", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(4.dp))
            Text("The board is hidden while paused.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
            Button(onClick = onResume) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Resume")
            }
        }
    }
}

@Composable
private fun MechanicsBanner(items: List<String>, onDismiss: () -> Unit) {
    SoftCard(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primaryContainer, padding = androidx.compose.foundation.layout.PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("New mechanic", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                items.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.Close, contentDescription = "Dismiss") }
        }
    }
}

@Composable
private fun ToastCard(message: String, kind: ToastKind, onDismiss: () -> Unit) {
    val color = when (kind) {
        ToastKind.HINT -> MaterialTheme.colorScheme.tertiaryContainer
        ToastKind.WARN -> MaterialTheme.colorScheme.errorContainer
        ToastKind.INFO -> MaterialTheme.colorScheme.surfaceVariant
    }
    SoftCard(Modifier.fillMaxWidth(), color = color, onClick = onDismiss, padding = androidx.compose.foundation.layout.PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (kind == ToastKind.HINT) {
                Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                Spacer(Modifier.width(10.dp))
            }
            Text(message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
fun TutorialSheet(mode: GameMode, onDismiss: () -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
            Text("How to play ${mode.title}", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(6.dp))
            Text(mode.tutorial.goal, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
            TutorialSection("Rules", mode.tutorial.rules)
            TutorialSection("Controls", mode.tutorial.controls)
            TutorialSection("Tips", mode.tutorial.tips)
            Spacer(Modifier.height(16.dp))
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Let's play") }
        }
    }
}

@Composable
private fun TutorialSection(title: String, lines: List<String>) {
    if (lines.isEmpty()) return
    Spacer(Modifier.height(16.dp))
    Text(title, style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(6.dp))
    lines.forEachIndexed { i, line ->
        Row(Modifier.padding(vertical = 3.dp)) {
            Box(Modifier.padding(top = 7.dp).size(7.dp).clip(RoundedCornerShape(50)).background(pieceColor(i)))
            Spacer(Modifier.width(10.dp))
            Text(line, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun QueensExplanationSheet(puzzle: QueensPuzzle, onDismiss: () -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val explanation = remember(puzzle) { QueensExplainer.explain(puzzle) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
            Text("How this board is solved", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            if (!puzzle.unique) {
                Text(
                    "Open boards accept any arrangement where every queen has its own row, column and both diagonals. " +
                        "One solution: " + puzzle.solution.mapIndexed { r, c -> "${'A' + c}${r + 1}" }.joinToString(", ") +
                        ". Check it: the columns are all different, and so are the sums row + column and the differences row − column.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                explanation.steps.forEachIndexed { i, step ->
                    Row(Modifier.padding(vertical = 4.dp)) {
                        Text("${i + 1}.", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(28.dp))
                        Text(step.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (!explanation.complete) {
                    Text("From here the board needs trial and error; the remaining queens follow from the unique solution.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun FinishOverlay(
    vm: GameViewModel,
    info: FinishInfo,
    onNext: (() -> Unit)?,
    onRetry: () -> Unit,
    onShare: () -> Unit,
    onExit: () -> Unit,
    onReview: () -> Unit,
) {
    val palette = LocalBoardPalette.current
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (palette.dark) 0.55f else 0.35f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        if (info.solved) Confetti()
        AnimatedVisibility(true, enter = fadeIn(tween(250)) + scaleIn(tween(350), initialScale = 0.9f)) {
            SoftCard(Modifier.padding(24.dp).fillMaxWidth(), corner = 28.dp) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                    val title = when {
                        !info.solved -> info.reason ?: "Not this time"
                        info.perfect -> "Perfect!"
                        else -> listOf("Solved!", "Brilliant!", "Nicely done!", "Great work!")[(info.timeMs / 1000 % 4).toInt()]
                    }
                    Text(title, style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    if (info.solved) {
                        Row { repeat(3) { i -> Icon(Icons.Rounded.Star, contentDescription = null, tint = if (i < info.stars) Color(0xFFF5B82E) else MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.size(40.dp)) } }
                    } else {
                        Text("Give it another go. The puzzle stays the same.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        ResultStat("Time", formatTime(info.timeMs))
                        ResultStat("Moves", info.moves.toString())
                        ResultStat("Hints", info.hints.toString())
                        ResultStat("Mistakes", info.mistakes.toString())
                    }
                    val result = info.result
                    if (info.solved) {
                        Spacer(Modifier.height(14.dp))
                        Pill("+${info.xp} XP", color = MaterialTheme.colorScheme.primary, icon = Icons.Rounded.AutoAwesome)
                    }
                    if (result != null) {
                        if (result.levelAfter > result.levelBefore) {
                            Spacer(Modifier.height(8.dp))
                            Text("Level up! You're now level ${result.levelAfter} · ${Xp.title(result.levelAfter)}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
                        }
                        if (result.personalBest && result.previousBestMs != null) {
                            Spacer(Modifier.height(6.dp))
                            Text("New personal best (was ${formatTime(result.previousBestMs)})", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                        }
                        result.newAchievements.forEach { a ->
                            Spacer(Modifier.height(8.dp))
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.tertiaryContainer).padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text("Achievement unlocked: ${a.title}", style = MaterialTheme.typography.labelLarge)
                                    Text(a.description, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    if (info.solved && onNext != null) {
                        Button(onClick = onNext, modifier = Modifier.fillMaxWidth()) { Text(if (vm.request is com.mindgrid.app.game.CareerPlay) "Next level" else "New puzzle") }
                    } else if (!info.solved) {
                        Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) { Text("Try again") }
                    } else {
                        Button(onClick = onExit, modifier = Modifier.fillMaxWidth()) { Text("Done") }
                    }
                    Spacer(Modifier.height(8.dp))
                    // Narrow padding so three buttons fit side by side without the labels wrapping.
                    val padding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onExit, modifier = Modifier.weight(1f), contentPadding = padding) { Text("Back", maxLines = 1, softWrap = false) }
                        if (info.solved) {
                            OutlinedButton(onClick = onRetry, modifier = Modifier.weight(1f), contentPadding = padding) { Text("Replay", maxLines = 1, softWrap = false) }
                        }
                        FilledTonalButton(onClick = onShare, modifier = Modifier.weight(1f).testTag("share-result"), contentPadding = padding) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share", maxLines = 1, softWrap = false)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    TextButton(onClick = onReview, modifier = Modifier.testTag("view-board")) {
                        Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("View board")
                    }
                    Text("Code ${info.shareCode}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** Replaces the toolbar while the player looks over a finished board. */
@Composable
private fun ReviewBar(
    vm: GameViewModel,
    ui: GameUi,
    info: FinishInfo,
    onNext: (() -> Unit)?,
    onRetry: () -> Unit,
    onExit: () -> Unit,
    onResults: () -> Unit,
) {
    var explain by remember { mutableStateOf(false) }
    val queens = ui.generated?.puzzle as? QueensPuzzle
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            TextButton(onClick = onResults, modifier = Modifier.testTag("review-results")) {
                Icon(Icons.Rounded.EmojiEvents, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Results")
            }
            if (queens != null) {
                TextButton(onClick = { explain = true }) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Explain")
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onExit, modifier = Modifier.weight(1f).testTag("review-back")) { Text("Back") }
            when {
                info.solved && onNext != null -> Button(onClick = onNext, modifier = Modifier.weight(1f).testTag("review-next")) {
                    Text(if (vm.request is com.mindgrid.app.game.CareerPlay) "Next level" else "New puzzle")
                }
                !info.solved -> Button(onClick = onRetry, modifier = Modifier.weight(1f).testTag("review-next")) { Text("Try again") }
            }
        }
    }
    if (explain && queens != null) QueensExplanationSheet(queens, onDismiss = { explain = false })
}

@Composable
private fun ResultStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge.merge(Numeric))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A short burst of confetti behind the completion card. */
@Composable
private fun Confetti() {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(1800, easing = LinearEasing)) }
    val pieces = remember {
        val r = java.util.Random(42)
        List(70) { i -> floatArrayOf(r.nextFloat() * 6.283f, 0.4f + r.nextFloat() * 0.9f, r.nextFloat() * 360f, i.toFloat()) }
    }
    Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - progress.value * progress.value }) {
        val t = progress.value
        val origin = Offset(size.width / 2, size.height * 0.35f)
        for (p in pieces) {
            val angle = p[0]
            val speed = p[1] * size.minDimension * 0.75f
            val x = origin.x + cos(angle) * speed * t
            val y = origin.y + sin(angle) * speed * t + 900f * t * t
            val color = pieceColor(p[3].toInt())
            val s = 10f + (p[3] % 3) * 4f
            drawRect(color, Offset(x, y), Size(s, s * 0.6f))
        }
    }
}
