package app.dynamiccloud.ui.island

import android.os.SystemClock
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.dynamiccloud.Island
import app.dynamiccloud.core.CallLive
import app.dynamiccloud.core.DefaultAlarmColor
import app.dynamiccloud.core.FlashlightLive
import app.dynamiccloud.core.LiveUpdateLive
import app.dynamiccloud.core.MediaLive
import app.dynamiccloud.core.PlayerBackground
import app.dynamiccloud.core.ProgressLive
import app.dynamiccloud.core.TimerLive
import app.dynamiccloud.util.appLabel

private val STOP_ACTION_REGEX = Regex("стоп|останов|выключ|сброс|закрыт|отклон|stop|отмен|cancel|заверш|end|dismiss|turn off")
private val ALARM_TIME_REGEX = Regex("""\b\d{1,2}:\d{2}\b""")
private val ALARM_HELPER_REGEX = Regex("^(чтобы|нажмите|проведите|swipe|tap to|to dismiss|dismiss|turn off|slide)")

/**
 * Splits a ringing alarm notification's text (e.g. "пт 08:50 • Чтобы выключить…") into a crisp
 * primary time string and an optional meaningful label, filtering out system helper hints.
 */
fun parseAlarmDisplay(text: String, title: String): Pair<String, String?> {
    val parts = text.split('•', '·', '—', '\n').map { it.trim() }.filter { it.isNotEmpty() }
    val timePart = parts.firstOrNull { ALARM_TIME_REGEX.containsMatchIn(it) }
    val primary = timePart ?: parts.firstOrNull() ?: title.ifEmpty { "Будильник" }
    val rest = parts
        .filter { it != primary }
        .filterNot { ALARM_HELPER_REGEX.containsMatchIn(it.lowercase()) }
        .joinToString(" · ")
        .takeIf { it.isNotBlank() && it != title }
    return primary to rest
}

@Composable
private fun TitleText(text: String, color: Color = Color.White, maxLines: Int = 1) =
    Text(text, color = color, style = MaterialTheme.typography.titleMedium, maxLines = maxLines, overflow = TextOverflow.Ellipsis)

@Composable
private fun SubText(text: String, color: Color = CapsuleDim, maxLines: Int = 1, modifier: Modifier = Modifier) =
    Text(text, color = color, style = MaterialTheme.typography.bodyMedium, maxLines = maxLines, overflow = TextOverflow.Ellipsis, modifier = modifier)

/**
 * The player like the home-screen media widget: the cover alone on the left, full height; title,
 * artist, the squiggly seek bar and the buttons on the right. Background: the cover blurred
 * under a scrim (or a colour gradient / plain black).
 */
