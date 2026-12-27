package app.dynamiccloud.ui.island

import android.graphics.Bitmap
import android.media.AudioManager
import android.provider.Settings
import android.widget.TextView
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import app.dynamiccloud.Island
import app.dynamiccloud.core.BarcodeFormatKind
import app.dynamiccloud.core.CardConfig
import app.dynamiccloud.core.GestureAction
import app.dynamiccloud.core.ShortcutItem
import app.dynamiccloud.core.SliderKind
import app.dynamiccloud.core.SliderToggle
import app.dynamiccloud.util.appLabel
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The tools panel opened from the idle capsule: scrollable Material 3 Expressive stack. */
@Composable
fun ToolsPanel(s: app.dynamiccloud.core.Settings) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 520.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (s.cards.isEmpty()) Hint("Панель пуста. Добавьте блоки в настройках → Панель инструментов")
        s.cards.forEach { card ->
            when (card) {
                is CardConfig.QuickApps -> QuickAppsCard(card.packages)
                is CardConfig.Shortcuts -> ShortcutsCard(card)
                is CardConfig.Slider -> SliderCard(card)
                is CardConfig.Barcode -> BarcodeCard(card)
                is CardConfig.Weather -> WeatherBlock()
                is CardConfig.Toggles -> TogglesRow(card.toggles)
                is CardConfig.NextAlarm -> NextAlarmBlock()
                is CardConfig.Widget -> WidgetBlock(card)
            }
        }
    }
}

