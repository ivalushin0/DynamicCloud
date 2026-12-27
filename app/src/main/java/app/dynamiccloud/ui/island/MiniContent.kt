package app.dynamiccloud.ui.island

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.PowerOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dynamiccloud.core.BudsBattery
import app.dynamiccloud.core.CallLive
import app.dynamiccloud.core.DefaultAlarmColor
import app.dynamiccloud.core.EventLive
import app.dynamiccloud.core.EventType
import app.dynamiccloud.core.FlashlightLive
import app.dynamiccloud.core.Live
import app.dynamiccloud.core.LiveUpdateLive
import app.dynamiccloud.core.LockLive
import app.dynamiccloud.core.PrivacyLive
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material.icons.rounded.ScreenshotMonitor
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.alpha
import androidx.compose.animation.core.animateFloat
import app.dynamiccloud.core.MediaLive
import app.dynamiccloud.core.NotificationLive
import app.dynamiccloud.core.ProgressLive
import app.dynamiccloud.core.TimerLive

val Green = Color(0xFF6DD58C)
val Red = Color(0xFFF28B82)
val Amber = Color(0xFFFDD663)
/** The colour of a ringing alarm, from Settings → Timers. */
@Composable
fun alarmTint(): Color =
    Color(app.dynamiccloud.Island.settings.state.collectAsState().value.alarmColor)

/**
 * The mini capsule: a slot left of the camera, the camera gap, a slot right of it.
 * [gap] is the camera pill width, [h] the capsule height.
 */
/**
 * Measured against this phone's status bar: icon glyphs ≈ 10dp (in a 13dp box), clock digits
 * 14sp regular/medium. The capsule uses the same so it reads as part of the status bar.
 */
val MiniIcon = 13.dp
val MiniArt = 16.dp
val MiniRing = 18.dp
val MiniText = 14.sp

@Composable
fun MiniContent(live: Live, gap: Dp, h: Dp) {
    if (live is EventLive && (
            live.type == EventType.CHARGING_ON ||
                live.type == EventType.CHARGING_OFF ||
                live.type == EventType.BATTERY_LOW ||
                live.type == EventType.BATTERY_FULL
            )
    ) {
        PowerPill(live, h)
        return
    }
    // Events with words: icon and value beside the camera, the words on a line underneath.
    if (live is EventLive && (live.type == EventType.HEADPHONES_ON || live.type == EventType.HEADPHONES_OFF)) {
        DevicePill(live, h)
        return
    }
    if (live is ProgressLive && live.kind == app.dynamiccloud.core.ProgressKind.TRANSFER) {
        TransferPill(live, h)
        return
    }
    if (live is EventLive && live.title.isNotEmpty()) {
        EventPill(live, gap, h)
        return
    }
    if (live is LockLive && !live.locked && live.face) {
        UnlockSquare(h)
        return
    }
    SymmetricRow(gap, h, { Left(live, h) }, { Right(live, h) })
}

/**
 * The row around the camera. Both sides get the width of the wider one, so the gap stays exactly
 * over the camera hole whatever is on either side.
 */
@Composable
fun SymmetricRow(gap: Dp, h: Dp, left: @Composable () -> Unit, right: @Composable () -> Unit) {
    val s = app.dynamiccloud.Island.settings.state.collectAsState().value
    // Tight like the status bar: the pill only grows by what it shows (both tunable).
    val slot = h * 0.7f
    val pad = s.miniEdgeDp.dp
    val cam = s.miniCameraGapDp.dp
    androidx.compose.ui.layout.Layout(
        content = {
            Box(Modifier.height(h).popIn(0), contentAlignment = Alignment.CenterStart) { left() }
            Box(Modifier.height(h).popIn(60), contentAlignment = Alignment.CenterEnd) { right() }
        },
        modifier = Modifier.height(h),
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val l = measurables[0].measure(loose)
        val r = measurables[1].measure(loose)
        val side = maxOf(l.width, r.width, slot.roundToPx())
        val p = pad.roundToPx()
        val g = (gap + cam * 2).roundToPx()
        layout(p + side + g + side + p, h.roundToPx()) {
            l.place(p, (h.roundToPx() - l.height) / 2)
            r.place(p + side + g + side - r.width, (h.roundToPx() - r.height) / 2)
        }
    }
}