@Composable
fun PlayerCard(m: MediaLive) {
    val s = Island.settings.state.collectAsState().value
    val scheme = MaterialTheme.colorScheme
    // "Android colour": everything in the system accent (Material You), like the shade's player.
    val system = s.playerBackground == PlayerBackground.SYSTEM
    // Cover colours drive the buttons, the seek bar and the visualizer too (cover settings only).
    val coverColors = s.useCoverColors && s.playerBackground != PlayerBackground.NONE && !system
    val accent = if (system || !coverColors) scheme.primary else coverTone(m.color, 0.8f) ?: scheme.primary
    // Button plates: a step lighter than the background, the same hue (like the music widget).
    val plate = when {
        system -> scheme.onPrimaryContainer.copy(alpha = 0.12f)
        coverColors -> coverBackground(m.color, lift = 0.07f) ?: Color.White.copy(alpha = 0.10f)
        else -> Color.White.copy(alpha = 0.10f)
    }
    val contentColor = if (system) scheme.onPrimaryContainer else Color.White
    val contentDim = contentColor.copy(alpha = 0.72f)
    val playCorner by animateDpAsState(if (m.isPlaying) 14.dp else 23.dp, islandSpring(s), label = "playCorner")
    Box(
        Modifier
            .fillMaxWidth()
            .clickable {
                Island.actions.haptic()
                Island.media.open(m.pkg)
                Island.hub.collapse()
            },
    ) {
        when {
            s.playerBackground == PlayerBackground.COVER && m.art != null -> {
                // Blurred once in software (tiny copy, smooth upscale) instead of a RenderEffect
                // layer: a plain image always follows the capsule's rounded clip, also mid-animation.
                val soft = remember(m.art) {
                    android.graphics.Bitmap.createScaledBitmap(m.art, 24, 24, true).asImageBitmap()
                }
                androidx.compose.foundation.Image(
                    soft, null, Modifier.matchParentSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
                )
                Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.58f)))
            }
            s.playerBackground == PlayerBackground.GRADIENT && m.color != null -> coverBackground(m.color, lift = 0.05f)?.let { bg ->
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(bg, Color(0xFF0E0E0E)))))
            }
            // One solid colour taken from the cover, dark enough for white text.
            s.playerBackground == PlayerBackground.COVER_COLOR && m.color != null -> coverBackground(m.color)?.let { bg ->
                Box(Modifier.matchParentSize().background(bg))
            }
            system -> Box(Modifier.matchParentSize().background(scheme.primaryContainer))
            else -> Unit
        }
        // The camera row keeps the mini capsule's layout: the app (instead of the cover, which is
        // big below) left of the camera, the visualizer right of it — expanding barely changes it.
        val (gap, h) = LocalCamera.current
        Box(Modifier.fillMaxWidth().height(LocalTopInset.current), contentAlignment = Alignment.TopCenter) {
            SymmetricRow(
                gap, h,
                { AppIcon(m.pkg, MiniArt) },
                { AudioBars(m.isPlaying, accent, Modifier.height(12.dp), barWidth = 2.dp) },
            )
        }
        Row(
            Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp, top = LocalTopInset.current),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.popIn(60, from = 0.7f).size(112.dp).clip(RoundedCornerShape(18.dp))) {
                m.art?.let { BitmapImage(it, Modifier.matchParentSize(), corner = 18.dp) } ?: AppIcon(m.pkg, 112.dp)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f).popIn(140, from = 0.94f, rise = 6.dp)) {
                TitleText(m.title, color = contentColor)
                SubText(m.artist, color = contentDim)
                if (m.durationMs > 0) SeekRow(m, accent, contentColor, contentDim) else Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    m.customActions.getOrNull(0)?.let { CustomActionButton(it, plate, contentColor) }
                    FilledIconButton(
                        onClick = { Island.actions.haptic(); Island.media.previous() },
                        shapes = IconButtonDefaults.shapes(),
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = plate, contentColor = contentColor),
                        modifier = Modifier.size(40.dp),
                    ) { Icon(Icons.Rounded.SkipPrevious, "Предыдущий трек") }
                    FilledIconButton(
                        onClick = { Island.actions.haptic(); Island.media.playPause() },
                        shape = RoundedCornerShape(playCorner),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (system) scheme.primary else accent,
                            contentColor = if (system) scheme.onPrimary else onAccent(accent),
                        ),
                        modifier = Modifier.size(46.dp),
                    ) {
                        Icon(if (m.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (m.isPlaying) "Пауза" else "Играть", modifier = Modifier.size(26.dp))
                    }
                    FilledIconButton(
                        onClick = { Island.actions.haptic(); Island.media.next() },
                        shapes = IconButtonDefaults.shapes(),
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = plate, contentColor = contentColor),
                        modifier = Modifier.size(40.dp),
                    ) { Icon(Icons.Rounded.SkipNext, "Следующий трек") }
                    m.customActions.getOrNull(1)?.let { CustomActionButton(it, plate, contentColor) }
                }
            }
        }
    }
}

@Composable
private fun CustomActionButton(a: app.dynamiccloud.core.MediaAction, plate: Color, contentColor: Color) {
    FilledIconButton(
        onClick = { Island.actions.haptic(); Island.media.custom(a.action) },
        shapes = IconButtonDefaults.shapes(),
        colors = IconButtonDefaults.filledIconButtonColors(containerColor = plate, contentColor = contentColor),
        modifier = Modifier.size(40.dp),
    ) {
        val icon = a.icon
        if (icon != null) {
            val img = remember(icon) { icon.asImageBitmap() }
            Icon(img, a.name, tint = contentColor, modifier = Modifier.size(22.dp))
        } else {
            Text(a.name.take(2), color = contentColor)
        }
    }
}

