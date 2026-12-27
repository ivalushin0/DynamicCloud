package app.dynamiccloud.ui.island

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import app.dynamiccloud.Island
import app.dynamiccloud.core.CallLive
import app.dynamiccloud.core.CapsuleMode
import app.dynamiccloud.core.EventLive
import app.dynamiccloud.core.EventType
import app.dynamiccloud.core.FlashlightLive
import app.dynamiccloud.core.Geometry
import app.dynamiccloud.core.Gesture
import app.dynamiccloud.core.GestureAction
import app.dynamiccloud.core.GlowStyle
import app.dynamiccloud.core.IslandHub
import app.dynamiccloud.core.IslandMode
import app.dynamiccloud.core.IslandState
import app.dynamiccloud.core.Live
import app.dynamiccloud.core.LiveUpdateLive
import app.dynamiccloud.core.LockLive
import app.dynamiccloud.core.MediaLive
import app.dynamiccloud.core.NotificationLive
import app.dynamiccloud.core.PrivacyLive
import app.dynamiccloud.core.ProgressLive
import app.dynamiccloud.core.Settings
import app.dynamiccloud.core.TapBehavior
import app.dynamiccloud.core.TimerLive
import app.dynamiccloud.ui.theme.DynamicCloudTheme
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs

/** What decides a cross-fade: changing only the data inside the same kind just recomposes. */
private data class ContentKey(val mode: IslandMode, val id: String)

private fun IslandState.contentKey(): ContentKey = when (mode) {
    IslandMode.MINI -> ContentKey(mode, primary?.let { it::class.simpleName + it.key + ((it as? EventLive)?.type ?: "") } ?: "")
    IslandMode.EXPANDED -> ContentKey(mode, expandedKey.orEmpty())
    else -> ContentKey(mode, "")
}

/** Empty strip beside the camera that the expanded view starts with. */
val LocalTopInset = androidx.compose.runtime.compositionLocalOf { 0.dp }

/** Camera gap and capsule height, so an expanded view can keep the mini row's layout on top. */
val LocalCamera = androidx.compose.runtime.compositionLocalOf { 0.dp to 0.dp }

