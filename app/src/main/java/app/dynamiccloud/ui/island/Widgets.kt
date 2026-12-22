package app.dynamiccloud.ui.island

import android.graphics.Bitmap
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.dynamiccloud.Island
import app.dynamiccloud.core.Bounce
import app.dynamiccloud.core.ProgressKind
import app.dynamiccloud.core.Settings
import app.dynamiccloud.util.appIcon
import kotlinx.coroutines.delay

/** Whether looping animations may run now: screen on, visible, not in battery saver. */
val LocalAnimationsAllowed = compositionLocalOf { true }

/** Shared secondary text colour on dark capsule surfaces. */
val CapsuleDim = Color(0xFFB4B4B8)

/** Readable icon/text colour on top of an accent fill (WCAG contrast). */
fun onAccent(c: Color): Color = if (c.luminance() > 0.38f) Color.Black else Color.White

@Composable
fun ProvideAnimationsAllowed(allowed: Boolean, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalAnimationsAllowed provides allowed, content = content)

fun <T> islandSpring(s: Settings): FiniteAnimationSpec<T> = if (s.reduceAnimations) {
    tween((180 / s.animSpeed).toInt())
} else {
    spring(
        dampingRatio = when (s.bounce) {
            Bounce.NONE -> Spring.DampingRatioNoBouncy
            Bounce.NORMAL -> 0.66f
            Bounce.HIGH -> 0.55f
        },
        stiffness = Spring.StiffnessMediumLow * s.animSpeed * s.animSpeed,
    )
}

fun sizeSpring(s: Settings): FiniteAnimationSpec<IntSize> = islandSpring(s)

/**
 * Current wall-clock time that ticks every [periodMs] only while the overlay is resumed
 * (visible, screen on). With the screen off the coroutine is parked, nothing wakes the CPU.
 */
@Composable
fun rememberTicker(periodMs: Long = 1000): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, periodMs) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                now = System.currentTimeMillis()
                delay(periodMs - now % periodMs)
            }
        }
    }
    return now
}

fun formatDuration(ms: Long): String = app.dynamiccloud.util.formatDuration(ms)

@Composable
fun AppIcon(pkg: String, size: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val bmp = remember(pkg) { context.appIcon(pkg) }
    if (bmp != null) {
        Image(bmp.asImageBitmap(), null, modifier.size(size).clip(CircleShape), contentScale = ContentScale.Crop)
    } else {
        Box(modifier.size(size).clip(CircleShape).background(Color.DarkGray))
    }
}

@Composable
fun BitmapImage(bmp: Bitmap, modifier: Modifier, corner: Dp = 10.dp) {
    val image = remember(bmp) { bmp.asImageBitmap() }
    Image(image, null, modifier.clip(RoundedCornerShape(corner)), contentScale = ContentScale.Crop)
}

fun ProgressKind.icon() = when (this) {
    ProgressKind.DOWNLOAD -> Icons.Rounded.Download
    ProgressKind.UPLOAD -> Icons.Rounded.Upload
    ProgressKind.SYNC -> Icons.Rounded.Sync
    ProgressKind.INSTALL -> Icons.Rounded.InstallMobile
    ProgressKind.TRANSFER -> Icons.Rounded.Share
    ProgressKind.GENERIC -> null
}

fun ProgressKind.label() = when (this) {
    ProgressKind.DOWNLOAD -> "Скачивание"
    ProgressKind.UPLOAD -> "Отправка"
    ProgressKind.SYNC -> "Синхронизация"
    ProgressKind.INSTALL -> "Установка"
    ProgressKind.TRANSFER -> "Передача"
    ProgressKind.GENERIC -> "Выполняется"
}

/**
 * Discord-style progress: the app icon in the middle, a ring around it filling up, and a badge
 * with the kind (download / upload / sync / install). Unknown progress spins the arc.
 */
@Composable
fun ProgressRing(
    pkg: String,
    kind: ProgressKind,
    fraction: Float?,
    color: Color,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val allowed = LocalAnimationsAllowed.current
    val sweep by animateFloatAsState(fraction?.coerceIn(0f, 1f) ?: 0f, tween(400), label = "ring")
    val spin = if (fraction == null || kind == ProgressKind.SYNC) {
        if (allowed) {
            val t = rememberInfiniteTransition(label = "spin")
            t.animateFloat(0f, 360f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "spin").value
        } else 0f
    } else 0f
    val stroke = size * 0.09f
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = stroke.toPx()
            val inset = w / 2
            val arcSize = Size(this.size.width - w, this.size.height - w)
            drawArc(color.copy(alpha = 0.22f), 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(w))
            if (fraction == null) {
                drawArc(color, spin - 90f, 90f, false, Offset(inset, inset), arcSize, style = Stroke(w, cap = StrokeCap.Round))
            } else {
                drawArc(color, -90f, 360f * sweep, false, Offset(inset, inset), arcSize, style = Stroke(w, cap = StrokeCap.Round))
            }
        }
        AppIcon(pkg, size * 0.62f)
        kind.icon()?.let { icon ->
            Box(
                Modifier.align(Alignment.BottomEnd).size(size * 0.40f).clip(CircleShape).background(color).padding(size * 0.05f),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = Color.Black, modifier = Modifier.fillMaxSize().let { if (kind == ProgressKind.SYNC) it.rotate(-spin) else it })
            }
        }
    }
}

