package app.dynamiccloud.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.dynamiccloud.Island
import app.dynamiccloud.core.Settings
import app.dynamiccloud.ui.island.AppIcon
import app.dynamiccloud.ui.island.onAccent
import app.dynamiccloud.util.AppEntry
import app.dynamiccloud.util.launchableApps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

internal val settingsStore get() = Island.settings
internal fun editSettings(block: (Settings) -> Settings) = settingsStore.update(block)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenScaffold(title: String, onBack: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    // Same backdrop as Android's own Settings (surface container, not the darker plain surface),
    // so opening Dynamic Cloud from Settings does not change colour.
    val backdrop = MaterialTheme.colorScheme.surfaceContainer
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        containerColor = backdrop,
        topBar = {
            LargeTopAppBar(
                title = { Text(title) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = backdrop, scrolledContainerColor = backdrop),
                navigationIcon = {
                    if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Назад") }
                },
                scrollBehavior = scroll,
            )
        },
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

/**
 * Android 16 (Material 3 Expressive) Main Switch Card: prominent pill-shaped toggle at the top of
 * a feature screen (matches Android Settings' MainSwitchPreference).
 */
@Composable
fun MainSwitchCard(title: String, subtitle: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    val container = if (checked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest
    val onContainer = if (checked) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = container,
        contentColor = onContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = onContainer.copy(alpha = 0.78f))
                }
            }
            Spacer(Modifier.width(12.dp))
            Switch(
                checked = checked,
                onCheckedChange = null,
                thumbContent = if (checked) {
                    { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(SwitchDefaults.IconSize)) }
                } else null,
            )
        }
    }
}

/**
 * Android 16 (Material 3 Expressive) settings group: every row is its own tile with a 2dp gap,
 * large corners only on the outside of the group, small ones between rows.
 */
@Composable
fun Section(title: String? = null, content: @Composable () -> Unit) {
    Column {
        if (title != null) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 16.dp, bottom = 8.dp, top = 8.dp))
        }
        val tile = if (isSystemInDarkTheme()) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceBright
        val big = 24.dp
        val small = 4.dp
        val gap = 2.dp
        val singleShape = remember { RoundedCornerShape(big) }
        val firstShape = remember { RoundedCornerShape(topStart = big, topEnd = big, bottomStart = small, bottomEnd = small) }
        val middleShape = remember { RoundedCornerShape(small) }
        val lastShape = remember { RoundedCornerShape(topStart = small, topEnd = small, bottomStart = big, bottomEnd = big) }
        val path = remember { Path() }
        // Tile rectangles from the last layout pass, painted behind the rows.
        val tiles = remember { TileBounds() }
        androidx.compose.ui.layout.Layout(
            content = content,
            modifier = Modifier.drawBehind {
                val n = tiles.tops.size
                val bigPx = big.toPx()
                val smallPx = small.toPx()
                for (i in 0 until n) {
                    val r = if (i == 0) bigPx else smallPx
                    val b = if (i == n - 1) bigPx else smallPx
                    path.reset()
                    path.addRoundRect(
                        RoundRect(
                            0f, tiles.tops[i].toFloat(), size.width, (tiles.tops[i] + tiles.heights[i]).toFloat(),
                            topLeftCornerRadius = CornerRadius(r), topRightCornerRadius = CornerRadius(r),
                            bottomLeftCornerRadius = CornerRadius(b), bottomRightCornerRadius = CornerRadius(b),
                        ),
                    )
                    drawPath(path, tile)
                }
            },
        ) { measurables, constraints ->
            val gapPx = gap.roundToPx()
            val placeables = measurables.map { it.measure(constraints.copy(minHeight = 0)) }
            val height = placeables.sumOf { it.height } + gapPx * (placeables.size - 1).coerceAtLeast(0)
            tiles.tops = IntArray(placeables.size)
            tiles.heights = IntArray(placeables.size) { placeables[it].height }
            layout(constraints.maxWidth, height) {
                var y = 0
                placeables.forEachIndexed { i, p ->
                    val shape = when {
                        placeables.size == 1 -> singleShape
                        i == 0 -> firstShape
                        i == placeables.lastIndex -> lastShape
                        else -> middleShape
                    }
                    tiles.tops[i] = y
                    // Clip each row to its tile so the press ripple keeps the shape.
                    p.placeWithLayer(0, y) {
                        this.shape = shape
                        clip = true
                    }
                    y += p.height + gapPx
                }
            }
        }
    }
}

