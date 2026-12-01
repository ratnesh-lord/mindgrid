package com.mindgrid.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mindgrid.app.data.Achievements
import com.mindgrid.app.ui.LocalContainer
import com.mindgrid.app.ui.LocalNavigator
import com.mindgrid.app.ui.components.LinearMeter
import com.mindgrid.app.ui.components.SoftCard
import com.mindgrid.app.ui.components.TopBar
import com.mindgrid.app.ui.viewmodels.StatsViewModel
import java.text.DateFormat
import java.util.Date

@Composable
fun AchievementsScreen() {
    val container = LocalContainer.current
    val nav = LocalNavigator.current
    val vm: StatsViewModel = viewModel { StatsViewModel(container) }
    val stats by vm.stats.collectAsStateWithLifecycle()
    val unlocked by vm.unlocked.collectAsStateWithLifecycle()
    val sorted = Achievements.all.sortedByDescending { unlocked[it.id] ?: 0L }
    Column(Modifier.fillMaxSize()) {
        TopBar("Achievements", onBack = { nav.pop() }, subtitle = "${unlocked.size} of ${Achievements.all.size} unlocked")
        LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(sorted, key = { it.id }) { a ->
                val at = unlocked[a.id]
                SoftCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(46.dp).clip(CircleShape).background(if (at != null) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(if (at != null) Icons.Rounded.EmojiEvents else Icons.Rounded.Lock, contentDescription = null, tint = if (at != null) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(a.title, style = MaterialTheme.typography.titleSmall)
                            Text(a.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (at != null) {
                                Text("Unlocked " + DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(at)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                            } else {
                                val p = a.progress(stats)
                                if (p > 0f) {
                                    Spacer(Modifier.height(6.dp))
                                    LinearMeter(p, height = 4.dp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
