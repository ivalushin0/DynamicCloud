package app.dynamiccloud.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class IslandMode { COLLAPSED, MINI, BANNER, EXPANDED }

/** Device state the capsule reacts to. */
data class Environment(
    val screenOn: Boolean = true,
    val locked: Boolean = false,
    val foregroundPkg: String? = null,
    val shadeOpen: Boolean = false,
    val powerSave: Boolean = false,
    val landscape: Boolean = false,
)

data class IslandState(
    val lives: Map<String, Live> = emptyMap(),
    /** Banners waiting / showing, newest first. */
    val banners: List<NotificationLive> = emptyList(),
    val event: EventLive? = null,
    val expanded: Boolean = false,
    /** Key of the live/card the expanded view opened on. */
    val expandedKey: String? = null,
    val bannerExpanded: Boolean = false,
    val replying: Boolean = false,
    val glow: Glow? = null,
    val env: Environment = Environment(),
    /** Activity the user swiped to the front; otherwise priority decides. */
    val focusKey: String? = null,
    /** System notification style: the sender flashes in the mini capsule for a moment. */
    val peek: NotificationLive? = null,
) {
    /** Persistent activities sorted by priority, highest first. */
    val sorted: List<Live> get() = lives.values.sortedByDescending { it.priority }

    /** Activity shown around the camera. */
    val front: Live? get() = lives[focusKey]?.takeIf { it !is LockLive } ?: sorted.firstOrNull()

    val primary: Live? get() = event ?: peek ?: front

    /** Second activity, shown as a separate small circle beside the capsule (like iPhone). */
    val secondary: Live?
        get() = if (event != null || peek != null || expanded) null
        else sorted.firstOrNull { it.key != front?.key && it !is LockLive }?.takeIf { front !is LockLive }

    val mode: IslandMode
        get() = when {
            expanded -> IslandMode.EXPANDED
            banners.isNotEmpty() -> IslandMode.BANNER
            primary != null -> IslandMode.MINI
            else -> IslandMode.COLLAPSED
        }
}

data class Glow(val color: Int, val id: Long)

/**
 * The single source of truth for what the capsule shows. Services push lives and banners in,
 * the overlay renders [state]. Everything here runs on the main thread.
 */
class IslandHub(private val scope: CoroutineScope, private val settings: SettingsStore) {
    private val _state = MutableStateFlow(IslandState())
    val state: StateFlow<IslandState> = _state

    private var bannerJob: Job? = null
    private var eventJob: Job? = null
    private var expandJob: Job? = null
    private var glowJob: Job? = null
    private var glowSeq = 0L

    fun put(live: Live) = _state.update { it.copy(lives = it.lives + (live.key to live)) }

    fun remove(key: String) {
        var expandedGone = false
        _state.update { s ->
            if (key !in s.lives) return@update s
            expandedGone = s.expanded && s.expandedKey == key
            s.copy(
                lives = s.lives - key,
                expanded = s.expanded && !expandedGone,
                expandedKey = s.expandedKey.takeIf { !expandedGone },
                focusKey = s.focusKey.takeIf { it != key },
            )
        }
        if (expandedGone) {
            expandJob?.cancel()
            expandJob = null
        }
    }

    fun removeWhere(predicate: (Live) -> Boolean) {
        var expandedGone = false
        _state.update { s ->
            val keys = s.lives.filterValues(predicate).keys
            if (keys.isEmpty()) return@update s
            expandedGone = s.expanded && s.expandedKey in keys
            s.copy(
                lives = s.lives - keys,
                expanded = s.expanded && !expandedGone,
                expandedKey = s.expandedKey.takeIf { !expandedGone },
                focusKey = s.focusKey.takeIf { it !in keys },
            )
        }
        if (expandedGone) {
            expandJob?.cancel()
            expandJob = null
        }
    }

    /** Swipe on the capsule: bring the next activity to the front. */
    fun cycleFocus(forward: Boolean) = _state.update { s ->
        val list = s.sorted.filter { it !is LockLive }
        if (list.size < 2) return@update s
        val i = list.indexOfFirst { it.key == s.front?.key }.coerceAtLeast(0)
        val next = list[(i + if (forward) 1 else list.size - 1) % list.size]
        s.copy(focusKey = next.key)
    }

    fun env(block: (Environment) -> Environment) = _state.update { s ->
        val env = block(s.env)
        // Screen off or the shade pulled down: nothing stays open.
        val close = !env.screenOn || (env.shadeOpen && settings.value.hideWithShade)
        s.copy(env = env, expanded = s.expanded && !close, bannerExpanded = s.bannerExpanded && !close, replying = s.replying && !close)
    }