/**
 * System event pill (DND, Wi-Fi, ringer mode, VPN, power save, airplane, Bluetooth watch…):
 * - When caption is hidden ([s.eventNoCaption]): compact 1-line camera pill (icon + value).
 * - Otherwise: clean Material 3 Expressive drop card below the camera with a 9-sided Cookie
 *   tonal badge, single crisp title, and tonal status chip — zero sharp corners or empty voids.
 */
@Composable
private fun EventPill(e: EventLive, gap: Dp, h: Dp) {
    val s = app.dynamiccloud.Island.settings.state.collectAsState().value
    val tint = Color(e.color)
    val glyph = when {
        e.type != EventType.RINGER_MODE -> e.type.icon()
        e.value == "Тихо" -> Icons.Rounded.NotificationsOff
        e.value == "Звук" -> Icons.AutoMirrored.Rounded.VolumeUp
        else -> e.type.icon()
    }
    if (e.type in s.eventNoCaption && e.value.isNotEmpty()) {
        SymmetricRow(
            gap,
            h,
            { Icon(glyph, null, tint = tint, modifier = Modifier.size(MiniIcon)) },
            {
                Text(
                    e.value,
                    color = tint,
                    fontSize = MiniText,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
        )
        return
    }
    val width = s.eventWidthDp.dp.coerceIn(240.dp, 340.dp)
    Box(Modifier.width(width).padding(top = h + 4.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.popIn(40, from = 0.5f)) { ShapedIcon(glyph, tint, 40.dp) }
            Spacer(Modifier.width(12.dp))
            Text(
                e.title,
                color = if (e.type == EventType.BATTERY_LOW) tint else Color.White,
                style = MaterialTheme.typography.titleSmallEmphasized,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).popIn(90, from = 0.92f, rise = 4.dp),
            )
            if (e.value.isNotEmpty()) {
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier
                        .popIn(140, from = 0.7f)
                        .clip(CircleShape)
                        .background(tint.copy(alpha = 0.20f))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        e.value,
                        color = tint,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * Unlocked by face, like Face ID on iPhone: the capsule drops into a small square under the
 * camera with a green face that winks. Fingerprint / PIN keep the small lock beside the camera.
 */
@Composable
private fun UnlockSquare(h: Dp) {
    val pop = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0.3f) }
    val scan = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    val hop = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    val wink = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(1f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        // 1. The face springs up while the square grows out of the camera.
        launch { pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 380f)) }
        // 2. A green ring sweeps round it — "recognised".
        kotlinx.coroutines.delay(120)
        scan.animateTo(1f, tween(420, easing = androidx.compose.animation.core.FastOutSlowInEasing))
        // 3. A little hop of joy, then the wink.
        launch {
            hop.animateTo(1f, tween(140, easing = androidx.compose.animation.core.FastOutSlowInEasing))
            hop.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.4f, stiffness = 500f))
        }
        kotlinx.coroutines.delay(160)
        wink.animateTo(0.08f, tween(110))
        wink.animateTo(1f, tween(170))
    }
    val lift = with(androidx.compose.ui.platform.LocalDensity.current) { 5.dp.toPx() }
    Box(Modifier.size(UnlockSide), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(
            Modifier.padding(top = h * 0.6f).size(42.dp).graphicsLayer {
                scaleX = pop.value; scaleY = pop.value
                alpha = pop.value.coerceIn(0f, 1f)
                translationY = -hop.value * lift
            },
        ) {
            val stroke = 2.4.dp.toPx()
            // Scan ring around the face, drawn as it sweeps.
            if (scan.value > 0f) {
                val ring = 2.dp.toPx()
                drawArc(
                    Green.copy(alpha = 0.9f), -90f, 360f * scan.value, false,
                    androidx.compose.ui.geometry.Offset(ring / 2, ring / 2),
                    androidx.compose.ui.geometry.Size(size.width - ring, size.height - ring),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(ring, cap = androidx.compose.ui.graphics.StrokeCap.Round),
                )
            }
            val inset = size.minDimension * 0.12f
            val face = size.minDimension - inset * 2
            val o = androidx.compose.ui.geometry.Offset(inset, inset)
            drawCircle(Green, face / 2 - stroke / 2, center, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
            val eyeY = o.y + face * 0.40f
            val eyeW = stroke * 1.25f
            val eyeH = face * 0.15f
            drawRoundRect(
                Green, androidx.compose.ui.geometry.Offset(o.x + face * 0.35f - eyeW / 2, eyeY - eyeH / 2),
                androidx.compose.ui.geometry.Size(eyeW, eyeH), androidx.compose.ui.geometry.CornerRadius(eyeW / 2),
            )
            val wh = (eyeH * wink.value).coerceAtLeast(eyeW)
            drawRoundRect(
                Green, androidx.compose.ui.geometry.Offset(o.x + face * 0.65f - eyeW / 2, eyeY - wh / 2),
                androidx.compose.ui.geometry.Size(eyeW, wh), androidx.compose.ui.geometry.CornerRadius(eyeW / 2),
            )
            drawArc(
                Green, 25f, 130f, false,
                androidx.compose.ui.geometry.Offset(o.x + face * 0.28f, o.y + face * 0.36f),
                androidx.compose.ui.geometry.Size(face * 0.44f, face * 0.36f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round),
            )
        }
    }
}

