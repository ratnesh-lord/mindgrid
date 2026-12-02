package com.mindgrid.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mindgrid.app.game.CareerPlay
import com.mindgrid.app.game.FreePlay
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
import com.mindgrid.app.ui.components.tierColor
import com.mindgrid.app.ui.nav.Screen
import com.mindgrid.app.ui.theme.LocalBoardPalette
import com.mindgrid.app.ui.theme.categoryColor
import com.mindgrid.app.ui.viewmodels.ModeViewModel
import com.mindgrid.engine.catalog.GameCatalog
import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.Progression

/** Mode details: career level, difficulty selection for free play, variants, stats and rules. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModeScreen(modeId: String) {
    val container = LocalContainer.current
    val nav = LocalNavigator.current
    val palette = LocalBoardPalette.current
    val mode = GameCatalog.mode(modeId)
    val vm: ModeViewModel = viewModel { ModeViewModel(container, modeId) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    val tint = categoryColor(mode.category, palette)
    var tier by remember { mutableStateOf<Difficulty?>(null) }
    var variant by remember { mutableStateOf(mode.engine.variants.first().id) }
    var tutorial by remember { mutableStateOf(false) }
    val selectedTier = tier ?: ui.card.tier

    Column(Modifier.fillMaxSize()) {
        TopBar(mode.title, onBack = { nav.pop() }, subtitle = mode.category.title) {
            IconButton(onClick = { tutorial = true }) { Icon(Icons.AutoMirrored.Rounded.HelpOutline, contentDescription = "How to play") }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ModeIcon(mode.id, tint, 64.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(mode.tagline, style = MaterialTheme.typography.titleMedium)
                    Text(mode.tutorial.goal, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            SectionTitle("Career")
            SoftCard(Modifier.fillMaxWidth(), color = tint.copy(alpha = 0.12f)) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Level ${ui.card.careerLevel}", style = MaterialTheme.typography.headlineMedium)
                            Text("Endless levels · difficulty rises as you go", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TierBadge(ui.card.tier)
                    }
                    Spacer(Modifier.height(12.dp))
                    LinearMeter(ui.card.tierProgress, color = tint)
                    val next = ui.card.tier.next
                    Text(
                        if (next != null) "${Progression.firstLevelOf(next) - ui.card.careerLevel} levels to ${next.label}" else "Insane never ends.",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { nav.push(Screen.Game(CareerPlay(mode.id))) }, modifier = Modifier.fillMaxWidth().testTag("play-career")) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (ui.hasSave) "Continue level ${ui.card.careerLevel} (${(ui.saveCompletion * 100).toInt()}%)" else "Play level ${ui.card.careerLevel}")
                    }
                }
            }

            SectionTitle("Free play")
            Text("Pick any difficulty for a fresh, never-ending stream of puzzles.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Difficulty.entries.forEach { d ->
                    val selected = d == selectedTier
                    val c = tierColor(d)
                    Box(
                        Modifier.testTag("tier-${d.name}").clip(RoundedCornerShape(14.dp))
                            .background(if (selected) c else c.copy(alpha = 0.12f))
                            .clickable { tier = d }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Text(d.label, style = MaterialTheme.typography.labelLarge, color = if (selected) androidx.compose.ui.graphics.Color.White else c, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            val variants = mode.engine.variants
            if (variants.size > 1) {
                Spacer(Modifier.height(14.dp))
                Text("Variation", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    variants.forEach { v ->
                        val locked = v.minTier > selectedTier
                        FilterChip(
                            selected = variant == v.id,
                            onClick = { if (!locked) variant = v.id },
                            enabled = !locked,
                            label = { Text(if (locked) "${v.label} · ${v.minTier.label}+" else v.label) },
                        )
                    }
                }
                val desc = variants.firstOrNull { it.id == variant }?.description
                if (desc != null) Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    val v = mode.engine.variants.firstOrNull { it.id == variant && it.minTier <= selectedTier }?.id
                    nav.push(Screen.Game(FreePlay(mode.id, selectedTier, v)))
                },
                modifier = Modifier.fillMaxWidth().testTag("play-free"),
            ) {
                Icon(Icons.Rounded.Shuffle, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Play ${selectedTier.label}")
            }

            val stats = ui.stats
            SectionTitle("Your ${mode.title} stats")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Solved", "${stats?.solved ?: 0}", Modifier.weight(1f))
                StatTile("Best time", stats?.bestTimeMs?.let { formatTime(it) } ?: "—", Modifier.weight(1f))
                StatTile("Perfect", "${stats?.perfect ?: 0}", Modifier.weight(1f))
            }
            if (stats != null && stats.bestTimes.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                SoftCard(Modifier.fillMaxWidth()) {
                    Column {
                        Text("Personal bests", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(6.dp))
                        Difficulty.entries.forEach { d ->
                            val t = stats.bestTimes[d] ?: return@forEach
                            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                                Text(d.label, style = MaterialTheme.typography.bodyMedium, color = tierColor(d), modifier = Modifier.weight(1f))
                                Text(formatTime(t), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Spacer(Modifier.navigationBarsPadding())
        }
    }
    if (tutorial) TutorialSheet(mode, onDismiss = { tutorial = false })
}
