package com.mindgrid.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mindgrid.app.data.Xp
import com.mindgrid.app.ui.LocalContainer
import com.mindgrid.app.ui.LocalNavigator
import com.mindgrid.app.ui.components.LinearMeter
import com.mindgrid.app.ui.components.ModeIcon
import com.mindgrid.app.ui.components.SectionTitle
import com.mindgrid.app.ui.components.SoftCard
import com.mindgrid.app.ui.components.StatTile
import com.mindgrid.app.ui.components.TierBadge
import com.mindgrid.app.ui.components.TopBar
import com.mindgrid.app.ui.components.formatTime
import com.mindgrid.app.ui.theme.LocalBoardPalette
import com.mindgrid.app.ui.theme.categoryColor
import com.mindgrid.app.ui.viewmodels.StatsViewModel
import com.mindgrid.engine.catalog.GameCatalog

@Composable
fun StatsScreen() {
    val container = LocalContainer.current
    val nav = LocalNavigator.current
    val palette = LocalBoardPalette.current
    val vm: StatsViewModel = viewModel { StatsViewModel(container) }
    val s by vm.stats.collectAsStateWithLifecycle()
    val level = Xp.levelFor(s.totalXp)
    Column(Modifier.fillMaxSize()) {
        TopBar("Statistics", onBack = { nav.pop() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            SoftCard(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primaryContainer) {
                Column {
                    Text("Level $level · ${Xp.title(level)}", style = MaterialTheme.typography.titleLarge)
                    Text("${s.totalXp} XP · ${Xp.threshold(level + 1) - s.totalXp} XP to level ${level + 1}", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(10.dp))
                    LinearMeter(Xp.levelProgress(s.totalXp))
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Solved", "${s.solved}", Modifier.weight(1f), Icons.Rounded.CheckCircle, palette.good)
                StatTile("Played", "${s.played}", Modifier.weight(1f), Icons.Rounded.Bolt)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Streak", "${s.currentStreak} days", Modifier.weight(1f), Icons.Rounded.LocalFireDepartment, MaterialTheme.colorScheme.tertiary)
                StatTile("Best streak", "${s.bestStreak} days", Modifier.weight(1f), Icons.Rounded.LocalFireDepartment, MaterialTheme.colorScheme.tertiary)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Best time", s.bestTimeMs?.let { formatTime(it) } ?: "—", Modifier.weight(1f), Icons.Rounded.Timer)
                StatTile("Average time", s.averageTimeMs?.let { formatTime(it) } ?: "—", Modifier.weight(1f), Icons.Rounded.Timer)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Accuracy", "${s.accuracy}%", Modifier.weight(1f))
                StatTile("Hints used", "${s.hintsUsed}", Modifier.weight(1f))
                StatTile("Perfect", "${s.perfect}", Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Highest tier", s.highestTier?.label ?: "—", Modifier.weight(1f))
                StatTile("Dailies", "${s.dailiesSolved}", Modifier.weight(1f))
                StatTile("Weeklies", "${s.weekliesSolved}", Modifier.weight(1f))
            }

            SectionTitle("Last 14 days")
            SoftCard(Modifier.fillMaxWidth()) {
                val max = (s.lastDays.maxOrNull() ?: 0).coerceAtLeast(1)
                val bar = MaterialTheme.colorScheme.primary
                val track = MaterialTheme.colorScheme.surfaceVariant
                Column {
                    Canvas(Modifier.fillMaxWidth().height(110.dp)) {
                        val n = s.lastDays.size
                        val slot = size.width / n
                        val w = slot * 0.6f
                        s.lastDays.forEachIndexed { i, v ->
                            val h = size.height * v / max
                            val x = i * slot + (slot - w) / 2
                            drawRoundRect(track, Offset(x, 0f), Size(w, size.height), CornerRadius(w / 2, w / 2))
                            if (v > 0) drawRoundRect(bar, Offset(x, size.height - h), Size(w, h), CornerRadius(w / 2, w / 2))
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                        Text("2 weeks ago", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                        Text("Today", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            SectionTitle("By game")
            GameCatalog.modes.forEach { mode ->
                val m = s.perMode[mode.id]
                SoftCard(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ModeIcon(mode.id, categoryColor(mode.category, palette), 40.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(mode.title, style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (m == null) "Not played yet" else "${m.solved}/${m.played} solved · best ${m.bestTimeMs?.let { formatTime(it) } ?: "—"} · avg ${m.averageTimeMs?.let { formatTime(it) } ?: "—"} · ${m.hints} hints",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        m?.highestTier?.let { TierBadge(it) }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}