@Composable
private fun SeekRow(m: MediaLive, accent: Color, contentColor: Color, dim: Color) {
    if (m.durationMs <= 0) return
    // Re-reads the clock twice a second while visible; the position itself is extrapolated.
    rememberTicker(500)
    val elapsed = if (m.isPlaying) ((SystemClock.elapsedRealtime() - m.positionAt) * m.speed).toLong() else 0L
    val pos = (m.positionMs + elapsed).coerceIn(0, m.durationMs)
    var dragging by remember { mutableStateOf<Float?>(null) }
    val fraction = dragging ?: (pos.toFloat() / m.durationMs)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            formatDuration((fraction * m.durationMs).toLong()),
            color = dim,
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
        )
        WavySeekBar(
            fraction = fraction,
            playing = m.isPlaying && dragging == null,
            dragging = dragging != null,
            color = accent,
            trackColor = contentColor.copy(alpha = 0.22f),
            enabled = Island.media.canSeek(),
            onDrag = { dragging = it },
            onSeek = {
                Island.media.seekTo((it * m.durationMs).toLong())
                dragging = null
            },
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        )
        Text(
            formatDuration(m.durationMs),
            color = dim,
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
        )
    }
}

/**
 * The Android 16 squiggly seek bar: wavy while playing, flat on pause, with the shade's upright
 * vertical pill thumb; tap / drag to seek.
 */
@Composable
private fun WavySeekBar(
    fraction: Float,
    playing: Boolean,
    dragging: Boolean,
    color: Color,
    trackColor: Color,
    enabled: Boolean,
    onDrag: (Float) -> Unit,
    onSeek: (Float) -> Unit,
    modifier: Modifier,
) {
    var width by remember { mutableFloatStateOf(1f) }
    var current by remember { mutableFloatStateOf(fraction) }
    val allowed = LocalAnimationsAllowed.current
    val latestOnDrag by rememberUpdatedState(onDrag)
    val latestOnSeek by rememberUpdatedState(onSeek)
    var input = Modifier.onSizeChanged { width = it.width.toFloat().coerceAtLeast(1f) }
    if (enabled) {
        input = input
            .pointerInput(enabled) { detectTapGestures { o -> latestOnSeek((o.x / width).coerceIn(0f, 1f)) } }
            .pointerInput(enabled) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> current = (o.x / width).coerceIn(0f, 1f); latestOnDrag(current) },
                    onDragEnd = { latestOnSeek(current) },
                    onDragCancel = { latestOnSeek(current) },
                    onHorizontalDrag = { change, d ->
                        change.consume()
                        current = (current + d / width).coerceIn(0f, 1f)
                        latestOnDrag(current)
                    },
                )
            }
    }
    Box(modifier.height(32.dp).then(input).semantics { contentDescription = "Перемотка" }, contentAlignment = Alignment.CenterStart) {
        LinearWavyProgressIndicator(
            progress = { fraction },
            color = color,
            trackColor = trackColor,
            amplitude = { if (playing && allowed) 1f else 0f },
            wavelength = WavyProgressIndicatorDefaults.LinearDeterminateWavelength,
            waveSpeed = if (playing && allowed) WavyProgressIndicatorDefaults.LinearDeterminateWavelength else 0.dp,
            stopSize = 0.dp,
            modifier = Modifier.fillMaxWidth(),
        )
        // Iconic Android 16 upright vertical pill thumb marking the live playhead.
        Canvas(Modifier.fillMaxWidth().height(32.dp)) {
            val thumbW = (if (dragging) 5.dp else 4.dp).toPx()
            val thumbH = (if (dragging) 20.dp else 16.dp).toPx()
            val cx = (size.width * fraction.coerceIn(0f, 1f)).coerceIn(thumbW / 2f, size.width - thumbW / 2f)
            drawRoundRect(
                color = color,
                topLeft = Offset(cx - thumbW / 2f, (size.height - thumbH) / 2f),
                size = Size(thumbW, thumbH),
                cornerRadius = CornerRadius(thumbW / 2f),
            )
        }
    }
}

@Composable
fun RoundButton(icon: ImageVector, bg: Color, tint: Color, size: Dp, description: String? = null, onClick: () -> Unit) {
    FilledIconButton(
        onClick = { Island.actions.haptic(); onClick() },
        shapes = IconButtonDefaults.shapes(),
        colors = IconButtonDefaults.filledIconButtonColors(containerColor = bg, contentColor = tint),
        modifier = Modifier.size(size),
    ) {
        Icon(icon, description, modifier = Modifier.size(size * 0.5f))
    }
}