@Composable
fun IslandOverlay(geometry: StateFlow<Geometry>, onContentSize: (Int, Int) -> Unit) {
    val g by geometry.collectAsState()
    val state by Island.hub.state.collectAsState()
    val s by Island.settings.state.collectAsState()
    val density = LocalDensity.current
    val allowed = state.env.screenOn && !(state.env.powerSave && s.pauseInPowerSave) && !s.reduceAnimations

    val gap = with(density) { g.collapsedW.toDp() }
    val h = with(density) { g.collapsedH.toDp() }
    val screenW = with(density) { g.screenW.toDp() }
    val wideW = min(s.expandedWidthDp.dp, screenW - 16.dp)

    DynamicCloudTheme(dark = true) {
        ProvideAnimationsAllowed(allowed) {
            Box(Modifier.fillMaxSize()) {
                Column(
                    Modifier
                        .align(Alignment.TopCenter)
                        // Measured without the window's current height: the window follows the
                        // content, so a pill that grows (two-line event) must not be squeezed.
                        .wrapContentHeight(Alignment.Top, unbounded = true)
                        .offset { IntOffset(g.windowShiftX, g.top) }
                        .onSizeChanged { onContentSize(it.width, g.top + it.height) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CapsuleWithBubble(state, s, gap, h, wideW)
                    // A second notification waits as a small pill under the capsule.
                    AnimatedVisibility(
                        state.mode == IslandMode.BANNER && state.banners.size > 1,
                        enter = fadeIn() + slideInVertically { -it / 2 },
                        exit = fadeOut() + slideOutVertically { -it / 2 },
                    ) {
                        state.banners.getOrNull(1)?.let { SecondBanner(it, wideW * 0.8f) }
                    }
                }
            }
        }
    }
}

/**
 * The capsule stays centred on the camera; the second activity sits in a separate circle to its
 * left (iPhone's "minimal" presentation, mirrored: the right side is crowded by status icons).
 * The layout reserves the same width on the other side so the centre never moves.
 */
@Composable
private fun CapsuleWithBubble(state: IslandState, s: Settings, gap: Dp, h: Dp, wideW: Dp) {
    val secondary = state.secondary.takeIf { state.mode == IslandMode.MINI }
    // Keep the last one so the exit animation still has something to draw.
    val last = remember { androidx.compose.runtime.mutableStateOf<Live?>(null) }
    if (secondary != null) last.value = secondary
    val spacing = 6.dp
    Layout(
        content = {
            Capsule(state, s, gap, h, wideW)
            AnimatedVisibility(secondary != null, enter = fadeIn() + scaleIn(initialScale = 0.4f), exit = fadeOut() + scaleOut(targetScale = 0.4f)) {
                last.value?.let { Bubble(it, h) }
            }
        },
    ) { measurables, constraints ->
        val capsule = measurables[0].measure(constraints.copy(minWidth = 0, minHeight = 0))
        // AnimatedVisibility emits no node while hidden.
        val bubble = measurables.getOrNull(1)?.measure(constraints.copy(minWidth = 0, minHeight = 0))
        val side = if (bubble != null && bubble.width > 0) bubble.width + spacing.roundToPx() else 0
        val width = capsule.width + side * 2
        layout(width, maxOf(capsule.height, bubble?.height ?: 0)) {
            capsule.place(side, 0)
            // Left of the capsule: the status bar icons on the right sit closer to the camera.
            bubble?.place(0, 0)
        }
    }
}

@Composable
private fun Bubble(live: Live, h: Dp) {
    Box(
        Modifier
            .size(h)
            .clip(CircleShape)
            .background(Color.Black)
            .semantics { contentDescription = describe(live) }
            .pointerInput(live.key) {
                detectTapGestures(
                    onTap = { Island.actions.haptic(); Island.hub.expand(live.key) },
                    onLongPress = { Island.actions.hapticLong(); openLive(live) },
                )
            },
        contentAlignment = Alignment.Center,
    ) { BubbleContent(live, h) }
}

@Composable
private fun Capsule(state: IslandState, s: Settings, gap: Dp, h: Dp, wideW: Dp) {
    val mode = state.mode
    val round = mode == IslandMode.COLLAPSED || mode == IslandMode.MINI
    // The radius follows the size on every frame (never animated on its own), so the capsule
    // can't look square for a moment while it grows: a pill when thin, cornerRadius when big.
    // Mini content (event pills included) keeps the camera pill's curvature, so a pill that
    // drops down becomes an even rounded rectangle instead of a blob; bigger views use the
    // corner setting. The cap moves smoothly between the two.
    val wideDrop = mode == IslandMode.MINI && (
        (state.primary as? EventLive)?.let {
            it.type == EventType.HEADPHONES_ON ||
                it.type == EventType.HEADPHONES_OFF ||
                it.type == EventType.CHARGING_ON ||
                it.type == EventType.CHARGING_OFF ||
                it.type == EventType.BATTERY_LOW ||
                it.type == EventType.BATTERY_FULL ||
                (it.title.isNotEmpty() && (it.type !in s.eventNoCaption || it.value.isEmpty()))
        } == true ||
            (state.primary as? ProgressLive)?.kind == app.dynamiccloud.core.ProgressKind.TRANSFER
        )
    val cap by animateDpAsState(
        when {
            wideDrop -> 28.dp
            mode == IslandMode.MINI || mode == IslandMode.COLLAPSED -> h / 2
            else -> s.cornerRadiusDp.dp
        },
        islandSpring(s),
        label = "corner",
    )
    val shape = remember(cap) { CapsuleShape(cap) }

    val glow = remember { Animatable(0f) }
    LaunchedEffect(state.glow?.id) {
        if (state.glow != null) {
            glow.snapTo(1f)
            glow.animateTo(0f, tween(1500))
        } else {
            // The glow was cleared before its fade could run (screen off, capsule hidden: no
            // frames). Without this the outline stayed at full strength until the next notification.
            glow.snapTo(0f)
        }
    }
    val glowColor = Color(state.glow?.color ?: s.defaultColor)
    val bg = if (mode == IslandMode.COLLAPSED && !s.collapsedVisible) Color.Transparent else Color.Black

    var modifier = Modifier
        .clip(shape)
        .background(bg)
        .drawBehind {
            val gVal = glow.value
            if (s.glowStyle == GlowStyle.BACKGROUND && gVal > 0f) {
                drawRect(lerpOverBlack(glowColor, gVal * 0.45f))
            }
        }
        .drawWithContent {
            drawContent()
            val gVal = glow.value
            if (s.glowStyle == GlowStyle.BORDER && gVal > 0f) {
                val stroke = 2.dp.toPx()
                val half = stroke / 2f
                val r = minOf(cap.toPx(), size.height / 2f, size.width / 2f)
                drawRoundRect(
                    color = glowColor.copy(alpha = gVal),
                    topLeft = Offset(half, half),
                    size = Size((size.width - stroke).coerceAtLeast(0f), (size.height - stroke).coerceAtLeast(0f)),
                    cornerRadius = CornerRadius((r - half).coerceAtLeast(0f)),
                    style = Stroke(stroke),
                )
            }
        }
        .semantics { contentDescription = state.primary?.let { describe(it) } ?: "Dynamic Cloud" }
    if (round) modifier = modifier.then(capsuleGestures(state, s))

    // The shape and colour live on a Box of our own around AnimatedContent: Compose 1.12 does not
    // paint a background passed as AnimatedContent's modifier.
    Box(modifier) {
    AnimatedContent(
        targetState = state.contentKey(),
        transitionSpec = {
            // New content grows in slightly while the capsule springs to its size; the old one
            // shrinks a little as it fades, so the change reads as one motion.
            (
                (fadeIn(tween(200, delayMillis = 60)) + androidx.compose.animation.scaleIn(spring(dampingRatio = 0.7f, stiffness = 380f), initialScale = 0.9f))
                    togetherWith (fadeOut(tween(90)) + androidx.compose.animation.scaleOut(tween(120), targetScale = 0.94f))
                )
                .using(SizeTransform(clip = true) { _, _ -> sizeSpring(s) })
        },
        // Grow from the camera outwards: the default TopStart slid the new content to the left.
        contentAlignment = Alignment.TopCenter,
        label = "capsule",
    ) { key ->
        // Always read the latest state, while keeping the last non-null content for this branch
        // so exiting animations fade out smoothly instead of snapping to an empty box.
        val st = Island.hub.state.collectAsState().value
        val lastPrimary = remember(key) { mutableStateOf(st.primary) }
        if (st.mode == IslandMode.MINI && st.primary != null) lastPrimary.value = st.primary
        val lastBanner = remember(key) { mutableStateOf(st.banners.firstOrNull()) }
        if (st.mode == IslandMode.BANNER && st.banners.isNotEmpty()) lastBanner.value = st.banners.firstOrNull()
        val lastExpanded = remember(key) { mutableStateOf(st.lives[key.id]) }
        if (st.mode == IslandMode.EXPANDED && key.id != IslandHub.TOOLS) {
            st.lives[key.id]?.let { lastExpanded.value = it }
        }
        // Clipped to the capsule shape itself too: while it fades in, the content is drawn in its
        // own translucent layer that the outer rounded clip does not reach, so its corners showed
        // square until the fade ended and then snapped round.
        Box(Modifier.clip(shape)) {
            when (key.mode) {
                IslandMode.COLLAPSED -> Box(Modifier.size(gap, h))
                IslandMode.MINI -> (st.primary ?: lastPrimary.value)?.let { MiniContent(it, gap, h) } ?: Box(Modifier.size(gap, h))
                IslandMode.BANNER -> (st.banners.firstOrNull() ?: lastBanner.value)?.let {
                    Box(Modifier.animateContentSize(sizeSpring(s))) { BannerContent(it, st.bannerExpanded, st.replying, gap, h, wideW) }
                } ?: Box(Modifier.size(gap, h))
                IslandMode.EXPANDED -> Expanded(
                    live = if (key.id == IslandHub.TOOLS) null else st.lives[key.id] ?: lastExpanded.value,
                    s = s,
                    gap = gap,
                    h = h,
                    width = wideW,
                )
            }
        }
    }
    }
}

/** Rounded rectangle whose radius is half the current height, capped at [maxRadius]. */
private class CapsuleShape(private val maxRadius: Dp) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(
        size: androidx.compose.ui.geometry.Size,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.unit.Density,
    ): androidx.compose.ui.graphics.Outline {
        val r = minOf(with(density) { maxRadius.toPx() }, size.height / 2f, size.width / 2f)
        return androidx.compose.ui.graphics.Outline.Rounded(
            androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, size.height, androidx.compose.ui.geometry.CornerRadius(r)),
        )
    }
}

