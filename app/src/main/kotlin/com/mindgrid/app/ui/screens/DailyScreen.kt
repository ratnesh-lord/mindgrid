package com.mindgrid.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mindgrid.app.game.DailyPlay
import com.mindgrid.app.game.WeeklyPlay
import com.mindgrid.app.ui.LocalContainer
import com.mindgrid.app.ui.LocalNavigator
import com.mindgrid.app.ui.components.ModeIcon
import com.mindgrid.app.ui.components.Pill
import com.mindgrid.app.ui.components.SectionTitle
import com.mindgrid.app.ui.components.SoftCard
import com.mindgrid.app.ui.components.TierBadge
import com.mindgrid.app.ui.components.TopBar
import com.mindgrid.app.ui.nav.Screen
import com.mindgrid.app.ui.theme.LocalBoardPalette
import com.mindgrid.app.ui.theme.categoryColor
import com.mindgrid.app.ui.viewmodels.DailyViewModel
import com.mindgrid.engine.catalog.GameCatalog
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun DailyScreen() {
    val container = LocalContainer.current
    val nav = LocalNavigator.current
    val palette = LocalBoardPalette.current
    val vm: DailyViewModel = viewModel { DailyViewModel(container) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    val date = LocalDate.ofEpochDay(ui.today)
    val tier = GameCatalog.dailyTier(ui.today)
    Column(Modifier.fillMaxSize()) {
        TopBar("Daily challenges", onBack = { nav.pop() }, subtitle = date.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault())))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill("${ui.streak}-day streak", color = MaterialTheme.colorScheme.tertiary, icon = Icons.Rounded.LocalFireDepartment)
                TierBadge(tier)
                Text("Dailies get harder through the week.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SectionTitle("Featured today")
            ui.featured.forEach { mode -> DailyRow(mode.id, "daily:${ui.today}:${mode.id}" in ui.solved, featured = true) { nav.push(Screen.Game(DailyPlay(mode.id, ui.today))) } }

            SectionTitle("Weekly challenge")
            Text("Three harder puzzles, the same for everyone this week. Resets on Monday.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            ui.weekly.forEachIndexed { i, spec ->
                val mode = GameCatalog.mode(spec.modeId)
                val done = "weekly:${ui.week}:$i" in ui.solved
                SoftCard(Modifier.fillMaxWidth().padding(bottom = 8.dp), onClick = { nav.push(Screen.Game(WeeklyPlay(mode.id, ui.week, i))) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ModeIcon(mode.id, categoryColor(mode.category, palette), 44.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(mode.title, style = MaterialTheme.typography.titleSmall)
                            Text(mode.category.title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TierBadge(spec.difficulty)
                        Spacer(Modifier.width(8.dp))
                        Icon(if (done) Icons.Rounded.CheckCircle else Icons.Rounded.PlayArrow, contentDescription = null, tint = if (done) palette.good else MaterialTheme.colorScheme.primary)
                    }
                }
            }

            SectionTitle("Every game, every day")
            GameCatalog.modes.filter { it !in ui.featured }.forEach { mode ->
                DailyRow(mode.id, "daily:${ui.today}:${mode.id}" in ui.solved, featured = false) { nav.push(Screen.Game(DailyPlay(mode.id, ui.today))) }
            }
            Spacer(Modifier.height(16.dp))
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

@Composable
private fun DailyRow(modeId: String, done: Boolean, featured: Boolean, onClick: () -> Unit) {
    val palette = LocalBoardPalette.current
    val mode = GameCatalog.mode(modeId)
    SoftCard(
        Modifier.fillMaxWidth().padding(bottom = 8.dp),
        color = if (featured) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ModeIcon(mode.id, categoryColor(mode.category, palette), if (featured) 48.dp else 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(mode.title, style = MaterialTheme.typography.titleSmall)
                Text(if (done) "Completed" else mode.tagline, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(if (done) Icons.Rounded.CheckCircle else Icons.Rounded.PlayArrow, contentDescription = null, tint = if (done) palette.good else MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
        }
    }
}