private val UnlockSide = 88.dp

@Composable
private fun Left(live: Live, h: Dp) {
    val icon = MiniIcon
    when (live) {
        is MediaLive -> live.art?.let { BitmapImage(it, Modifier.size(MiniArt), corner = 4.dp) }
            ?: AppIcon(live.pkg, MiniArt)
        is TimerLive -> Icon(if (live.ringing) Icons.Rounded.Alarm else Icons.Rounded.Timer, null, tint = if (live.ringing) alarmTint() else Color(DefaultAlarmColor), modifier = Modifier.size(icon))
        // Navigation shows the next manoeuvre arrow, like the Maps chip; others the app icon.
        is LiveUpdateLive -> if (live.navigation && live.largeIcon != null) BitmapImage(live.largeIcon, Modifier.size(MiniArt), corner = 0.dp) else AppIcon(live.pkg, MiniArt)
        is app.dynamiccloud.core.RecordingLive -> RecordingDot(live.kind)
        is app.dynamiccloud.core.HotspotLive -> Icon(Icons.Rounded.WifiTethering, null, tint = Green, modifier = Modifier.size(icon))
        is ProgressLive -> ProgressRing(
            live.pkg, live.kind, if (live.indeterminate) null else live.progress.toFloat() / live.max.coerceAtLeast(1), MaterialTheme.colorScheme.primary, MiniRing,
        )
        is FlashlightLive -> Icon(Icons.Rounded.FlashlightOn, null, tint = Amber, modifier = Modifier.size(icon))
        is LockLive -> LockIcon(live.locked, icon)
        is EventLive -> Icon(live.type.icon(), null, tint = Color(live.color), modifier = Modifier.size(icon))
        is NotificationLive -> live.avatar?.let { BitmapImage(it, Modifier.size(MiniArt), corner = MiniArt / 2) } ?: AppIcon(live.pkg, MiniArt)
        is CallLive -> Icon(Icons.Rounded.Call, null, tint = Green, modifier = Modifier.size(icon))
        is PrivacyLive -> Box(
            Modifier.size(18.dp).background(Green, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Videocam, null, tint = Color.Black, modifier = Modifier.size(12.dp)) }
    }
}