private fun lerpOverBlack(c: Color, t: Float) = Color(c.red * t, c.green * t, c.blue * t, 1f)

private fun capsuleGestures(state: IslandState, s: Settings): Modifier = Modifier
    .pointerInput(s.gestures, s.tapBehavior, state.primary?.key) {
        val double = s.gestures[Gesture.DOUBLE_TAP]?.takeIf { it != GestureAction.NONE }
        detectTapGestures(
            onTap = { onTap(longPress = false) },
            onDoubleTap = if (double != null) { _ -> runGesture(Gesture.DOUBLE_TAP) } else null,
            onLongPress = { onTap(longPress = true) },
        )
    }
    .pointerInput(s.gestures) {
        var total = 0f
        detectHorizontalDragGestures(
            onDragStart = { total = 0f },
            onDragEnd = {
                val threshold = 24.dp.toPx()
                if (abs(total) < threshold) return@detectHorizontalDragGestures
                // Several activities: a swipe brings the next one to the front (ColorOS / HyperOS).
                val st = Island.hub.state.value
                if (st.secondary != null) {
                    Island.actions.haptic()
                    Island.hub.cycleFocus(forward = total < 0)
                } else {
                    runGesture(if (total > 0) Gesture.SWIPE_RIGHT else Gesture.SWIPE_LEFT)
                }
            },
            onHorizontalDrag = { _, d -> total += d },
        )
    }
    .pointerInput(state.event?.type) {
        if (state.event == null) return@pointerInput
        var totalY = 0f
        detectVerticalDragGestures(
            onDragStart = { totalY = 0f },
            onDragEnd = {
                if (totalY < -28.dp.toPx()) {
                    Island.actions.haptic()
                    Island.hub.clearEvent()
                }
            },
            onVerticalDrag = { _, d -> totalY += d },
        )
    }

