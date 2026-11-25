package app.hydronudge.ui.dashboard

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import app.hydronudge.data.local.DrinkEntry
import app.hydronudge.data.local.FavoriteDrink
import app.hydronudge.domain.*
import app.hydronudge.ui.HydroState
import app.hydronudge.ui.components.*
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Dashboard(
    state: HydroState,
    quickAdd: (Int) -> Unit,
    addDrink: () -> Unit,
    edit: (DrinkEntry) -> Unit,
    delete: (DrinkEntry) -> Unit,
    onLogFavorite: (FavoriteDrink) -> Unit = {},
    onClearToday: () -> Unit = {},
    onOpenHistory: () -> Unit = {}
) {
    val settings = state.settings
    val unit = settings.unit
    val goal = state.effectiveGoalMl
    val todayEntries = if (settings.beverageTrackingEnabled) state.todayAllBeverages else state.today
    val favorites = if (settings.beverageTrackingEnabled) state.favorites
        else state.favorites.filter { it.category == DrinkCategory.WATER.name }
    var showOptions by rememberSaveable { mutableStateOf(false) }
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    var showPresets by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("dashboard-list"),
        contentPadding = PaddingValues(start = 24.dp, top = 28.dp, end = 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(state.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(unit.format(state.totalMl), modifier = Modifier.testTag("today-water-total"),
                    style = MaterialTheme.typography.displayMedium)
                Text("Water today", style = MaterialTheme.typography.titleMedium)
                if (goal > 0) {
                    LinearProgressIndicator(
                        progress = { (state.totalMl.toFloat() / goal).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                    )
                    Text("Goal " + unit.format(goal.toLong()), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = addDrink,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("choose-drink")
                ) {
                    Icon(HydroIcons.Plus, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (settings.beverageTrackingEnabled) "Add drink" else "Add water")
                }
                settings.quickAmounts.chunked(2).forEach { amounts ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        amounts.forEach { ml ->
                            OutlinedButton(
                                onClick = { quickAdd(ml) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("quick-add:$ml")
                            ) { Text("+ " + unit.format(ml.toLong())) }
                        }
                    }
                }
                if (!settings.minimalistMode) {
                    TextButton(onClick = { showPresets = !showPresets }) {
                        Text(if (showPresets) "Hide drink presets" else "Drink presets")
                    }
                    if (showPresets) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        favorites.forEach { favorite ->
                            AssistChip(onClick = { onLogFavorite(favorite) }, label = { Text(favorite.name) })
                        }
                        DefaultCupPresets.forEach { cup ->
                            AssistChip(onClick = { quickAdd(cup.amountMl) }, label = {
                                Text("${cup.label} · ${unit.format(cup.amountMl.toLong())}")
                            })
                        }
                    }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Recent entries", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                if (todayEntries.isNotEmpty()) {
                    Box {
                        IconButton(onClick = { showOptions = true }) {
                            Icon(HydroIcons.More, "Entry options")
                        }
                        DropdownMenu(expanded = showOptions, onDismissRequest = { showOptions = false }) {
                            DropdownMenuItem(
                                text = { Text("Clear today") },
                                onClick = { showOptions = false; confirmClear = true }
                            )
                        }
                    }
                }
            }
            if (todayEntries.isEmpty()) Text("No entries yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(todayEntries.take(4), key = { it.id }) { entry ->
            HydroActivityRow(entry, unit, state.zone, { edit(entry) }, { delete(entry) }, showDate = false)
        }
        if (todayEntries.size > 4) {
            item {
                TextButton(onClick = onOpenHistory, modifier = Modifier.testTag("view-all-water")) {
                    Text("View history")
                }
            }
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear today's entries?") },
            text = { Text(if (settings.beverageTrackingEnabled) "This removes all drinks logged today."
                else "This removes today's water entries.") },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; onClearToday() }) { Text("Clear today") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun HydroActivityRow(
    entry: DrinkEntry,
    unit: VolumeUnit,
    zone: ZoneId,
    edit: () -> Unit,
    delete: () -> Unit,
    showDate: Boolean = true
) {
    var menu by remember { mutableStateOf(false) }
    val titleText = if (entry.isWater()) {
        unit.format(entry.amountMl.toLong())
    } else {
        "${entry.name} · ${unit.format(entry.amountMl.toLong())}"
    }
    Surface(
        Modifier
            .fillMaxWidth()
            .testTag("drink:${entry.id}"),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                WaterBadge(category = entry.category)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(titleText, style = MaterialTheme.typography.titleMedium)
                    Text(
                        Instant.ofEpochMilli(entry.timestamp).atZone(zone).format(
                            if (showDate) DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
                            else DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box {
                    IconButton(
                        onClick = { menu = true },
                        modifier = Modifier.testTag("actions:${entry.id}")
                    ) {
                        Icon(HydroIcons.More, "Actions for water")
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Edit water") },
                            onClick = {
                                menu = false
                                edit()
                            },
                            modifier = Modifier.testTag("edit:${entry.id}")
                        )
                        DropdownMenuItem(
                            text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                            onClick = {
                                menu = false
                                delete()
                            },
                            modifier = Modifier.testTag("delete:${entry.id}")
                        )
                    }
                }
            }
            if (entry.note.isNotBlank()) Text(entry.note, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