@Composable
private fun Right(live: Live, h: Dp) {
    val fs = MiniText
    val numStyle = MaterialTheme.typography.labelLarge.copy(fontSize = fs, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
    when (live) {
        is MediaLive -> {
            val s = app.dynamiccloud.Island.settings.state.collectAsState().value
            val barColor = when {
                s.playerBackground == app.dynamiccloud.core.PlayerBackground.SYSTEM -> MaterialTheme.colorScheme.primary
                s.useCoverColors && s.playerBackground != app.dynamiccloud.core.PlayerBackground.NONE -> coverTone(live.color, 0.78f) ?: Color.White
                else -> MaterialTheme.colorScheme.primary
            }
            AudioBars(live.isPlaying, barColor, Modifier.height(12.dp), barWidth = 2.dp)
        }

        is TimerLive -> {
            val now = rememberTicker()
            val label = if (live.ringing) {
                Regex("""\b\d{1,2}:\d{2}\b""").find(live.text)?.value ?: "Будильник"
            } else {
                timerText(live, now)
            }
            Text(
                label,
                color = if (live.ringing) alarmTint() else Color(DefaultAlarmColor),
                style = numStyle,
                maxLines = 1,
            )
        }
        is app.dynamiccloud.core.RecordingLive -> {
            val now = rememberTicker()
            Text(if (live.startedAt > 0) formatDuration(now - live.startedAt) else "", color = Red, style = numStyle, maxLines = 1)
        }
        is app.dynamiccloud.core.HotspotLive -> Unit
        is LiveUpdateLive -> {
            val now = rememberTicker()
            val value = if (live.navigation) live.chip ?: live.title.take(12) else liveUpdateValue(live, now)
            if (value.isNotEmpty()) {
                Text(value, color = Color(live.color), style = numStyle, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 72.dp))
            }
        }
        // The ring around the app icon already shows the progress, no numbers here.
        is ProgressLive -> Unit
        is FlashlightLive -> Text("Вкл", color = Amber, fontSize = fs, fontWeight = FontWeight.Medium)
        is LockLive -> Unit
        is EventLive -> Text(
            live.value.ifEmpty { live.title }, color = Color(live.color), style = numStyle,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 72.dp),
        )
        // With an avatar on the left, the app icon tells where it came from.
        is NotificationLive -> if (live.avatar != null) AppIcon(live.pkg, MiniIcon)
        is CallLive -> {
            val now = rememberTicker()
            val text = if (live.startedAt > 0L) formatDuration(now - live.startedAt)
            else live.subtitle.takeIf { it.isNotBlank() } ?: "Вызов"
            Text(text, color = Green, style = numStyle, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 72.dp))
        }
        is PrivacyLive -> Unit
    }
}

/** Red recording dot that breathes, with a mic or screen glyph — iPhone / Honor recording pill. */
@Composable
fun RecordingDot(kind: app.dynamiccloud.core.RecordingKind) {
    val allowed = LocalAnimationsAllowed.current
    val alpha = if (allowed) {
        androidx.compose.animation.core.rememberInfiniteTransition(label = "rec").animateFloat(
            1f, 0.35f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(900), androidx.compose.animation.core.RepeatMode.Reverse), label = "recDot",
        ).value
    } else 1f
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).alpha(alpha).background(Red, androidx.compose.foundation.shape.CircleShape))
        Spacer(Modifier.width(5.dp))
        Icon(
            if (kind == app.dynamiccloud.core.RecordingKind.SCREEN) Icons.Rounded.ScreenshotMonitor else Icons.Rounded.Mic,
            null, tint = Red, modifier = Modifier.size(MiniIcon),
        )
    }
}

/** The second activity in its own circle: just its most recognisable icon. */
@Composable
fun BubbleContent(live: Live, h: Dp) {
    val icon = MiniArt
    when (live) {
        is ProgressLive -> ProgressRing(live.pkg, live.kind, if (live.indeterminate) null else live.progress.toFloat() / live.max.coerceAtLeast(1), MaterialTheme.colorScheme.primary, MiniRing)
        is MediaLive -> live.art?.let { BitmapImage(it, Modifier.size(icon), corner = icon / 2) } ?: AppIcon(live.pkg, icon)
        is LiveUpdateLive -> AppIcon(live.pkg, icon)
        else -> Left(live, h)
    }
}

fun timerText(t: TimerLive, now: Long): String = when {
    !t.running -> t.text.ifEmpty { t.title }
    t.countDown -> formatDuration(t.base - now + 999)
    else -> formatDuration(now - t.base)
}