/**
 * Tap / long press on the capsule. With an activity: one opens it in the capsule, the other opens
 * its app (which is which is a setting; iPhone opens the app on tap). Idle: the gesture setting.
 */
private fun onTap(longPress: Boolean) {
    val s = Island.settings.value
    val front = Island.hub.state.value.front?.takeIf { it.isActivity() }
    val event = Island.hub.state.value.event
    if (event != null && front == null) return
    if (front == null) {
        runGesture(if (longPress) Gesture.LONG_PRESS else Gesture.TAP)
        return
    }
    // Small things stay small, like on iPhone / One UI: charging just widens the capsule for a

    // The hotspot has nothing to expand: a tap opens its settings.
    if (front is app.dynamiccloud.core.HotspotLive) {
        Island.actions.haptic()
        openLive(front)
        return
    }
    if (front is FlashlightLive && !longPress) {
        Island.actions.haptic()
        Island.actions.toggleTorch()
        return
    }
    // A ringing alarm always opens in the capsule.
    val forceExpand = front is TimerLive && front.ringing
    val expand = forceExpand || (s.tapBehavior == TapBehavior.EXPAND) != longPress
    if (longPress) Island.actions.hapticLong() else Island.actions.haptic()
    if (expand) Island.hub.expand(front.key) else openLive(front)
}

private fun runGesture(gesture: Gesture) {
    val action = Island.settings.value.gestures[gesture] ?: GestureAction.NONE
    when (action) {
        GestureAction.NONE -> return
        GestureAction.EXPAND, GestureAction.QUICK_APPS, GestureAction.OPEN_LAST_NOTIFICATION -> {
            val front = Island.hub.state.value.front?.takeIf { it.isActivity() }
            Island.hub.expand(if (action == GestureAction.EXPAND && front != null) front.key else IslandHub.TOOLS)
        }
        else -> Island.actions.run(action)
    }
    Island.actions.haptic()
}

/** Activities that have an expanded view (lock, events, privacy and banners do not). */
fun Live.isActivity() = this !is LockLive && this !is EventLive && this !is NotificationLive && this !is PrivacyLive