private class TileBounds {
    var tops = IntArray(0)
    var heights = IntArray(0)
}

/** Non-interactive status / info row (no fake click or chevron). */
@Composable
fun InfoRow(title: String, subtitle: String? = null, icon: ImageVector? = null) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun NavRow(title: String, subtitle: String? = null, icon: ImageVector? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
    }
}

@Composable
fun SwitchRow(title: String, checked: Boolean, subtitle: String? = null, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            thumbContent = if (checked) {
                { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(SwitchDefaults.IconSize)) }
            } else null,
        )
    }
}

@Composable
fun SliderRow(title: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int = 0, format: (Float) -> String = { it.roundToInt().toString() }, onChange: (Float) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row {
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(format(value), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range, steps = steps)
    }
}

@Composable
fun <T> ChoiceRow(title: String, value: T, options: List<Pair<T, String>>, onChange: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    // Title with the current choice underneath, like a ListPreference in Android Settings.
    Column(Modifier.fillMaxWidth().clickable { open = true }.padding(horizontal = 16.dp, vertical = 14.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(options.firstOrNull { it.first == value }?.second ?: "", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(title) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    options.forEach { (v, label) ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onChange(v); open = false }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = v == value, onClick = { onChange(v); open = false })
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text("Закрыть") } },
        )
    }
}

/** Accent colours offered wherever a colour can be picked: Material 3 dark-surface palette. */
val ColorPalette = listOf(
    0xFF6DD58C, 0xFFFFB74D, 0xFFF28B82, 0xFF8AB4F8, 0xFFC58AF9,
    0xFFFF8BCB, 0xFF78D9EC, 0xFFFDD663, 0xFFE3E3E3, 0xFFFFFFFF,
).map { it.toInt() }

/** Swatch grid, five per row; the chosen colour is ringed with a checkmark for accessibility. */
@Composable
fun ColorSwatches(value: Int?, onChange: (Int) -> Unit) {
    val colors = if (value != null && value !in ColorPalette) listOf(value) + ColorPalette else ColorPalette
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        colors.chunked(5).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                line.forEach { c ->
                    val chosen = c == value
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .semantics { selected = chosen }
                            .clickable(role = Role.RadioButton) { onChange(c) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(c))
                                .border(if (chosen) 2.5.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (chosen) {
                                Icon(Icons.Rounded.Check, null, tint = onAccent(Color(c)), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A titled colour row: swatches inline, plus a reset once [value] differs from [default]. */
@Composable
fun ColorPickerRow(title: String, value: Int, default: Int? = null, subtitle: String? = null, onChange: (Int) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        ColorSwatches(value, onChange)
        if (default != null && value != default) {
            TextButton(onClick = { onChange(default) }, modifier = Modifier.padding(top = 4.dp)) { Text("По умолчанию") }
        }
    }
}

/** Multi-select list of launchable apps. */
@Composable
fun AppPickerDialog(title: String, selected: Set<String>, max: Int = Int.MAX_VALUE, onDismiss: () -> Unit, onDone: (List<String>) -> Unit) {
    val context = LocalContext.current
    val apps by produceState<List<AppEntry>?>(null) { value = withContext(Dispatchers.IO) { context.launchableApps() } }
    var picked by remember { mutableStateOf(selected.toList()) }
    var query by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, placeholder = { Text("Поиск") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                val list = apps
                if (list == null) {
                    Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.5.dp)
                    }
                } else {
                    val shown = list.filter { query.isBlank() || it.label.contains(query, ignoreCase = true) }
                        .sortedByDescending { it.pkg in picked }
                    LazyColumn(Modifier.heightIn(max = 420.dp)) {
                        items(shown, key = { it.pkg }) { app ->
                            val on = app.pkg in picked
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    picked = if (on) picked - app.pkg else if (picked.size < max) picked + app.pkg else picked
                                }.padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AppIcon(app.pkg, 32.dp)
                                Spacer(Modifier.width(12.dp))
                                Text(app.label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Checkbox(checked = on, onCheckedChange = null, modifier = Modifier.size(32.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onDone(picked) }) { Text("Готово" + if (max != Int.MAX_VALUE) " (${picked.size}/$max)" else "") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}