/** Closed lock while locked; opens with a little pop on unlock. */
@Composable
fun LockIcon(locked: Boolean, size: Dp) {
    val pop by animateFloatAsState(if (locked) 1f else 1.15f, tween(260), label = "lockPop")
    val tilt by animateFloatAsState(if (locked) 0f else -12f, tween(260), label = "lockTilt")
    AnimatedContent(locked, transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.7f)) togetherWith fadeOut() }, label = "lock") { l ->
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Icon(
                if (l) Icons.Rounded.Lock else Icons.Rounded.LockOpen, null,
                tint = if (l) Color.White else Green,
                modifier = Modifier.fillMaxSize().scale(pop).rotate(tilt),
            )
        }
    }
}

fun EventType.icon(): ImageVector = when (this) {
    EventType.CHARGING_ON -> Icons.Rounded.BatteryChargingFull
    EventType.CHARGING_OFF -> Icons.Rounded.PowerOff
    EventType.BATTERY_LOW -> Icons.Rounded.BatteryAlert
    EventType.BATTERY_FULL -> Icons.Rounded.BatteryFull
    EventType.HEADPHONES_ON, EventType.HEADPHONES_OFF -> Icons.Rounded.Headphones
    EventType.BLUETOOTH_ON -> Icons.Rounded.Bluetooth
    EventType.WIFI_ON -> Icons.Rounded.Wifi
    EventType.WIFI_OFF -> Icons.Rounded.WifiOff
    EventType.AIRPLANE_ON, EventType.AIRPLANE_OFF -> Icons.Rounded.AirplanemodeActive
    EventType.USB_ON, EventType.USB_OFF -> Icons.Rounded.Usb
    EventType.RINGER_MODE -> Icons.Rounded.Vibration
    EventType.BRIGHTNESS_MODE -> Icons.Rounded.BrightnessAuto
    EventType.UNLOCK -> Icons.Rounded.LockOpen
    EventType.FLASHLIGHT -> Icons.Rounded.FlashlightOn
    EventType.DND_ON, EventType.DND_OFF -> Icons.Rounded.DoNotDisturbOn
    EventType.POWER_SAVE_ON, EventType.POWER_SAVE_OFF -> Icons.Rounded.BatterySaver
    EventType.HOTSPOT_ON, EventType.HOTSPOT_OFF -> Icons.Rounded.WifiTethering
    EventType.VPN_ON, EventType.VPN_OFF -> Icons.Rounded.VpnKey
}

/** Width of the two-line pills (headphones, file transfer) that drop down from the camera. */
private val WidePill = 328.dp

/**
 * Material 3 Expressive drop pill below the camera: clean clearance for the camera hole on top,
 * then a single vertically centred row with tonal leading badge, two-line Google Sans text, and
 * a wavy progress indicator on the right.
 */
@Composable
private fun WideDropPill(
    h: Dp,
    leading: @Composable () -> Unit,
    label: String,
    title: String,
    trailing: @Composable () -> Unit,
) {
    Box(Modifier.width(WidePill).padding(top = h + 4.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.popIn(60, from = 0.5f)) { leading() }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).popIn(120, from = 0.92f, rise = 6.dp)) {
                Text(
                    label,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    title,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(12.dp))
            Box(Modifier.popIn(180, from = 0.5f)) { trailing() }
        }
    }
}

/** Headphones connected / disconnected: TWS L/R/Case card when metadata is present, else single ring. */
@Composable
private fun DevicePill(e: EventLive, h: Dp) {
    val buds = e.buds
    if (buds != null) {
        BudsPill(e, buds, h)
        return
    }
    val on = e.type == EventType.HEADPHONES_ON
    WideDropPill(
        h,
        leading = { ShapedIcon(Icons.Rounded.Headphones, if (on) Color(0xFF8AB4F8) else Color(0xFF9AA0A6), 44.dp) },
        label = if (on) "Подключено" else "Отключено",
        title = e.title,
        trailing = { e.progress?.takeIf { on }?.let { LevelRing(it, Color(e.color)) } },
    )
}

