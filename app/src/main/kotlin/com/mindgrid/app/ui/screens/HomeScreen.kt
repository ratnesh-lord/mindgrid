package com.mindgrid.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCode
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mindgrid.app.game.CareerPlay
import com.mindgrid.app.game.DailyPlay
import com.mindgrid.app.game.FreePlay
import com.mindgrid.app.game.SharedPlay
import com.mindgrid.app.game.WeeklyPlay
import com.mindgrid.app.ui.LocalContainer
import com.mindgrid.app.ui.LocalNavigator
import com.mindgrid.app.ui.components.LinearMeter
import com.mindgrid.app.ui.components.ModeIcon
import com.mindgrid.app.ui.components.Pill
import com.mindgrid.app.ui.components.ProgressRing
import com.mindgrid.app.ui.components.SectionTitle
import com.mindgrid.app.ui.components.SoftCard
import com.mindgrid.app.ui.components.StatTile
import com.mindgrid.app.ui.nav.Screen
import com.mindgrid.app.ui.theme.LocalBoardPalette
import com.mindgrid.app.ui.theme.categoryColor
import com.mindgrid.app.ui.viewmodels.HomeViewModel
import com.mindgrid.engine.catalog.Category
import com.mindgrid.engine.catalog.GameCatalog
import com.mindgrid.engine.core.Difficulty
import java.time.LocalTime

