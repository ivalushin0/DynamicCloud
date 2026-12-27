package app.dynamiccloud.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.MotionEvent
import android.view.RoundedCorner
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import app.dynamiccloud.Island
import app.dynamiccloud.core.CallLive
import app.dynamiccloud.core.CapsuleMode
import app.dynamiccloud.core.Environment
import app.dynamiccloud.core.FlashlightLive
import app.dynamiccloud.core.Geometry
import app.dynamiccloud.core.HotspotLive
import app.dynamiccloud.core.IslandMode
import app.dynamiccloud.core.LiveUpdateLive
import app.dynamiccloud.core.LockLive
import app.dynamiccloud.core.PrivacyLive
import app.dynamiccloud.core.ProgressLive
import app.dynamiccloud.core.RecordingLive
import app.dynamiccloud.core.Settings
import app.dynamiccloud.core.TimerLive
import app.dynamiccloud.ui.island.IslandOverlay
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Hosts the capsule in a TYPE_ACCESSIBILITY_OVERLAY window. The window is kept as small as the
 * capsule (plus a touch margin) so it never steals touches from the status bar; it grows to a
 * large box only while the capsule is growing and shrinks back once the content has settled.
 */
class IslandService : AccessibilityService() {
    private val wm by lazy { getSystemService(WindowManager::class.java) }
    private var root: FrameLayout? = null
    private var owner: OverlayOwner? = null
    private var events: SystemEvents? = null
    private val jobs = mutableListOf<Job>()
    private var shrinkJob: Job? = null

    private val params = WindowManager.LayoutParams(
        0, 0,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        BASE_FLAGS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        title = "DynamicCloud"
    }

    /** Last measured size of the drawn capsule (with its glow margin). */
    private var contentW = 0
    private var contentH = 0

    override fun onServiceConnected() {
        super.onServiceConnected()
        running.value = true
        Island.actions.attach(this)
        events = SystemEvents(this).also { it.start() }
        geometryFlow.value = measureGeometry()
        addOverlay()
        SystemIntegration.applyHeadsUp(this, capsuleRunning = true)
        // The status bar battery always stays; undo the hiding older versions did while charging.
        SystemIntegration.setBatteryHidden(this, false)
        app.dynamiccloud.util.Smartspace.start(this)
        app.dynamiccloud.util.Widgets.start(this)
        jobs += Island.scope.launch {
            Island.settings.state.map { listOf(it.enabled, it.notificationsEnabled, it.replaceHeadsUp, it.notifStyle) }.distinctUntilChanged()
                .collect { SystemIntegration.applyHeadsUp(this@IslandService, capsuleRunning = true) }
        }

        jobs += Island.scope.launch {
            Island.hub.state.map { it.mode }.distinctUntilChanged().collect { onModeChanged() }
        }
        jobs += Island.scope.launch {
            Island.hub.state.map { it.replying }.distinctUntilChanged().collect { setFocusable(it) }
        }
        jobs += Island.scope.launch {
            combine(Island.hub.state.map { it.env }.distinctUntilChanged(), Island.settings.state) { env, s -> env to s }
                .collect { (env, s) ->
                    val visible = isOverlayVisible(env, s)
                    root?.visibility = if (visible) android.view.View.VISIBLE else android.view.View.INVISIBLE
                    owner?.setActive(visible)
                    Island.visualizer.paused = !visible
                }
        }
        // While an event pill is up the status bar icons step back, so the pill is alone up there.
        jobs += Island.scope.launch {
            combine(Island.hub.state, Island.settings.state) { st, s ->
                s.hideStatusIconsForEvents && st.mode == IslandMode.MINI && st.primary is app.dynamiccloud.core.EventLive &&
                    isOverlayVisible(st.env, s)
            }.distinctUntilChanged().collect { app.dynamiccloud.util.StatusBarIcons.set(this@IslandService, it) }
        }
        jobs += Island.scope.launch {
            Island.settings.state.map { listOf(it.mode, it.offsetX, it.offsetY, it.extraWidth, it.extraHeight) }
                .distinctUntilChanged().collect {
                    geometryFlow.value = measureGeometry()
                    layoutWindow(grow = false)
                }
        }
        jobs += Island.scope.launch {
            Island.settings.state.map {
                listOf(it.dynTimer, it.dynProgress, it.dynRecording, it.dynFlashlight, it.dynHotspot, it.liveUpdates, it.lockIndicator, it.dynCall, it.dynPrivacy)
            }.distinctUntilChanged().collect { flags ->
                val dynTimer = flags[0]
                val dynProgress = flags[1]
                val dynRecording = flags[2]
                val dynFlashlight = flags[3]
                val dynHotspot = flags[4]
                val liveUpdates = flags[5]
                val lockIndicator = flags[6]
                val dynCall = flags[7]
                val dynPrivacy = flags[8]
                Island.hub.removeWhere { live ->
                    (!dynTimer && live is TimerLive) ||
                        (!dynProgress && live is ProgressLive) ||
                        (!dynRecording && live is RecordingLive) ||
                        (!dynFlashlight && live is FlashlightLive) ||
                        (!dynHotspot && live is HotspotLive) ||
                        (!liveUpdates && live is LiveUpdateLive) ||
                        (!lockIndicator && live is LockLive) ||
                        (!dynCall && live is CallLive) ||
                        (!dynPrivacy && live is PrivacyLive)
                }
            }
        }
    }