/** Unified Material 3 Expressive power & battery pill (charging, unplugged, full, low battery). */
@Composable
private fun PowerPill(e: EventLive, h: Dp) {
    val label = e.subtitle?.takeIf { it.isNotBlank() } ?: when (e.type) {
        EventType.CHARGING_ON -> "Питание подключено"
        EventType.CHARGING_OFF -> "Отключено от сети"
        EventType.BATTERY_FULL -> "Батарея заряжена"
        EventType.BATTERY_LOW -> "Подключите зарядку"
        else -> ""
    }
    val glyph = if (e.type == EventType.CHARGING_ON) Icons.Rounded.Bolt else e.type.icon()
    WideDropPill(
        h,
        leading = { ShapedIcon(glyph, Color(e.color), 44.dp) },
        label = label,
        title = e.title,
        trailing = { e.progress?.let { LevelRing(it, Color(e.color)) } },
    )
}

/** Google Pixel Buds Material 3 Expressive battery card (Left · Right · Case). */
@Composable
private fun BudsPill(e: EventLive, buds: BudsBattery, h: Dp) {
    Column(
        Modifier
            .width(WidePill)
            .padding(top = h + 4.dp, start = 14.dp, end = 14.dp, bottom = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.popIn(40, from = 0.5f)) { ShapedIcon(Icons.Rounded.Headphones, Color(0xFF8AB4F8), 40.dp) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).popIn(90, from = 0.92f, rise = 6.dp)) {
                Text("Подключено", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                Text(e.title, color = Color.White, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth().popIn(150, from = 0.94f, rise = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOfNotNull(
                buds.left?.let { Triple("L", it, buds.leftCharging) },
                buds.right?.let { Triple("R", it, buds.rightCharging) },
                buds.case?.let { Triple("Кейс", it, buds.caseCharging) },
            ).forEach { (slotLabel, pct, charging) ->
                val col = if (pct <= 20) Red else Green
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.CircularWavyProgressIndicator(
                            progress = { (pct / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxSize(),
                            color = col,
                            trackColor = col.copy(alpha = 0.22f),
                        )
                        Text("$pct", color = col, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(slotLabel, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        if (charging) {
                            Spacer(Modifier.width(2.dp))
                            Icon(Icons.Rounded.Bolt, null, tint = Green, modifier = Modifier.size(12.dp))
                        }
                    }
                }
            }
        }
    }
}

/** Charge level: an expressive wavy ring with the number inside. */
@Composable
private fun LevelRing(fraction: Float, color: Color) {
    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
        androidx.compose.material3.CircularWavyProgressIndicator(
            progress = { fraction.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxSize(),
            color = color, trackColor = color.copy(alpha = 0.22f),
        )
        Text("${(fraction * 100).toInt()}", color = color, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * Files arriving or leaving (Quick Share, Bluetooth): Material 3 Expressive 9-sided tonal share
 * badge, sender/progress eyebrow, clean title, and wavy ring with close button or percentage.
 */
@Composable
private fun TransferPill(p: ProgressLive, h: Dp) {
    val fraction = if (p.indeterminate) null else (p.progress.toFloat() / p.max.coerceAtLeast(1)).coerceIn(0f, 1f)
    val accent = MaterialTheme.colorScheme.primary
    val isQuickShare = "quick share" in p.title.lowercase()
    val source = if (isQuickShare) "Quick Share" else p.appName
    val label = if (fraction != null) "$source · ${(fraction * 100).toInt()}%" else source
    val cleanTitle = p.title.removePrefix("Quick Share:").trim().ifEmpty { p.title }
    WideDropPill(
        h,
        leading = { ShapedIcon(Icons.Rounded.Share, accent, 44.dp) },
        label = label,
        title = cleanTitle,
        trailing = {
            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                if (fraction == null) {
                    androidx.compose.material3.CircularWavyProgressIndicator(
                        Modifier.fillMaxSize(),
                        color = accent,
                        trackColor = accent.copy(alpha = 0.22f),
                    )
                } else {
                    androidx.compose.material3.CircularWavyProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxSize(),
                        color = accent,
                        trackColor = accent.copy(alpha = 0.22f),
                    )
                }
                if (p.cancel != null) {
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(accent.copy(alpha = 0.18f))
                            .clickable {
                                app.dynamiccloud.Island.actions.haptic()
                                app.dynamiccloud.Island.actions.send(p.cancel)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Close, "Отмена", tint = accent, modifier = Modifier.size(16.dp))
                    }
                } else if (fraction != null) {
                    Text(
                        "${(fraction * 100).toInt()}",
                        color = accent,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        },
    )
}