/**
 * Bars that follow the real audio (Visualizer on the output mix) when allowed, otherwise a
 * gentle idle motion while playing and flat bars on pause.
 *
 * Cheap on purpose: the levels are read in the draw phase of one Canvas, so a new FFT frame only
 * redraws (~20 times a second) — no recomposition and no 120 Hz spring animations.
 */
@Composable
fun AudioBars(playing: Boolean, color: Color, modifier: Modifier = Modifier, barWidth: Dp = 3.dp, bars: Int = 4) {
    val s by Island.settings.state.collectAsState()
    val allowed = LocalAnimationsAllowed.current
    val viz = Island.visualizer
    val available = remember(s.realVisualizer, playing) { viz.available() }
    val real = s.realVisualizer && playing && allowed && available
    if (real) {
        DisposableEffect(Unit) {
            viz.acquire()
            onDispose { viz.release() }
        }
    }
    val levels: State<FloatArray> = when {
        real -> viz.bands.collectAsState()
        playing && allowed && s.equalizer -> rememberIdleLevels(bars)
        else -> remember { mutableStateOf(FloatArray(bars) { 0.18f }) }
    }
    val spacing = barWidth * 0.8f
    Canvas(modifier.width(barWidth * bars + spacing * (bars - 1)).fillMaxHeight()) {
        val lv = levels.value
        val w = barWidth.toPx()
        val gap = spacing.toPx()
        for (i in 0 until bars) {
            val level = lv.getOrElse(i * lv.size / bars) { 0.2f }.coerceIn(0.12f, 1f)
            val bh = size.height * level
            drawRoundRect(color, Offset(i * (w + gap), (size.height - bh) / 2), Size(w, bh), CornerRadius(w / 2))
        }
    }
}

/** Fallback motion when the real visualizer is off: a few sines sampled at ~12 fps. */
@Composable
private fun rememberIdleLevels(bars: Int): State<FloatArray> {
    val state = remember { mutableStateOf(FloatArray(bars) { 0.3f }) }
    LaunchedEffect(bars) {
        val start = System.currentTimeMillis()
        while (true) {
            val t = (System.currentTimeMillis() - start) / 1000f
            state.value = FloatArray(bars) { i -> 0.55f + 0.35f * kotlin.math.sin(t * (3.1f + i * 1.7f) + i).toFloat() }
            delay(80)
        }
    }
    return state
}


/**
 * The cover colour at a given lightness (0..1), keeping its hue: a light tone for buttons, the
 * seek bar and the visualizer, a dark one for the background — like Material You builds tones
 * from a seed, so even a dark cover gives a readable accent.
 */
fun coverTone(color: Int?, lightness: Float, maxSaturation: Float = 0.5f): Color? {
    color ?: return null
    val hsl = FloatArray(3)
    androidx.core.graphics.ColorUtils.colorToHSL(color, hsl)
    // Muted like the music apps' own widgets (measured on Yandex Music's: s ≈ 0.25 at l ≈ 0.13).
    hsl[1] = hsl[1].coerceAtMost(maxSaturation)
    hsl[2] = lightness
    return Color(androidx.core.graphics.ColorUtils.HSLToColor(hsl))
}

/**
 * Deep tonal surface in the cover's colour: lightness clamped to a dark OLED-friendly range
 * (0.13..0.28) so white text and icons always meet WCAG contrast, with [lift] for subtle button plates.
 */
fun coverBackground(color: Int?, lift: Float = 0f): Color? {
    color ?: return null
    val hsl = FloatArray(3)
    androidx.core.graphics.ColorUtils.colorToHSL(color, hsl)
    hsl[1] = hsl[1].coerceAtMost(0.55f)
    hsl[2] = (hsl[2].coerceIn(0.13f, 0.28f) + lift).coerceAtMost(0.38f)
    return Color(androidx.core.graphics.ColorUtils.HSLToColor(hsl))
}

/**
 * Lively entrance for a piece of the capsule: it springs up from a little smaller and slightly
 * lower while fading in, [delayMs] after the capsule starts opening, so the parts arrive one after
 * another instead of all at once. Runs once per appearance; off when animations are reduced.
 */
@Composable
fun Modifier.popIn(delayMs: Int = 0, from: Float = 0.6f, rise: Dp = 4.dp): Modifier {
    if (!LocalAnimationsAllowed.current) return this
    val t = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        delay(delayMs.toLong())
        t.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.55f, stiffness = 420f))
    }
    val risePx = with(androidx.compose.ui.platform.LocalDensity.current) { rise.toPx() }
    return this.graphicsLayer {
        val v = t.value
        alpha = v.coerceIn(0f, 1f)
        val sc = from + (1f - from) * v
        scaleX = sc
        scaleY = sc
        translationY = (1f - v) * risePx
    }
}