@Composable
private fun Hint(text: String) {
    val context = LocalContext.current
    Text(
        text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable {
                Island.actions.haptic()
                Island.actions.launchApp(context.packageName)
                Island.hub.collapse()
            }
            .padding(horizontal = 16.dp, vertical = 14.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickAppsCard(packages: List<String>) {
    if (packages.isEmpty()) {
        Hint("Добавьте до 6 приложений в настройках → Панель инструментов")
        return
    }
    val context = LocalContext.current
    FlowRow(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        maxItemsInEachRow = 6,
    ) {
        packages.take(6).forEach { pkg ->
            Column(
                Modifier.width(56.dp).clickable {
                    Island.actions.haptic()
                    Island.actions.launchApp(pkg)
                    Island.hub.collapse()
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AppIcon(pkg, 46.dp)
                Spacer(Modifier.height(4.dp))
                Text(context.appLabel(pkg), color = Color.White, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShortcutsCard(card: CardConfig.Shortcuts) {
    if (card.items.isEmpty()) {
        Hint("Добавьте ярлыки в настройках → Панель инструментов")
        return
    }
    val context = LocalContext.current
    FlowRow(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(14.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        card.items.forEach { item ->
            val onClick = {
                Island.actions.haptic()
                when (item) {
                    is ShortcutItem.App -> Island.actions.launchApp(item.pkg)
                    is ShortcutItem.Contact -> Island.actions.call(item.phone)
                }
                if (card.collapseOnClick) Island.hub.collapse()
            }
            Column(Modifier.width(60.dp).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
                when (item) {
                    is ShortcutItem.App -> AppIcon(item.pkg, 46.dp)
                    is ShortcutItem.Contact -> Box(Modifier.size(46.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape), contentAlignment = Alignment.Center) {
                        Text(item.emoji.ifEmpty { item.name.take(1).uppercase() }, color = Color.White, fontSize = 20.sp)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    when (item) {
                        is ShortcutItem.App -> context.appLabel(item.pkg)
                        is ShortcutItem.Contact -> item.name
                    },
                    color = Color.White, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SliderCard(card: CardConfig.Slider) {
    val actions = Island.actions
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var value by remember(card.kind) {
        mutableFloatStateOf(if (card.kind == SliderKind.VOLUME) actions.volume() else actions.brightness())
    }
    LaunchedEffect(card.kind) {
        value = if (card.kind == SliderKind.VOLUME) actions.volume() else actions.brightness()
    }
    val canWrite = card.kind == SliderKind.VOLUME || actions.canWriteSettings()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(scheme.surfaceContainerHigh)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (card.kind == SliderKind.VOLUME) Icons.AutoMirrored.Rounded.VolumeUp else Icons.Rounded.Brightness6, null,
            tint = scheme.primary, modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.width(10.dp))
        if (canWrite) {
            Slider(
                value = value,
                onValueChange = {
                    value = it
                    if (card.kind == SliderKind.VOLUME) actions.setVolume(it) else actions.setBrightness(it)
                },
                colors = SliderDefaults.colors(
                    thumbColor = scheme.primary,
                    activeTrackColor = scheme.primary,
                    inactiveTrackColor = scheme.onSurface.copy(alpha = 0.16f),
                ),
                modifier = Modifier.weight(1f),
            )
        } else {
            Text(
                "Нужно разрешение «Изменение настроек» — нажмите", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f).clickable {
                    actions.startActivity(android.content.Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, android.net.Uri.parse("package:${context.packageName}")))
                    Island.hub.collapse()
                },
            )
        }
        if (card.toggle != SliderToggle.NONE) {
            Spacer(Modifier.width(10.dp))
            ToggleButton(card.toggle)
        }
    }
}

@Composable
private fun ToggleButton(toggle: SliderToggle) {
    val actions = Island.actions
    val torchOn by actions.torchState.collectAsState()
    val scheme = MaterialTheme.colorScheme
    var refresh by remember { mutableIntStateOf(0) }
    val (icon: ImageVector, stateKind: Int) = remember(toggle, refresh, torchOn) {
        // stateKind: 0 = off, 1 = active primary, 2 = active secondary (vibrate)
        when (toggle) {
            SliderToggle.AUTO_BRIGHTNESS -> Icons.Rounded.BrightnessAuto to if (actions.autoBrightness()) 1 else 0
            SliderToggle.RINGER_MODE -> when (actions.ringerMode()) {
                AudioManager.RINGER_MODE_NORMAL -> Icons.Rounded.NotificationsActive to 1
                AudioManager.RINGER_MODE_VIBRATE -> Icons.Rounded.Vibration to 2
                else -> Icons.Rounded.NotificationsOff to 0
            }
            SliderToggle.FLASHLIGHT -> Icons.Rounded.FlashlightOn to if (torchOn) 1 else 0
            SliderToggle.SCREENSHOT -> Icons.Rounded.Screenshot to 0
            SliderToggle.LOCK -> Icons.Rounded.Lock to 0
            SliderToggle.WIFI_PANEL -> Icons.Rounded.Wifi to 0
            SliderToggle.INTERNET_PANEL -> Icons.Rounded.Language to 0
            SliderToggle.VOLUME_PANEL -> Icons.AutoMirrored.Rounded.VolumeUp to 0
            SliderToggle.NONE -> Icons.Rounded.Lock to 0
        }
    }
    val active = stateKind != 0
    val corner by animateDpAsState(if (active) 14.dp else 23.dp, label = "tileCorner")
    val bg = when (stateKind) {
        1 -> scheme.primary
        2 -> scheme.tertiaryContainer
        else -> scheme.surfaceContainerHighest
    }
    val tint = when (stateKind) {
        1 -> scheme.onPrimary
        2 -> scheme.onTertiaryContainer
        else -> Color.White
    }
    val desc = when (toggle) {
        SliderToggle.AUTO_BRIGHTNESS -> "Автояркость"
        SliderToggle.RINGER_MODE -> "Режим звука"
        SliderToggle.FLASHLIGHT -> "Фонарик"
        SliderToggle.SCREENSHOT -> "Скриншот"
        SliderToggle.LOCK -> "Блокировка"
        SliderToggle.WIFI_PANEL -> "Wi‑Fi"
        SliderToggle.INTERNET_PANEL -> "Интернет"
        SliderToggle.VOLUME_PANEL -> "Громкость"
        SliderToggle.NONE -> null
    }
    Surface(
        onClick = {
            Island.actions.haptic()
            when (toggle) {
                SliderToggle.AUTO_BRIGHTNESS -> actions.toggleAutoBrightness()
                SliderToggle.RINGER_MODE -> actions.cycleRingerMode()
                SliderToggle.FLASHLIGHT -> actions.toggleTorch()
                SliderToggle.SCREENSHOT -> { Island.hub.collapse(); actions.run(GestureAction.SCREENSHOT) }
                SliderToggle.LOCK -> { Island.hub.collapse(); actions.run(GestureAction.LOCK) }
                SliderToggle.WIFI_PANEL -> { Island.hub.collapse(); actions.openPanel(Settings.Panel.ACTION_WIFI) }
                SliderToggle.INTERNET_PANEL -> { Island.hub.collapse(); actions.openPanel(Settings.Panel.ACTION_INTERNET_CONNECTIVITY) }
                SliderToggle.VOLUME_PANEL -> { Island.hub.collapse(); actions.openPanel(Settings.Panel.ACTION_VOLUME) }
                SliderToggle.NONE -> Unit
            }
            refresh++
        },
        shape = RoundedCornerShape(corner),
        color = bg,
        contentColor = tint,
        modifier = Modifier.size(46.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, desc, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun BarcodeCard(card: CardConfig.Barcode) {
    if (card.content.isBlank()) {
        Hint("Задайте содержимое штрихкода в настройках → Панель инструментов")
        return
    }
    val qr = card.format == BarcodeFormatKind.QR
    var settled by remember(card) { mutableStateOf(false) }
    val bmp by produceState<Bitmap?>(null, card) {
        value = withContext(Dispatchers.Default) {
            renderBarcode(card.content, card.format, if (qr) 600 else 900, if (qr) 600 else 300)
        }
        settled = true
    }
    val bitmap = bmp
    Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (bitmap != null) {
            Box(Modifier.background(Color.White, RoundedCornerShape(16.dp)).padding(12.dp)) {
                BitmapImage(bitmap, if (qr) Modifier.size(200.dp) else Modifier.fillMaxWidth().height(90.dp), corner = 0.dp)
            }
        } else if (!settled) {
            Box(
                Modifier
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(16.dp))
                    .padding(12.dp)
                    .then(if (qr) Modifier.size(200.dp) else Modifier.fillMaxWidth().height(90.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text("…", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleMedium)
            }
        } else {
            Hint("Не удалось построить код")
        }
        if (card.label.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(card.label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
    }
}

fun renderBarcode(content: String, kind: BarcodeFormatKind, w: Int, h: Int): Bitmap? = runCatching {
    val format = when (kind) {
        BarcodeFormatKind.QR -> BarcodeFormat.QR_CODE
        BarcodeFormatKind.CODE_128 -> BarcodeFormat.CODE_128
        BarcodeFormatKind.CODE_39 -> BarcodeFormat.CODE_39
        BarcodeFormatKind.EAN_13 -> BarcodeFormat.EAN_13
        BarcodeFormatKind.EAN_8 -> BarcodeFormat.EAN_8
        BarcodeFormatKind.UPC_A -> BarcodeFormat.UPC_A
        BarcodeFormatKind.ITF -> BarcodeFormat.ITF
        BarcodeFormatKind.CODABAR -> BarcodeFormat.CODABAR
    }
    val matrix = MultiFormatWriter().encode(content, format, w, h, mapOf(EncodeHintType.MARGIN to 1))
    val pixels = IntArray(matrix.width * matrix.height) { i ->
        if (matrix.get(i % matrix.width, i / matrix.width)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    }
    Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
}.getOrNull()

/** Weather exactly as Google's "At a Glance" shows it (system app only). */
@Composable
private fun WeatherBlock() {
    val weather by app.dynamiccloud.util.Smartspace.weather.collectAsState()
    androidx.compose.runtime.LaunchedEffect(Unit) { app.dynamiccloud.util.Smartspace.refresh() }
    val w = weather
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (w == null) {
            Text(
                if (app.dynamiccloud.util.Smartspace.available) "Погода от Google загружается…" else "Погода Google доступна, когда Dynamic Cloud установлен модулем KernelSU",
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
            )
            return@Row
        }
        w.icon?.let { BitmapImage(it, Modifier.size(36.dp), corner = 0.dp) }
        Spacer(Modifier.width(12.dp))
        Text(w.temp, color = Color.White, style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.width(12.dp))
        Text(w.description, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
    }
}

@Composable
private fun TogglesRow(toggles: List<SliderToggle>) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        toggles.forEach { ToggleButton(it) }
    }
}

/** The next alarm from AlarmManager, refreshed on open; tap opens the clock app. */
@Composable
private fun NextAlarmBlock() {
    val context = LocalContext.current
    var next by remember { mutableStateOf(context.getSystemService(android.app.AlarmManager::class.java).nextAlarmClock) }
    LaunchedEffect(Unit) {
        next = context.getSystemService(android.app.AlarmManager::class.java).nextAlarmClock
    }
    val alarm = next ?: return
    val time = remember(alarm.triggerTime) {
        java.text.SimpleDateFormat("EEE, HH:mm", java.util.Locale.forLanguageTag("ru")).format(java.util.Date(alarm.triggerTime))
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable { Island.actions.send(alarm.showIntent); Island.hub.collapse() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Alarm, "Будильник", tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Text("Будильник · $time", color = Color.White, style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"))
    }
}

/** A home-screen widget hosted in the panel. */
@Composable
private fun WidgetBlock(card: CardConfig.Widget) {
    val context = LocalContext.current
    val info = remember(card.widgetId) { app.dynamiccloud.util.Widgets.info(context, card.widgetId) }
    if (info == null) {
        Hint("Выберите виджет в настройках → Панель инструментов")
        return
    }
    androidx.compose.ui.viewinterop.AndroidView(
        factory = { ctx ->
            runCatching {
                app.dynamiccloud.util.Widgets.host(ctx).createView(ctx, card.widgetId, info)
            }.getOrElse {
                TextView(ctx).apply {
                    text = "Не удалось создать виджет"
                    setTextColor(android.graphics.Color.WHITE)
                    textSize = 14f
                    gravity = android.view.Gravity.CENTER
                    val d = (16 * ctx.resources.displayMetrics.density).toInt()
                    setPadding(d, d, d, d)
                }
            }
        },
        modifier = Modifier.fillMaxWidth().height(card.heightDp.dp).clip(RoundedCornerShape(20.dp)),
    )
}
