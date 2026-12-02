package com.mindgrid.app.ui.screens

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mindgrid.app.BuildConfig
import com.mindgrid.app.ui.LocalContainer
import com.mindgrid.app.ui.LocalNavigator
import com.mindgrid.app.ui.components.SectionTitle
import com.mindgrid.app.ui.components.SoftCard
import com.mindgrid.app.ui.components.TopBar
import com.mindgrid.app.ui.theme.AccentTheme
import com.mindgrid.app.ui.theme.ThemeMode
import com.mindgrid.app.ui.viewmodels.SettingsViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen() {
    val container = LocalContainer.current
    val nav = LocalNavigator.current
    val vm: SettingsViewModel = viewModel { SettingsViewModel(container) }
    val s by vm.settings.collectAsStateWithLifecycle()
    val level by vm.level.collectAsStateWithLifecycle()
    val price by container.store.price.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    LaunchedEffect(Unit) { container.store.refresh() }
    var confirmReset by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    LaunchedEffect(s.playerName) { if (name.isEmpty()) name = s.playerName }
    Column(Modifier.fillMaxSize()) {
        TopBar("Settings", onBack = { nav.pop() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            SectionTitle("Profile")
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it.take(24)
                    vm.setName(name)
                },
                label = { Text("Your name (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            // Shown only when Google Play offers the upgrade (or it's already owned), so sideloaded builds and
            // phones without Play never see a buy button that can't work.
            if (s.plusOwned || price != null) {
                SectionTitle("Grid Gym Plus")
                PlusCard(owned = s.plusOwned, price = price, onBuy = { activity?.let { container.store.buy(it) } })
            }

            SectionTitle("Appearance")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                ThemeMode.entries.forEachIndexed { i, mode ->
                    SegmentedButton(
                        selected = s.themeMode == mode,
                        onClick = { vm.setTheme(mode) },
                        shape = SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size),
                    ) { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("Colour theme", style = MaterialTheme.typography.labelLarge)
            // Plus is only mentioned (and its themes only shown) where it can actually be bought or is owned.
            val plusOnSale = s.plusOwned || price != null
            Text(
                when {
                    s.plusOwned -> "Every theme is yours with Plus."
                    plusOnSale -> "New themes unlock as your player level rises. Plus unlocks them all now, with two exclusive ones."
                    else -> "New themes unlock as your player level rises."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AccentTheme.entries.filter { !it.plusOnly || plusOnSale }.forEach { theme ->
                    val locked = !theme.available(level, s.plusOwned)
                    val selected = s.accent == theme
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(72.dp)) {
                        Box(
                            Modifier.size(56.dp).clip(CircleShape)
                                .border(if (selected) 3.dp else 0.dp, if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape)
                                .clickable(enabled = !locked) { vm.setAccent(theme) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(Modifier.size(48.dp).clip(CircleShape)) {
                                Box(Modifier.weight(1f).fillMaxSize().background(theme.primary))
                                Box(Modifier.weight(1f).fillMaxSize().background(theme.secondary))
                                Box(Modifier.weight(1f).fillMaxSize().background(theme.tertiary))
                            }
                            if (locked) Icon(Icons.Rounded.Lock, contentDescription = "Locked", tint = Color.White)
                        }
                        Text(theme.label, style = MaterialTheme.typography.labelSmall)
                        if (locked) Text(if (theme.plusOnly) "Plus" else "Level ${theme.unlockLevel}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            SectionTitle("Gameplay")
            SettingSwitch("Sound effects", "Soft synthesised clicks and chimes.", s.sound, vm::setSound)
            SettingSwitch("Haptic feedback", "Gentle vibration on moves and wins.", s.haptics, vm::setHaptics)
            SettingSwitch("Show timer", "Hide the clock for relaxed play (time is still recorded).", s.showTimer, vm::setTimer)
            SettingSwitch("Highlight attacked squares", "N-Queens shades squares a queen can reach.", s.highlightAttacks, vm::setAttacks)
            SettingSwitch("Colour-blind labels", "Letters on coloured dots and blocks.", s.colorBlind, vm::setColorBlind)

            SectionTitle("About")
            SoftCard(Modifier.fillMaxWidth()) {
                Column {
                    Text("Grid Gym ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Every puzzle is generated on your phone from a seed and checked by a solver before you see it, so levels never run out and are never impossible. " +
                            "Share codes recreate the exact same puzzle on any phone. Everything works offline; your progress is included in Android's cloud backup.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("Typeface: Poppins (SIL Open Font License).", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = { confirmReset = true },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Reset all progress") }
            Spacer(Modifier.height(24.dp))
            Spacer(Modifier.navigationBarsPadding())
        }
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset all progress?") },
            text = { Text("This deletes your levels, statistics, achievements and saved games. It can't be undone.") },
            confirmButton = {
                Button(onClick = {
                    vm.resetProgress()
                    confirmReset = false
                }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SettingSwitch(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onChange(!checked) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** The one-time upgrade: what it includes, and its price from Google Play. Cosmetic only. */
@Composable
private fun PlusCard(owned: Boolean, price: String?, onBuy: () -> Unit) {
    SoftCard(Modifier.fillMaxWidth()) { Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(if (owned) "Plus is active" else "Support Grid Gym", style = MaterialTheme.typography.titleSmall)
                Text(
                    if (owned) "Thank you! Every colour theme is unlocked, including Royal and Sakura."
                    else "A one-time purchase: every colour theme now, plus two exclusive themes. Puzzles, hints and levels stay the same for everyone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (!owned && price != null) {
            Spacer(Modifier.height(10.dp))
            Button(onClick = onBuy, modifier = Modifier.fillMaxWidth().testTag("buy-plus")) { Text("Get Plus · $price") }
        }
    } }
}