@Composable
fun TimerCard(t: TimerLive) {
    val now = rememberTicker()
    val tint = if (t.ringing) alarmTint() else Color(DefaultAlarmColor)
    val (alarmPrimary, alarmSub) = remember(t.ringing, t.text, t.title) {
        if (t.ringing) parseAlarmDisplay(t.text, t.title) else ("" to null)
    }
    val type = MaterialTheme.typography
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().clickable {
                if (!Island.actions.send(t.contentIntent)) Island.actions.launchApp(t.pkg)
                Island.hub.collapse()
            },
        ) {
            Box(Modifier.popIn(60, from = 0.5f)) {
                ShapedIcon(if (t.ringing) Icons.Rounded.Alarm else Icons.Rounded.Timer, tint, 46.dp)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f).popIn(120, from = 0.92f, rise = 6.dp)) {
                Text(
                    t.title.ifEmpty { if (t.ringing) "Будильник" else "Таймер" },
                    color = CapsuleDim,
                    style = type.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val mainDisplay = if (t.ringing) alarmPrimary else timerText(t, now)
                val displayStyle = if (mainDisplay.length > 9) type.headlineMediumEmphasized else type.displaySmallEmphasized
                Text(
                    mainDisplay,
                    color = tint,
                    style = displayStyle.copy(fontFeatureSettings = "tnum"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!alarmSub.isNullOrEmpty()) {
                    Text(
                        alarmSub,
                        color = Color(0xFFDADCE0),
                        style = type.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (t.actions.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                t.actions.take(3).forEach { a ->
                    ActivityButton(
                        a = a,
                        accent = tint,
                        modifier = Modifier.weight(1f),
                        prominentStop = true,
                        stopColor = if (t.ringing) tint else Red,
                    )
                }
            }
        }
    }
}

/**
 * The Android notification template, as Google draws a promoted / progress notification:
 * a header (app icon, app name, status), title and text with the large icon on the right,
 * then the progress bar and the actions as text buttons.
 */
/**
 * A Live Activity in Material 3 Expressive terms: the icon on a tonal shape, a small label and an
 * emphasized title, the one number that matters (ETA, time, percent) large in the accent colour,
 * then the wavy progress and a row of expressive tonal buttons.
 */
@Composable
private fun LiveActivity(
    leading: @Composable () -> Unit,
    label: String,
    title: String,
    value: String,
    accent: Color,
    actions: List<app.dynamiccloud.core.NotifAction>,
    onClick: () -> Unit,
    subtitle: String = "",
    prominentStop: Boolean = false,
    progress: @Composable (() -> Unit)? = null,
) {
    val type = MaterialTheme.typography
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 18.dp, end = 18.dp, top = 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.popIn(80, from = 0.5f)) { leading() }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f).popIn(140, from = 0.92f, rise = 6.dp)) {
                Text(label, color = CapsuleDim, style = type.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (title.isNotEmpty()) {
                    Text(title, color = Color.White, style = type.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (subtitle.isNotEmpty()) {
                    Text(subtitle, color = CapsuleDim, style = type.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (value.isNotEmpty()) {
                Spacer(Modifier.width(10.dp))
                Text(
                    value,
                    color = accent,
                    style = type.headlineSmallEmphasized.copy(fontFeatureSettings = "tnum"),
                    maxLines = 1,
                    modifier = Modifier.widthIn(max = 120.dp).popIn(200, from = 0.7f),
                )
            }
        }
        if (progress != null) {
            Spacer(Modifier.height(14.dp))
            Box(Modifier.popIn(240, from = 0.96f, rise = 6.dp)) { progress() }
        }
        if (actions.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().popIn(300, from = 0.9f, rise = 8.dp)) {
                actions.take(3).forEach { a -> ActivityButton(a, accent, Modifier.weight(1f), prominentStop = prominentStop) }
            }
        }
    }
}

/** The leading icon of an activity on a tonal Material shape. */
@Composable
fun ShapedIcon(icon: ImageVector, tint: Color, size: Dp = 48.dp) {
    Box(
        Modifier.size(size).clip(MaterialShapes.Cookie9Sided.toShape()).background(tint.copy(alpha = 0.22f)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.5f)) }
}

/** Expressive action button: stop/dismiss actions can render as filled primary pills and collapse cleanly. */
@Composable
private fun ActivityButton(
    a: app.dynamiccloud.core.NotifAction,
    accent: Color,
    modifier: Modifier,
    prominentStop: Boolean = false,
    stopColor: Color = Color(0xFFD93025),
) {
    val stop = STOP_ACTION_REGEX.containsMatchIn(a.title.lowercase())
    val onClick = {
        Island.actions.haptic()
        Island.actions.send(a.intent)
        if (stop) Island.hub.collapse()
    }
    if (stop && prominentStop) {
        Button(
            onClick = onClick,
            shapes = ButtonDefaults.shapes(),
            colors = ButtonDefaults.buttonColors(containerColor = stopColor, contentColor = onAccent(stopColor)),
            modifier = modifier,
        ) {
            Text(a.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    } else {
        val tint = if (stop) Red else accent
        FilledTonalButton(
            onClick = onClick,
            shapes = ButtonDefaults.shapes(),
            colors = ButtonDefaults.filledTonalButtonColors(containerColor = tint.copy(alpha = 0.22f), contentColor = tint),
            modifier = modifier,
        ) {
            Text(a.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun ProgressCard(p: ProgressLive) {
    val fraction = if (p.indeterminate) null else p.progress.toFloat() / p.max.coerceAtLeast(1)
    val accent = MaterialTheme.colorScheme.primary
    val isTransfer = p.kind == app.dynamiccloud.core.ProgressKind.TRANSFER
    val cleanTitle = if (isTransfer) p.title.removePrefix("Quick Share:").trim().ifEmpty { p.title } else p.title
    val label = if (isTransfer && "quick share" in p.title.lowercase()) "Quick Share" else "${p.kind.label()} · ${p.appName}"
    LiveActivity(
        leading = {
            if (isTransfer) ShapedIcon(Icons.Rounded.Share, accent, 48.dp)
            else ProgressRing(p.pkg, p.kind, fraction, accent, 48.dp)
        },
        label = label,
        title = cleanTitle,
        value = fraction?.let { "${(it * 100).toInt()}%" }.orEmpty(),
        accent = accent,
        actions = listOfNotNull(p.cancel?.let { app.dynamiccloud.core.NotifAction("Отмена", it, null) }),
        onClick = {
            if (!Island.actions.send(p.contentIntent)) Island.actions.launchApp(p.pkg)
            Island.hub.collapse()
        },
        progress = { WavyLine(fraction, accent) },
    )
}

/**
 * The one progress line used everywhere (player, rides, orders, downloads): Material 3's wavy
 * indicator, as in Android 16. Waves while something is happening, sweeps when the end is unknown.
 */
@Composable
fun WavyLine(fraction: Float?, color: Color, modifier: Modifier = Modifier.fillMaxWidth()) {
    val allowed = LocalAnimationsAllowed.current
    val track = Color.White.copy(alpha = 0.22f)
    if (fraction == null) {
        if (allowed) {
            LinearWavyProgressIndicator(modifier = modifier, color = color, trackColor = track)
        } else {
            LinearWavyProgressIndicator(progress = { 0f }, modifier = modifier, color = color, trackColor = track, amplitude = { 0f })
        }
    } else {
        LinearWavyProgressIndicator(
            progress = { fraction.coerceIn(0f, 1f) },
            modifier = modifier,
            color = color,
            trackColor = track,
            amplitude = { if (allowed && it < 1f) 1f else 0f },
            waveSpeed = if (allowed) WavyProgressIndicatorDefaults.LinearDeterminateWavelength else 0.dp,
        )
    }
}

/** Screen / voice recording in the notification template, the stop button in red. */
@Composable
fun RecordingCard(r: app.dynamiccloud.core.RecordingLive) {
    val now = rememberTicker()
    val screen = r.kind == app.dynamiccloud.core.RecordingKind.SCREEN
    LiveActivity(
        leading = { ShapedIcon(if (screen) Icons.Rounded.Videocam else Icons.Rounded.Mic, Red) },
        label = LocalContext.current.appLabel(r.pkg),
        title = r.title.ifEmpty { if (screen) "Запись экрана" else "Запись звука" },
        value = if (r.startedAt > 0) formatDuration(now - r.startedAt) else "",
        accent = Red,
        actions = r.actions,
        prominentStop = true,
        onClick = {
            if (!Island.actions.send(r.contentIntent)) Island.actions.launchApp(r.pkg)
            Island.hub.collapse()
        },
    )
}

/** Ongoing phone call in Google Phone Material 3 Expressive style. */
@Composable
fun CallCard(c: CallLive) {
    val now = rememberTicker()
    LiveActivity(
        leading = {
            c.avatar?.let { BitmapImage(it, Modifier.size(48.dp), corner = 24.dp) }
                ?: ShapedIcon(Icons.Rounded.Call, Green)
        },
        label = c.subtitle.ifEmpty { if (c.startedAt > 0L) "Идёт вызов" else "Вызов…" },
        title = c.caller,
        value = if (c.startedAt > 0L) formatDuration(now - c.startedAt) else "",
        accent = Green,
        actions = c.actions,
        prominentStop = true,
        onClick = {
            if (!Island.actions.send(c.contentIntent)) Island.actions.launchApp(c.pkg)
            Island.hub.collapse()
        },
    )
}

/** Android 16 Live Update, drawn like Google's own promoted notification. */
@Composable
fun LiveUpdateCard(u: LiveUpdateLive) {
    if (u.navigation) {
        NavigationCard(u)
        return
    }
    val now = rememberTicker()
    val accent = Color(u.color)
    LiveActivity(
        leading = {
            if (u.largeIcon != null) {
                Box(Modifier.size(48.dp)) {
                    BitmapImage(u.largeIcon, Modifier.size(48.dp), corner = 14.dp)
                    Box(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .size(22.dp)
                            .background(Color.Black, CircleShape)
                            .padding(2.dp),
                    ) {
                        AppIcon(u.pkg, 18.dp)
                    }
                }
            } else {
                AppIcon(u.pkg, 48.dp)
            }
        },
        label = u.appName,
        title = u.title,
        subtitle = u.text,
        value = liveUpdateValue(u, now),
        accent = accent,
        actions = u.actions,
        onClick = {
            if (!Island.actions.send(u.contentIntent)) Island.actions.launchApp(u.pkg)
            Island.hub.collapse()
        },
        progress = if (u.hasProgress) ({ SegmentedProgress(u, accent) }) else null,
    )
}

/** Turn-by-turn navigation card in Google Maps Material 3 Expressive dark-emerald style. */
@Composable
fun NavigationCard(u: LiveUpdateLive) {
    val eta = liveUpdateValue(u, rememberTicker())
    Box(
        Modifier
            .fillMaxWidth()
            .background(Color(0xFF113825))
            .clickable {
                if (!Island.actions.send(u.contentIntent)) Island.actions.launchApp(u.pkg)
                Island.hub.collapse()
            },
    ) {
        val (gap, h) = LocalCamera.current
        Box(Modifier.fillMaxWidth().height(LocalTopInset.current), contentAlignment = Alignment.TopCenter) {
            SymmetricRow(
                gap, h,
                { AppIcon(u.pkg, MiniArt) },
                {
                    if (eta.isNotEmpty()) {
                        Text(eta, color = Color(0xFFA8DAB5), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                },
            )
        }
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp, top = LocalTopInset.current)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF1E563B)),
                    contentAlignment = Alignment.Center,
                ) {
                    u.largeIcon?.let { BitmapImage(it, Modifier.size(34.dp), corner = 6.dp) }
                        ?: Icon(Icons.Rounded.TurnRight, null, tint = Color(0xFFA8DAB5), modifier = Modifier.size(30.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(u.title, color = Color.White, style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (u.text.isNotEmpty()) {
                        Text(u.text, color = Color(0xFFC4EED0), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (u.actions.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    u.actions.take(3).forEach { a ->
                        val stop = STOP_ACTION_REGEX.containsMatchIn(a.title.lowercase())
                        FilledTonalButton(
                            onClick = { Island.actions.haptic(); Island.actions.send(a.intent) },
                            shapes = ButtonDefaults.shapes(),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = if (stop) Color(0xFF4A2525) else Color(0xFF1E4D36),
                                contentColor = if (stop) Color(0xFFFFDAD6) else Color(0xFFC4EED0),
                            ),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(a.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

/** What a Live Update shows on the right: its short status, a countdown / timer, or a percentage. */
fun liveUpdateValue(u: LiveUpdateLive, now: Long): String = when {
    !u.chip.isNullOrEmpty() -> u.chip
    u.chronometerBase > 0 -> if (u.countDown) formatDuration(u.chronometerBase - now + 999) else formatDuration(now - u.chronometerBase)
    u.max > 0 && !u.indeterminate -> "${u.progress * 100 / u.max}%"
    else -> ""
}

@Composable
private fun SegmentedProgress(u: LiveUpdateLive, accent: Color) {
    val total = u.max.takeIf { it > 0 } ?: u.segments.sumOf { it.first }.coerceAtLeast(1)
    val fraction = if (u.indeterminate) null else (u.progress.toFloat() / total).coerceIn(0f, 1f)
    // Colour of the segment the ride / order is in now (Android's ProgressStyle segments).
    var acc = 0
    val segColor = u.segments.firstOrNull { (len, _) -> acc += len; u.progress < acc }?.second?.takeIf { it != 0 }?.let { Color(it) } ?: accent
    val tracker = remember(u.tracker) { u.tracker?.asImageBitmap() }
    Box(Modifier.fillMaxWidth().height(if (tracker != null) 28.dp else 14.dp), contentAlignment = Alignment.Center) {
        WavyLine(fraction, segColor)
        Canvas(Modifier.fillMaxWidth().height(28.dp)) {
            val y = size.height / 2
            u.points.forEach { (pos, color) ->
                val cx = size.width * pos / total
                val divW = 3.dp.toPx()
                val divH = 14.dp.toPx()
                val haloW = 5.dp.toPx()
                val haloH = 16.dp.toPx()
                drawRoundRect(
                    color = Color.Black,
                    topLeft = Offset(cx - haloW / 2f, y - haloH / 2f),
                    size = Size(haloW, haloH),
                    cornerRadius = CornerRadius(haloW / 2f),
                )
                drawRoundRect(
                    color = if (color != 0) Color(color) else accent,
                    topLeft = Offset(cx - divW / 2f, y - divH / 2f),
                    size = Size(divW, divH),
                    cornerRadius = CornerRadius(divW / 2f),
                )
            }
            if (tracker != null && fraction != null) {
                val badgeR = 11.5.dp.toPx()
                val cx = (size.width * fraction).coerceIn(badgeR + 1.5.dp.toPx(), size.width - badgeR - 1.5.dp.toPx())
                drawCircle(Color.Black, badgeR + 1.5.dp.toPx(), Offset(cx, y))
                drawCircle(segColor, badgeR, Offset(cx, y))
                val sz = 15.dp.toPx().toInt()
                drawImage(
                    image = tracker,
                    dstOffset = androidx.compose.ui.unit.IntOffset((cx - sz / 2f).toInt(), (y - sz / 2f).toInt()),
                    dstSize = androidx.compose.ui.unit.IntSize(sz, sz),
                    colorFilter = ColorFilter.tint(onAccent(segColor)),
                )
            }
        }
    }
}

@Composable
fun FlashlightCard(f: FlashlightLive) {
    val actions = Island.actions
    val max = remember { actions.torchMaxLevel() }
    var level by remember(f.on) { mutableFloatStateOf(actions.torchLevel().toFloat()) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundButton(
            if (f.on) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
            if (f.on) Amber else MaterialTheme.colorScheme.surfaceContainerHighest, if (f.on) Color.Black else Color.White, 56.dp, "Фонарик",
        ) { actions.toggleTorch() }
        Spacer(Modifier.width(14.dp))
        if (max > 1 && f.on) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Яркость фонарика · ${(level * 100f / max).toInt().coerceIn(1, 100)}%",
                    color = CapsuleDim,
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                )
                Slider(
                    value = level, onValueChange = { level = it; actions.setTorchLevel(it.toInt()) },
                    valueRange = 1f..max.toFloat(),
                    colors = SliderDefaults.colors(thumbColor = Amber, activeTrackColor = Amber, inactiveTrackColor = Color.White.copy(alpha = 0.2f)),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            TitleText(if (f.on) "Фонарик включён" else "Фонарик")
        }
    }
}