/** Opens the app behind an activity, like tapping it on iPhone. */
fun openLive(live: Live) {
    val a = Island.actions
    when (live) {
        is MediaLive -> Island.media.open(live.pkg)
        is CallLive -> if (!a.send(live.contentIntent)) a.launchApp(live.pkg)
        is TimerLive -> if (!a.send(live.contentIntent)) a.launchApp(live.pkg)
        is ProgressLive -> if (!a.send(live.contentIntent)) a.launchApp(live.pkg)
        is LiveUpdateLive -> if (!a.send(live.contentIntent)) a.launchApp(live.pkg)
        is FlashlightLive -> a.toggleTorch()
        is app.dynamiccloud.core.RecordingLive -> if (!a.send(live.contentIntent)) a.launchApp(live.pkg)
        is app.dynamiccloud.core.HotspotLive -> a.startActivity(android.content.Intent("android.settings.TETHER_SETTINGS"))
        else -> Unit
    }
    Island.hub.collapse()
}

fun describe(live: Live): String = when (live) {
    is MediaLive -> "Музыка: ${live.title}, ${live.artist}"
    is CallLive -> "Звонок: ${live.caller}"
    is PrivacyLive -> "Камера активна"
    is TimerLive -> if (live.ringing) "Будильник: ${live.title}" else "Таймер: ${live.title}"
    is ProgressLive -> "${live.kind.label()}: ${live.appName}"
    is LiveUpdateLive -> "${live.appName}: ${live.title}"
    is FlashlightLive -> "Фонарик включён"
    is app.dynamiccloud.core.RecordingLive -> if (live.kind == app.dynamiccloud.core.RecordingKind.SCREEN) "Запись экрана" else "Запись звука"
    is app.dynamiccloud.core.HotspotLive -> "Точка доступа включена"
    is LockLive -> if (live.locked) "Заблокировано" else "Разблокировано"
    is EventLive -> "${live.title} ${live.value}"
    is NotificationLive -> "${live.appName}: ${live.title}"
}

@Composable
private fun Expanded(live: Live?, s: Settings, gap: Dp, h: Dp, width: Dp) {
    // The strip beside the camera stays empty in camera mode; cards draw their background under it.
    // Content starts below the whole camera row, so nothing can touch the hole.
    val inset = if (s.mode == CapsuleMode.CAMERA) h + 6.dp else 8.dp
    var dragY by remember { mutableFloatStateOf(0f) }
    val pullY by animateDpAsState(
        with(LocalDensity.current) { (dragY * 0.35f).coerceIn(-24.dp.toPx(), 0f).toDp() },
        islandSpring(s),
        label = "pullY",
    )
    Box(
        Modifier
            .width(width)
            .offset(y = pullY)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { dragY = 0f },
                    onDragEnd = {
                        if (dragY < -36.dp.toPx()) Island.hub.collapse()
                        dragY = 0f
                    },
                    onDragCancel = { dragY = 0f },
                    onVerticalDrag = { _, d -> dragY = (dragY + d).coerceAtMost(0f) },
                )
            }
            .animateContentSize(sizeSpring(s)),
    ) {
        CompositionLocalProvider(LocalTopInset provides inset, LocalCamera provides (gap to h)) {
            if (live is MediaLive) {
                PlayerCard(live)
            } else if (live is LiveUpdateLive && live.navigation) {
                NavigationCard(live)
            } else {
                Column {
                    Spacer(Modifier.height(inset))
                    when (live) {
                        is TimerLive -> TimerCard(live)
                        is ProgressLive -> ProgressCard(live)
                        is LiveUpdateLive -> LiveUpdateCard(live)
                        is CallLive -> CallCard(live)
                        is FlashlightLive -> FlashlightCard(live)
                        is app.dynamiccloud.core.RecordingLive -> RecordingCard(live)
                        else -> ToolsPanel(s)
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun SecondBanner(n: NotificationLive, width: Dp) {
    Row(
        Modifier
            .padding(top = 6.dp)
            .widthIn(max = width)
            .clip(RoundedCornerShape(50))
            .background(Color.Black)
            .pointerInput(n.key) { detectTapGestures { Island.hub.showBanner(n) } }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        n.avatar?.let { BitmapImage(it, Modifier.size(24.dp), corner = 12.dp) } ?: AppIcon(n.pkg, 24.dp)
        Spacer(Modifier.width(8.dp))
        Text(
            n.title + if (n.text.isNotEmpty()) ": " + n.text else "", color = Color.White,
            style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}