    private var peekJob: Job? = null

    fun showBanner(n: NotificationLive) {
        val cfg = settings.value
        if (cfg.notifStyle == NotifStyle.SYSTEM) {
            // Android's heads-up shows the content; the capsule just greets the sender.
            _state.update { it.copy(peek = n) }
            if (cfg.glowEnabled) glow(n.color)
            peekJob?.cancel()
            peekJob = scope.launch {
                delay(PEEK_MS)
                _state.update { it.copy(peek = null) }
            }
            return
        }
        _state.update { s ->
            val others = s.banners.filter { it.key != n.key }
            val list = if (cfg.allowTwoPopups) (listOf(n) + others).take(2) else listOf(n)
            s.copy(banners = list, bannerExpanded = n.autoExpand || (s.bannerExpanded && s.banners.firstOrNull()?.key == n.key))
        }
        if (cfg.glowEnabled) glow(n.color)
        scheduleBannerTimeout()
    }

    fun updateBanner(n: NotificationLive) = _state.update { s ->
        s.copy(banners = s.banners.map { if (it.key == n.key) n else it })
    }

    fun removeBanner(key: String) {
        _state.update { s ->
            val list = s.banners.filter { it.key != key }
            s.copy(banners = list, bannerExpanded = s.bannerExpanded && list.isNotEmpty(), replying = s.replying && list.isNotEmpty())
        }
        if (_state.value.banners.isNotEmpty()) scheduleBannerTimeout()
    }

    fun clearBanners() = _state.update { it.copy(banners = emptyList(), bannerExpanded = false, replying = false) }

    fun setBannerExpanded(expanded: Boolean) {
        _state.update { it.copy(bannerExpanded = expanded) }
        scheduleBannerTimeout()
    }

    fun setReplying(replying: Boolean) {
        _state.update { it.copy(replying = replying, bannerExpanded = it.bannerExpanded || replying) }
        if (replying) bannerJob?.cancel() else scheduleBannerTimeout()
    }

    /** Restarts the auto-hide timer; the expanded banner stays longer. */
    fun scheduleBannerTimeout() {
        bannerJob?.cancel()
        val s = _state.value
        if (s.banners.isEmpty() || s.replying) return
        val cfg = settings.value
        val ms = (if (s.bannerExpanded) cfg.expandedTimeoutSec else cfg.bannerTimeoutSec) * 1000L
        bannerJob = scope.launch {
            delay(ms)
            clearBanners()
        }
    }

    fun showEvent(e: EventLive) {
        if (e.type !in settings.value.events && e.type != EventType.UNLOCK) return
        flashEvent(e)
    }

    /** Shows an event regardless of the event filter (the user tapped for it). */
    fun flashEvent(e: EventLive) {
        _state.update { it.copy(event = e) }
        eventJob?.cancel()
        eventJob = scope.launch {
            delay(settings.value.eventDurationMs.toLong())
            _state.update { it.copy(event = null) }
        }
    }

    /** Dismisses a temporary event pill immediately (e.g. swipe up). */
    fun clearEvent() {
        eventJob?.cancel()
        eventJob = null
        _state.update { it.copy(event = null) }
    }

    fun glow(color: Int) {
        val id = ++glowSeq
        _state.update { it.copy(glow = Glow(color, id)) }
        glowJob?.cancel()
        glowJob = scope.launch {
            delay(1600)
            _state.update { if (it.glow?.id == id) it.copy(glow = null) else it }
        }
    }

    /** Opens one activity, or the tools panel with [TOOLS]. Banners step aside. */
    fun expand(key: String) {
        bannerJob?.cancel()
        _state.update { it.copy(expanded = true, expandedKey = key, banners = emptyList(), bannerExpanded = false) }
        scheduleExpandTimeout()
    }

    /** Any touch inside the expanded view calls this so it does not close under the finger. */
    fun scheduleExpandTimeout() {
        expandJob?.cancel()
        val key = _state.value.expandedKey
        // Keep a ringing alarm open until the user acts on it or dismisses it manually.
        if ((_state.value.lives[key] as? TimerLive)?.ringing == true) return
        expandJob = scope.launch {
            delay(EXPANDED_IDLE_MS)
            collapse()
        }
    }

    fun collapse() {
        expandJob?.cancel()
        _state.update { it.copy(expanded = false, expandedKey = null, bannerExpanded = false, replying = false) }
    }

    companion object {
        const val TOOLS = "tools"
        private const val PEEK_MS = 2500L
        private const val EXPANDED_IDLE_MS = 15_000L
    }
}