    private fun isOverlayVisible(env: Environment, s: Settings): Boolean =
        s.enabled && env.screenOn && (!env.landscape || s.showInLandscape) && !(env.shadeOpen && s.hideWithShade)

    private fun addOverlay() {
        val owner = OverlayOwner().also { this.owner = it }
        val compose = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
            // The capsule never takes focus (only while typing a reply): after a hardware / adb key
            // Android leaves touch mode and outlines the focused element in blue, and that outline
            // stayed on the capsule.
            isFocusable = false
            isFocusableInTouchMode = false
            defaultFocusHighlightEnabled = false
            setContent {
                IslandOverlay(
                    geometry = geometryFlow,
                    onContentSize = { w, h -> onContentSize(w, h) },
                )
            }
        }
        val frame = object : FrameLayout(this) {
            override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
                if (ev.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                    onOutsideTouch()
                    return false
                }
                if (ev.actionMasked == MotionEvent.ACTION_DOWN && Island.hub.state.value.expanded) Island.hub.scheduleExpandTimeout()
                return super.dispatchTouchEvent(ev)
            }
        }
        frame.defaultFocusHighlightEnabled = false
        composeView = compose
        frame.addView(compose, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        owner.attach(frame)
        owner.setActive(true)
        root = frame
        Island.actions.hapticView = frame
        val g = geometryFlow.value
        contentW = g.collapsedW
        contentH = g.top + g.collapsedH
        regionMode = installTouchRegion(frame)
        if (regionMode) {
            touchRect.set(g.centerX - contentW / 2 - pad(), 0, g.centerX + contentW / 2 + pad(), contentH + pad())
            applySize(g.screenW, contentH + pad())
        } else {
            applySize(contentW + pad() * 2, contentH + pad())
        }
        runCatching { wm.addView(frame, params) }
    }

    private fun onOutsideTouch() {
        val s = Island.hub.state.value
        when {
            s.replying -> Island.hub.setReplying(false)
            s.expanded -> Island.hub.collapse()
            s.bannerExpanded -> Island.hub.setBannerExpanded(false)
        }
    }

    /** 32dp capsule + 2×8dp = 48dp touch target (Material minimum). */
    private fun pad() = (8 * resources.displayMetrics.density).toInt()

    private fun onModeChanged() {
        val mode = Island.hub.state.value.mode
        if (regionMode) {
            // Room for the whole animation before it starts; shrinking waits for the settle.
            if (mode == IslandMode.EXPANDED || mode == IslandMode.BANNER) applySize(geometryFlow.value.screenW, maxHeight(geometryFlow.value))
            return
        }
        layoutWindow(grow = mode == IslandMode.EXPANDED || mode == IslandMode.BANNER || mode == IslandMode.MINI)
    }

    private fun onContentSize(w: Int, h: Int) {
        contentW = w
        contentH = h
        if (regionMode) {
            // Width never changes (no sideways jumps); only the height follows the capsule, so a
            // small capsule doesn't redraw a 1440×1450 surface on every visualizer frame.
            val g = geometryFlow.value
            touchRect.set(g.centerX - w / 2 - pad(), 0, g.centerX + w / 2 + pad(), h + pad())
            root?.invalidate()
            val needH = h + pad()
            if (needH > params.height) applySize(g.screenW, needH)
            shrinkJob?.cancel()
            shrinkJob = Island.scope.launch {
                delay(SETTLE_MS)
                val m = Island.hub.state.value.mode
                if (m != IslandMode.EXPANDED && m != IslandMode.BANNER) applySize(g.screenW, contentH + pad())
            }
            return
        }
        val shift = kotlin.math.abs(geometryFlow.value.windowShiftX)
        val needW = w + 2 * shift + pad() * 2
        val needH = h + pad()
        if (needW > params.width || needH > params.height) {
            applySize(needW, needH)
        }
        // Shrink once the size stops changing (end of the animation).
        shrinkJob?.cancel()
        shrinkJob = Island.scope.launch {
            delay(SETTLE_MS)
            val s = kotlin.math.abs(geometryFlow.value.windowShiftX)
            applySize(contentW + 2 * s + pad() * 2, contentH + pad())
        }
    }

    /** Grow to a big box right away so the animation is never clipped; shrinking happens on settle. */
    private fun layoutWindow(grow: Boolean) {
        val g = geometryFlow.value
        if (regionMode) {
            applySize(g.screenW, contentH + pad())
            return
        }
        if (grow) {
            val maxW = g.screenW
            val maxH = (g.top + (g.screenH * 0.55f)).toInt()
            applySize(maxW, maxH)
        } else {
            applySize(contentW + pad() * 2, contentH + pad())
        }
    }

    private fun maxHeight(g: Geometry) = (g.top + g.screenH * 0.45f).toInt()

    /**
     * With hidden-API access (system app) the window gets a touchable region like SystemUI's own
     * floating windows: the window stays full width and never moves or resizes — no jumps while
     * the capsule animates — and only the capsule itself takes touches.
     */
    private var regionMode = false
    private val touchRect = android.graphics.Rect()

    private fun installTouchRegion(view: android.view.View): Boolean = runCatching {
        val listenerClass = Class.forName("android.view.ViewTreeObserver\$OnComputeInternalInsetsListener")
        val infoClass = Class.forName("android.view.ViewTreeObserver\$InternalInsetsInfo")
        val setTouchableInsetsMethod = infoClass.getMethod("setTouchableInsets", Int::class.javaPrimitiveType)
        val touchableRegionField = infoClass.getField("touchableRegion")
        lateinit var listener: Any
        listener = java.lang.reflect.Proxy.newProxyInstance(listenerClass.classLoader, arrayOf(listenerClass)) { _, method, args ->
            when (method.name) {
                "onComputeInternalInsets" -> {
                    val info = args!![0]
                    setTouchableInsetsMethod.invoke(info, TOUCHABLE_INSETS_REGION)
                    val region = touchableRegionField.get(info) as android.graphics.Region
                    if (view.visibility == android.view.View.VISIBLE) region.set(touchRect) else region.setEmpty()
                    null
                }
                "hashCode" -> System.identityHashCode(listener)
                "equals" -> args?.get(0) === listener
                else -> null
            }
        }
        android.view.ViewTreeObserver::class.java.getMethod("addOnComputeInternalInsetsListener", listenerClass)
            .invoke(view.viewTreeObserver, listener)
        true
    }.getOrDefault(false)

    private fun applySize(w: Int, h: Int) {
        val g = geometryFlow.value
        val width = w.coerceIn(1, g.screenW)
        val height = h.coerceAtLeast(1)
        val desiredX = g.centerX - width / 2
        val x = desiredX.coerceIn(0, (g.screenW - width).coerceAtLeast(0))
        val shift = desiredX - x
        if (shift != g.windowShiftX) geometryFlow.value = g.copy(windowShiftX = shift)
        if (params.width == width && params.height == height && params.x == x && params.y == 0) return
        params.width = width
        params.height = height
        params.x = x
        params.y = 0
        root?.let { runCatching { wm.updateViewLayout(it, params) } }
    }

    private var composeView: ComposeView? = null

    private fun setFocusable(focusable: Boolean) {
        composeView?.let {
            it.isFocusable = focusable
            it.isFocusableInTouchMode = focusable
            if (!focusable) it.clearFocus()
        }
        params.flags = if (focusable) BASE_FLAGS and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv() else BASE_FLAGS
        root?.let { runCatching { wm.updateViewLayout(it, params) } }
    }

    private fun measureGeometry(): Geometry {
        val s = Island.settings.value
        val metrics = wm.maximumWindowMetrics
        val bounds = metrics.bounds
        val insets = metrics.windowInsets
        val density = resources.displayMetrics.density
        // The bounding rect reaches from the screen edge down to the hole; the path is the hole itself.
        val cutout = insets.displayCutout?.let { dc ->
            dc.cutoutPath?.let { path ->
                val r = android.graphics.RectF().also { path.computeBounds(it, true) }
                android.graphics.Rect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt()).takeIf { !it.isEmpty }
            } ?: dc.boundingRectTop.takeIf { !it.isEmpty }
        }
        val corner = insets.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius ?: (40 * density).toInt()
        val statusBar = insets.getInsets(WindowInsets.Type.statusBars()).top

        val baseH: Int
        val baseW: Int
        val centerX: Int
        val top: Int
        if (cutout != null && s.mode == CapsuleMode.CAMERA) {
            // Exactly the camera hole: idle, the capsule is invisible around it.
            val ring = 0
            baseH = cutout.height() + ring * 2
            baseW = maxOf(cutout.width() + ring * 2, baseH)
            centerX = cutout.centerX()
            top = cutout.centerY() - baseH / 2
        } else {
            baseH = (32 * density).toInt()
            baseW = (110 * density).toInt()
            centerX = bounds.width() / 2
            top = statusBar + (6 * density).toInt()
        }
        val h = (baseH + s.extraHeight).coerceAtLeast((12 * density).toInt())
        return Geometry(
            screenW = bounds.width(),
            screenH = bounds.height(),
            centerX = centerX + s.offsetX,
            // Taller or shorter around the same centre, so the camera stays in the middle.
            top = (top - (h - baseH) / 2 + s.offsetY).coerceAtLeast(0),
            collapsedW = (baseW + s.extraWidth).coerceAtLeast(h),
            collapsedH = h,
            screenCornerPx = corner,
        )
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        Island.hub.env { it.copy(landscape = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE) }
        geometryFlow.value = measureGeometry()
        layoutWindow(grow = false)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            checkShade()
            return
        }
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName || pkg == "com.android.systemui") return
        if ("inputmethod" in pkg || "keyboard" in pkg) return
        Island.hub.env { it.copy(foregroundPkg = pkg) }
    }

    private val windowBounds = android.graphics.Rect()

    /**
     * The pulled-down shade is SystemUI's NotificationShade window covering the whole screen
     * (TYPE_SYSTEM). On the lock screen the same window is the keyguard, so it counts only unlocked.
     */
    private fun checkShade() {
        val env = Island.hub.state.value.env
        if (!env.screenOn) return
        val screenH = geometryFlow.value.screenH
        val open = !env.locked && runCatching {
            windows.any { w ->
                w.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_SYSTEM &&
                    windowBounds.also { w.getBoundsInScreen(it) }.height() >= screenH * 0.9f
            }
        }.getOrDefault(false)
        if (open != env.shadeOpen) Island.hub.env { it.copy(shadeOpen = open) }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        teardown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        teardown()
        super.onDestroy()
    }

    private fun teardown() {
        if (root == null && jobs.isEmpty()) return
        SystemIntegration.applyHeadsUp(this, capsuleRunning = false)
        SystemIntegration.setBatteryHidden(this, false)
        app.dynamiccloud.util.StatusBarIcons.set(this, false)
        app.dynamiccloud.util.Smartspace.stop()
        app.dynamiccloud.util.Widgets.stop()
        Island.actions.hapticView = null
        jobs.forEach { it.cancel() }
        jobs.clear()
        shrinkJob?.cancel()
        shrinkJob = null
        events?.stop()
        events = null
        root?.let { runCatching { wm.removeView(it) } }
        root = null
        composeView = null
        owner?.destroy()
        owner = null
        Island.actions.detach()
        running.value = false
    }

    override fun onCreate() {
        super.onCreate()
        running.value = true
    }

    companion object {
        private const val SETTLE_MS = 320L
        private const val TOUCHABLE_INSETS_REGION = 3
        private const val BASE_FLAGS = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED

        private val geometryFlow = MutableStateFlow(Geometry())
        val geometry: StateFlow<Geometry> = geometryFlow

        val running = MutableStateFlow(false)

        fun isEnabled(context: Context): Boolean {
            val enabled = android.provider.Settings.Secure.getString(context.contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            return enabled.split(':').any { it.startsWith(context.packageName + "/") }
        }
    }
}