@Composable
fun HomeScreen() {
    val container = LocalContainer.current
    val nav = LocalNavigator.current
    val palette = LocalBoardPalette.current
    val vm: HomeViewModel = viewModel { HomeViewModel(container) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    var codeDialog by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp)) {
        // Header: greeting, player level and shortcuts.
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            ProgressRing(ui.levelProgress, 56.dp, 5.dp, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.surfaceVariant) {
                Text("${ui.level}", style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                val hour = LocalTime.now().hour
                val greeting = when (hour) {
                    in 5..11 -> "Good morning"
                    in 12..17 -> "Good afternoon"
                    else -> "Good evening"
                }
                Text(if (ui.playerName.isBlank()) greeting else "$greeting, ${ui.playerName}", style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Level ${ui.level} · ${ui.title}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { nav.push(Screen.Stats) }) { Icon(Icons.Rounded.BarChart, contentDescription = "Statistics") }
            IconButton(onClick = { nav.push(Screen.Achievements) }) { Icon(Icons.Rounded.EmojiEvents, contentDescription = "Achievements") }
            IconButton(onClick = { nav.push(Screen.Settings) }) { Icon(Icons.Rounded.Settings, contentDescription = "Settings") }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("${ui.stats.currentStreak}-day streak", color = MaterialTheme.colorScheme.tertiary, icon = Icons.Rounded.LocalFireDepartment)
            Pill("${ui.stats.solved} solved", color = MaterialTheme.colorScheme.secondary, icon = Icons.Rounded.CheckCircle)
        }

        // Continue.
        val save = ui.continueGame
        if (save != null) {
            val mode = GameCatalog.modeOrNull(save.modeId)
            if (mode != null) {
                SectionTitle("Continue")
                SoftCard(Modifier.fillMaxWidth(), onClick = {
                    val request = when {
                        save.slot.startsWith("career:") -> CareerPlay(mode.id, save.levelNumber)
                        save.slot.startsWith("daily:") -> DailyPlay(mode.id, save.slot.split(":")[1].toLong())
                        save.slot.startsWith("weekly:") -> WeeklyPlay(mode.id, save.slot.split(":")[1].toLong(), save.slot.split(":")[2].toInt())
                        save.slot.startsWith("shared:") -> SharedPlay(mode.id, save.slot.removePrefix("shared:"))
                        else -> FreePlay(mode.id, Difficulty.entries[save.difficulty], save.variantId)
                    }
                    nav.push(Screen.Game(request))
                }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ModeIcon(mode.id, categoryColor(mode.category, palette), 52.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(mode.title, style = MaterialTheme.typography.titleMedium)
                            val label = if (save.levelNumber != null) "Level ${save.levelNumber} · " else ""
                            Text("$label${Difficulty.entries[save.difficulty].label} · ${(save.completion * 100).toInt()}% done", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(6.dp))
                            LinearMeter(save.completion, color = categoryColor(mode.category, palette))
                        }
                        Spacer(Modifier.width(10.dp))
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                    }
                }
            }
        }

        // Daily challenge.
        SectionTitle("Today's challenge") {
            TextButton(onClick = { nav.push(Screen.Daily) }) { Text("All dailies") }
        }
        SoftCard(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primaryContainer, onClick = { nav.push(Screen.Daily) }) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CalendarToday, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("${ui.featuredDone.size}/3 done · ${GameCatalog.dailyTier(ui.today).label} day", style = MaterialTheme.typography.titleSmall)
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ui.featured.forEach { mode ->
                        val done = mode.id in ui.featuredDone
                        SoftCard(Modifier.weight(1f), padding = PaddingValues(10.dp), onClick = { nav.push(Screen.Game(DailyPlay(mode.id, ui.today))) }) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                                Box(contentAlignment = Alignment.TopEnd) {
                                    ModeIcon(mode.id, categoryColor(mode.category, palette), 44.dp)
                                    if (done) Icon(Icons.Rounded.CheckCircle, contentDescription = "Done", tint = palette.good, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(mode.title, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        // Quick play.
        val rec = ui.recommended
        if (rec != null) {
            SectionTitle("Try something new")
            SoftCard(Modifier.fillMaxWidth(), onClick = { nav.push(Screen.Mode(rec.id)) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ModeIcon(rec.id, categoryColor(rec.category, palette), 48.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(rec.title, style = MaterialTheme.typography.titleMedium)
                        Text(rec.tagline, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
                }
            }
        }

        // Library by category.
        SectionTitle("Game library") {
            TextButton(onClick = { nav.push(Screen.Library) }) { Text("See all") }
        }
        Category.entries.forEach { category ->
            val modes = GameCatalog.modes.filter { it.category == category }
            SoftCard(Modifier.fillMaxWidth().padding(bottom = 10.dp), onClick = { nav.push(Screen.Library) }) {
                Column {
                    Text(category.title, style = MaterialTheme.typography.titleMedium, color = categoryColor(category, palette))
                    Text(category.blurb, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        modes.take(6).forEach { m -> ModeIcon(m.id, categoryColor(category, palette), 40.dp) }
                    }
                }
            }
        }

        // Stats strip.
        SectionTitle("Your progress")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Accuracy", "${ui.stats.accuracy}%", Modifier.weight(1f))
            StatTile("Best streak", "${ui.stats.bestStreak}d", Modifier.weight(1f))
            StatTile("Top tier", ui.stats.highestTier?.label ?: "—", Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        SoftCard(Modifier.fillMaxWidth(), onClick = { codeDialog = true }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.QrCode, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Play a shared puzzle", style = MaterialTheme.typography.titleSmall)
                    Text("Enter a code a friend sent you", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (codeDialog) {
        ShareCodeDialog(onDismiss = { codeDialog = false }, onPlay = { modeId, code ->
            codeDialog = false
            nav.push(Screen.Game(SharedPlay(modeId, code)))
        })
    }
}

@Composable
fun ShareCodeDialog(onDismiss: () -> Unit, onPlay: (String, String) -> Unit) {
    var code by remember { mutableStateOf("") }
    val spec = GameCatalog.specFromShareCode(code)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Play a shared puzzle") },
        text = {
            Column {
                OutlinedTextField(value = code, onValueChange = { code = it.uppercase() }, label = { Text("Puzzle code") }, singleLine = true, placeholder = { Text("GG1-WAY-H-…") })
                Spacer(Modifier.height(8.dp))
                Text(
                    if (code.isBlank()) "Codes look like GG1-DOT-N-3F9A2C." else if (spec == null) "That code isn't valid." else "${GameCatalog.mode(spec.modeId).title} · ${spec.difficulty.label}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            Button(onClick = { if (spec != null) onPlay(spec.modeId, code.trim()) }, enabled = spec != null) { Text("Play") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
