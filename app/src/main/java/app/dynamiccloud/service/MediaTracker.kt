package app.dynamiccloud.service

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.util.LruCache
import app.dynamiccloud.Island
import app.dynamiccloud.core.IslandHub
import app.dynamiccloud.core.MediaAction
import app.dynamiccloud.util.toBitmapSafe
import app.dynamiccloud.core.MediaLive
import app.dynamiccloud.core.SettingsStore
import app.dynamiccloud.util.appLabel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Follows active media sessions (needs the notification listener to be connected) and publishes
 * the most relevant one as [MediaLive]. Purely callback driven: no position polling, the UI
 * extrapolates the position from the last [PlaybackState].
 */
class MediaTracker(
    private val context: Context,
    private val hub: IslandHub,
    private val settings: SettingsStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val msm = context.getSystemService(MediaSessionManager::class.java)
    private val callbacks = mutableMapOf<MediaController, MediaController.Callback>()
    private var listener: MediaSessionManager.OnActiveSessionsChangedListener? = null

    /** Controller currently shown in the capsule. */
    var current: MediaController? = null
        private set

    /**
     * Cover and its colour per track. Every `controller.metadata` call unparcels a new Bitmap, so
     * the track identity is the key and the first bitmap is reused (comparing bitmaps by reference
     * would recompute the colour and republish forever).
     */
    private var pauseJob: kotlinx.coroutines.Job? = null
    /** The paused player timed out; it stays hidden until playback resumes. */
    private var pausedOut = false
    private var computingColorKey: String? = null

    private data class Art(val trackKey: String, val bitmap: Bitmap?, val color: Int?)
    private var art: Art? = null

    fun start(component: ComponentName) {
        if (listener != null) return
        val l = MediaSessionManager.OnActiveSessionsChangedListener { list -> onSessions(list.orEmpty()) }
        runCatching {
            msm.addOnActiveSessionsChangedListener(l, component)
            listener = l
            onSessions(msm.getActiveSessions(component))
        }
    }

    fun stop() {
        listener?.let { runCatching { msm.removeOnActiveSessionsChangedListener(it) } }
        listener = null
        callbacks.forEach { (c, cb) -> c.unregisterCallback(cb) }
        callbacks.clear()
        current = null
        pauseJob?.cancel()
        pauseJob = null
        pausedOut = false
        hub.remove(KEY)
    }

    private fun onSessions(list: List<MediaController>) {
        val tokens = list.map { it.sessionToken }.toSet()
        callbacks.keys.filter { it.sessionToken !in tokens }.forEach { c ->
            callbacks.remove(c)?.let { c.unregisterCallback(it) }
        }
        list.filter { c -> callbacks.keys.none { it.sessionToken == c.sessionToken } }.forEach { c ->
            val cb = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
                override fun onMetadataChanged(metadata: MediaMetadata?) = publish(metadataChanged = true)
                override fun onSessionDestroyed() {
                    callbacks.remove(c)
                    publish()
                }
            }
            c.registerCallback(cb)
            callbacks[c] = cb
        }
        publish()
    }

    private fun MediaController.playing() = playbackState?.state.let {
        it == PlaybackState.STATE_PLAYING || it == PlaybackState.STATE_BUFFERING
    }

    fun publish(metadataChanged: Boolean = false) {
        val cfg = settings.value
        val previous = current
        val candidates = callbacks.keys.filter { it.packageName !in cfg.mediaAppsBlocked && it.metadata != null }
        val c = candidates.firstOrNull { it.playing() } ?: current?.takeIf { it in candidates } ?: candidates.firstOrNull()
        current = c
        if (c == null || !cfg.dynMedia) {
            pauseJob?.cancel()
            pauseJob = null
            pausedOut = false
            hub.remove(KEY)
            return
        }
        // A paused player stays only for a while; playing again or switching session brings it back.
        val timeoutDisabled = cfg.pausedPlayerTimeoutMin <= 0
        if (previous?.sessionToken != c.sessionToken || timeoutDisabled) {
            pausedOut = false
            pauseJob?.cancel()
            pauseJob = null
        }
        if (c.playing()) {
            pauseJob?.cancel()
            pauseJob = null
            pausedOut = false
        } else {
            if (pausedOut) return
            if (pauseJob == null && !timeoutDisabled) {
                pauseJob = scope.launch {
                    delay(cfg.pausedPlayerTimeoutMin * 60_000L)
                    pausedOut = true
                    hub.remove(KEY)
                }
            }
        }
        val md = c.metadata ?: return
        val ps = c.playbackState
        val trackKey = listOf(
            c.packageName, md.getString(MediaMetadata.METADATA_KEY_TITLE), md.getString(MediaMetadata.METADATA_KEY_ARTIST),
            md.getString(MediaMetadata.METADATA_KEY_ALBUM), md.getLong(MediaMetadata.METADATA_KEY_DURATION),
        ).joinToString("|")
        var cached = art?.takeIf { it.trackKey == trackKey }
        if (cached == null || cached.bitmap == null || metadataChanged) {
            val bmp = md.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            val prevBmp = cached?.bitmap
            if (cached == null || prevBmp == null || (bmp != null && !sameCover(prevBmp, bmp))) {
                val fresh = Art(trackKey, bmp, null)
                art = fresh
                cached = fresh
            }
        }
        val bmp = cached.bitmap
        if (cfg.useCoverColors && bmp != null && cached.color == null && computingColorKey != trackKey) {
            // The cover colour is computed once per track, off the main thread.
            computingColorKey = trackKey
            val fresh = cached
            scope.launch {
                val color = withContext(Dispatchers.Default) { dominantColor(bmp) }
                if (computingColorKey == trackKey) computingColorKey = null
                if (art?.trackKey == trackKey && art?.bitmap === bmp) {
                    art = fresh.copy(color = color)
                    publish()
                }
            }
        }
        val live = MediaLive(
            key = KEY,
            pkg = c.packageName,
            appName = context.appLabel(c.packageName),
            title = md.getString(MediaMetadata.METADATA_KEY_TITLE) ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: "",
            artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: "",
            art = cached.bitmap,
            isPlaying = c.playing(),
            durationMs = md.getLong(MediaMetadata.METADATA_KEY_DURATION),
            positionMs = ps?.position ?: 0,
            positionAt = ps?.lastPositionUpdateTime?.takeIf { it > 0 } ?: SystemClock.elapsedRealtime(),
            speed = ps?.playbackSpeed ?: 1f,
            color = cached.color,
            customActions = ps?.customActions.orEmpty().take(2).map { ca ->
                MediaAction(ca.action, ca.name.toString(), actionIcon(c.packageName, ca.icon))
            },
        )
        // Callbacks repeat a lot (position ticks, identical metadata): only real changes go on.
        if (hub.state.value.lives[KEY] != live) hub.put(live)
    }

    /**
     * The cover's average colour — what Yandex Music's widget fills its background with (checked
     * against it on a dozen covers). Averaged over a small copy, so it costs next to nothing.
     */
    /** Fast cover comparison so delayed album art replaces a placeholder without churning identical bitmaps. */
    private fun sameCover(a: Bitmap, b: Bitmap): Boolean {
        if (a === b) return true
        if (a.isRecycled || b.isRecycled || a.width != b.width || a.height != b.height) return false
        if (a.width <= 0 || a.height <= 0) return true
        return runCatching {
            val pts = arrayOf(
                a.width / 2 to a.height / 2,
                a.width / 4 to a.height / 4,
                a.width * 3 / 4 to a.height / 4,
                a.width / 4 to a.height * 3 / 4,
                a.width * 3 / 4 to a.height * 3 / 4,
            )
            pts.all { (x, y) -> a.getPixel(x, y) == b.getPixel(x, y) }
        }.getOrDefault(false)
    }

    private fun dominantColor(bmp: Bitmap): Int? {
        if (bmp.isRecycled) return null
        return runCatching {
            val src = if (bmp.config == Bitmap.Config.HARDWARE) bmp.copy(Bitmap.Config.ARGB_8888, false) ?: return null else bmp
            var small: Bitmap? = null
            try {
                small = Bitmap.createScaledBitmap(src, 24, 24, true)
                val px = IntArray(24 * 24).also { small.getPixels(it, 0, 24, 0, 0, 24, 24) }
                var r = 0; var g = 0; var b = 0
                px.forEach { r += (it shr 16) and 255; g += (it shr 8) and 255; b += it and 255 }
                android.graphics.Color.rgb(r / px.size, g / px.size, b / px.size)
            } finally {
                if (small != null && small !== src && small !== bmp) runCatching { small.recycle() }
                if (src !== bmp) runCatching { src.recycle() }
            }
        }.getOrNull()
    }

    private val iconCache = LruCache<String, Bitmap>(32)

    /** Custom action icons live in the media app's resources. */
    private fun actionIcon(pkg: String, res: Int): Bitmap? {
        val key = "$pkg:$res"
        iconCache.get(key)?.let { return it }
        return runCatching {
            context.packageManager.getResourcesForApplication(pkg).getDrawable(res, null)?.toBitmapSafe(72)
        }.getOrNull()?.also { iconCache.put(key, it) }
    }

    fun custom(action: String) = current?.transportControls?.sendCustomAction(action, null)

    fun playPause() = current?.let { if (it.playing()) it.transportControls.pause() else it.transportControls.play() }
    fun next() = current?.transportControls?.skipToNext()
    fun previous() = current?.transportControls?.skipToPrevious()
    fun seekTo(ms: Long) = current?.transportControls?.seekTo(ms)
    fun canSeek() = (current?.playbackState?.actions ?: 0L) and PlaybackState.ACTION_SEEK_TO != 0L

    fun open(fallbackPkg: String? = null): Boolean {
        val c = current
        val pi = c?.sessionActivity
        if (pi != null && Island.actions.send(pi)) return true
        val pkg = c?.packageName ?: fallbackPkg ?: return false
        return Island.actions.launchApp(pkg)
    }

    companion object {
        const val KEY = "media"
    }
}
