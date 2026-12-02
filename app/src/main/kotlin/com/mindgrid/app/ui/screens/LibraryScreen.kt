package com.mindgrid.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mindgrid.app.ui.LocalContainer
import com.mindgrid.app.ui.LocalNavigator
import com.mindgrid.app.ui.components.LinearMeter
import com.mindgrid.app.ui.components.ModeIcon
import com.mindgrid.app.ui.components.SoftCard
import com.mindgrid.app.ui.components.TierBadge
import com.mindgrid.app.ui.components.TopBar
import com.mindgrid.app.ui.nav.Screen
import com.mindgrid.app.ui.theme.LocalBoardPalette
import com.mindgrid.app.ui.theme.categoryColor
import com.mindgrid.app.ui.viewmodels.LibraryViewModel
import com.mindgrid.engine.catalog.Category

/** Game mode selection, grouped into the three categories. */
@Composable
fun LibraryScreen() {
    val container = LocalContainer.current
    val nav = LocalNavigator.current
    val palette = LocalBoardPalette.current
    val vm: LibraryViewModel = viewModel { LibraryViewModel(container) }
    val cards by vm.cards.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        TopBar("Game library", onBack = { nav.pop() }, subtitle = "${cards.size} games · endless levels")
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Category.entries.forEach { category ->
                item(key = category.name) {
                    Column(Modifier.padding(top = 14.dp, bottom = 2.dp)) {
                        Text(category.title, style = MaterialTheme.typography.titleLarge, color = categoryColor(category, palette))
                        Text(category.blurb, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                items(cards.filter { it.mode.category == category }, key = { it.mode.id }) { card ->
                    val tint = categoryColor(category, palette)
                    SoftCard(Modifier.fillMaxWidth().testTag("mode-${card.mode.id}"), onClick = { nav.push(Screen.Mode(card.mode.id)) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ModeIcon(card.mode.id, tint, 54.dp)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(card.mode.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                    TierBadge(card.tier)
                                }
                                Text(card.mode.tagline, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(8.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Level ${card.careerLevel}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(70.dp))
                                    LinearMeter(card.tierProgress, Modifier.weight(1f), color = tint, height = 5.dp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
