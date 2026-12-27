package app.dynamiccloud.service

import android.app.Notification
import android.app.NotificationManager
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import app.dynamiccloud.Island
import app.dynamiccloud.core.CallLive
import app.dynamiccloud.core.LiveUpdateLive
import app.dynamiccloud.core.RecordingKind
import app.dynamiccloud.core.RecordingLive
import app.dynamiccloud.core.NotifAction
import app.dynamiccloud.core.NotificationLive
import app.dynamiccloud.core.ProgressKind
import app.dynamiccloud.core.ProgressLive
import app.dynamiccloud.core.TimerLive
import app.dynamiccloud.util.appColor
import app.dynamiccloud.util.appLabel
import app.dynamiccloud.util.copyToClipboard
import app.dynamiccloud.util.formatDuration
import app.dynamiccloud.util.toBitmapOrNull
import java.lang.ref.WeakReference

/**
 * Turns notifications into capsule content: calls, timers, progress (download / upload / sync /
 * install) and banners for regular notifications. Media is handled by [MediaTracker].
 */
class NotifService : NotificationListenerService() {
    private val hub get() = Island.hub
    private val settings get() = Island.settings.value

    /** Last time a progress notification was rendered, to keep busy downloads from redrawing every frame. */
    private val progressSeen = HashMap<String, Long>()
    /** Content fingerprint per key so re-posted identical notifications do not pop up again. */
    private val fingerprints = HashMap<String, Int>()

    override fun onListenerConnected() {
        instance = WeakReference(this)
        Island.media.start(ComponentName(this, NotifService::class.java))
        runCatching { activeNotifications }.getOrNull()?.forEach { handle(it, initial = true) }
    }

    override fun onListenerDisconnected() {
        Island.media.stop()
        fingerprints.clear()
        progressSeen.clear()
        hub.removeWhere { it is CallLive || it is TimerLive || it is ProgressLive || it is LiveUpdateLive || it is RecordingLive }
        instance = WeakReference(null)
        runCatching { requestRebind(ComponentName(this, NotifService::class.java)) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        runCatching { handle(sbn, initial = false) }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        val key = sbn.key
        fingerprints.remove(key)
        progressSeen.remove(key)
        hub.remove(key)
        hub.removeBanner(key)
    }

    private fun handle(sbn: StatusBarNotification, initial: Boolean) {
        // Our own notifications are skipped, except the test ones from the settings screen.
        if (sbn.packageName == packageName && sbn.tag != app.dynamiccloud.util.TestNotifications.TAG) return
        val n = sbn.notification
        val extras = n.extras

        // Media sessions come through MediaTracker.
        if (extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return

        // Incoming ringing calls stay in the stock dialer; ongoing calls live in the capsule.
        if (isCall(n)) {
            val ongoingCall = sbn.isOngoing && n.fullScreenIntent == null
            if (ongoingCall && settings.dynCall) hub.put(parseCall(sbn)) else hub.remove(sbn.key)
            return
        }
        if (isRecording(sbn)) {
            if (settings.dynRecording) hub.put(parseRecording(sbn)) else hub.remove(sbn.key)
            return
        }
        // Rides and deliveries often carry a countdown too, so Live Updates are checked first.
        if (isLiveUpdate(sbn)) {
            if (throttled(sbn)) return
            hub.put(parseLiveUpdate(sbn))
            return
        }
        if (isTimer(sbn)) {
            if (settings.dynTimer) hub.put(parseTimer(sbn)) else hub.remove(sbn.key)
            return
        }
        if (isProgress(n)) {
            if (!settings.dynProgress || throttled(sbn)) return
            hub.put(parseProgress(sbn))
            return
        }
        // A notification that stopped being a progress / call / timer.
        hub.remove(sbn.key)
        if (initial) return
        banner(sbn)
    }

    // --- Calls ---------------------------------------------------------------------------------

    private fun isCall(n: Notification) =
        n.extras.containsKey(Notification.EXTRA_CALL_TYPE) || n.category == Notification.CATEGORY_CALL

    private fun parseCall(sbn: StatusBarNotification): CallLive {
        val n = sbn.notification
        val e = n.extras
        val caller = e.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().ifEmpty { appLabel(sbn.packageName) }
        val subtitle = e.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        // Only count call duration once Android shows the chronometer (call answered, not dialing or on hold).
        val startedAt = if (e.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) && n.`when` > 0L) n.`when` else 0L
        return CallLive(
            key = sbn.key,
            pkg = sbn.packageName,
            caller = caller,
            subtitle = subtitle,
            startedAt = startedAt,
            avatar = n.getLargeIcon()?.toBitmapOrNull(this, 160),
            actions = n.actions.orEmpty().map { NotifAction(it.title?.toString().orEmpty(), it.actionIntent, null) },
            contentIntent = n.contentIntent,
        )
    }

    /** Busy notifications (downloads, rides) are re-rendered at most once a second, never dropping terminal/state updates. */
    private fun throttled(sbn: StatusBarNotification): Boolean {
        val key = sbn.key
        val now = SystemClock.elapsedRealtime()
        val last = progressSeen[key] ?: 0
        val existing = hub.state.value.lives[key]
        val bypass = when (existing) {
            is ProgressLive -> {
                val e = sbn.notification.extras
                val max = e.getInt(Notification.EXTRA_PROGRESS_MAX)
                val progress = e.getInt(Notification.EXTRA_PROGRESS)
                val indeterminate = e.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE) || max <= 0
                !indeterminate && max > 0 && progress >= max
            }
            is LiveUpdateLive -> {
                val n = sbn.notification
                val e = n.extras
                val newTitle = e.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
                val newChip = n.shortCriticalText ?: e.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.takeIf { it.length <= 12 }
                val max = e.getInt(Notification.EXTRA_PROGRESS_MAX)
                val progress = e.getInt(Notification.EXTRA_PROGRESS)
                newTitle != existing.title || newChip != existing.chip || (max > 0 && progress >= max && existing.progress < max)
            }
            else -> false
        }
        if (!bypass && now - last < PROGRESS_THROTTLE_MS && existing != null) return true
        progressSeen[key] = now
        if (progressSeen.size > 256) progressSeen.remove(progressSeen.keys.first())
        return false
    }

    // --- Timers / stopwatches / alarms ---------------------------------------------------------

    private fun isRinging(sbn: StatusBarNotification): Boolean {
        val n = sbn.notification
        return n.category == Notification.CATEGORY_ALARM && n.fullScreenIntent != null
    }

    private fun isTimer(sbn: StatusBarNotification): Boolean {
        val n = sbn.notification
        val e = n.extras
        if (n.category == Notification.CATEGORY_STOPWATCH || isRinging(sbn)) return true
        if (googleClockState(sbn) != null) return true
        // Any app counting down (clock timers, parking, cooking…) is a timer too.
        if (sbn.isOngoing && e.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) && e.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN)) return true
        val clockApp = "clock" in sbn.packageName
        return clockApp && sbn.isOngoing && (e.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) || n.category == Notification.CATEGORY_ALARM)
    }

    /**
     * Google Clock draws timers / stopwatches with its own layout and no chronometer; the state is
     * in the sort key: `…|RUNNING|▶16:34:01.326|Σ0:05:00|Δ0:01:17|⏳0:03:43`.
     */
    private data class ClockState(val running: Boolean, val remainingMs: Long?, val elapsedMs: Long?, val stopwatch: Boolean)

    private fun googleClockState(sbn: StatusBarNotification): ClockState? {
        if (sbn.packageName != "com.google.android.deskclock") return null
        val n = sbn.notification
        val channel = n.channelId.orEmpty()
        if (!channel.startsWith("Timers") && !channel.startsWith("Stopwatch")) return null
        val parts = n.sortKey?.split('|') ?: return null
        val state = parts.firstOrNull { it == "RUNNING" || it == "PAUSED" || it == "EXPIRED" || it == "RESET" } ?: return null
        if (state == "RESET") return null
        fun time(prefix: String) = parts.firstOrNull { it.startsWith(prefix) }?.removePrefix(prefix)?.let(::parseClock)
        return ClockState(state == "RUNNING" || state == "EXPIRED", time("⏳"), time("Δ"), channel.startsWith("Stopwatch"))
    }

    /** "1:02:03" / "0:03:43" / "03:43" → ms. */
    private fun parseClock(t: String): Long? = runCatching {
        t.split(':').map { it.substringBefore('.').toLong() }.fold(0L) { acc, v -> acc * 60 + v } * 1000
    }.getOrNull()

    private fun parseTimer(sbn: StatusBarNotification): TimerLive {
        val n = sbn.notification
        val e = n.extras
        googleClockState(sbn)?.let { c ->
            val remaining = c.remainingMs
            val elapsed = c.elapsedMs ?: 0
            return TimerLive(
                key = sbn.key,
                pkg = sbn.packageName,
                title = if (c.stopwatch) "Секундомер" else "Таймер",
                base = if (!c.stopwatch && remaining != null) sbn.postTime + remaining else sbn.postTime - elapsed,
                countDown = !c.stopwatch,
                running = c.running,
                text = formatDuration(if (!c.stopwatch) remaining ?: 0 else elapsed),
                actions = n.actions?.map { NotifAction(it.title?.toString() ?: "", it.actionIntent, null) }.orEmpty(),
                contentIntent = n.contentIntent,
            )
        }
        return TimerLive(
            key = sbn.key,
            pkg = sbn.packageName,
            title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: "",
            base = n.`when`,
            countDown = e.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN),
            running = e.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) && n.`when` > 0L,
            text = e.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: "",
            actions = n.actions?.map { NotifAction(it.title?.toString() ?: "", it.actionIntent, null) }.orEmpty(),
            contentIntent = n.contentIntent,
            ringing = isRinging(sbn),
        )
    }

    // --- Recording (screen / voice) -------------------------------------------------------------

    private fun recordingKind(sbn: StatusBarNotification): RecordingKind? {
        val n = sbn.notification
        val e = n.extras
        val pkg = sbn.packageName
        val words = ((e.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()) + " " + n.channelId.orEmpty()).lowercase()
        // SystemUI's screen recorder (and recorder apps that say so).
        if ((pkg == "com.android.systemui" || "screenrecord" in pkg) && ("screen_record" in words || "запис" in words || "record" in words)) return RecordingKind.SCREEN
        val recorderApp = "recorder" in pkg || "soundrecorder" in pkg || "voicememo" in pkg || "dictaphone" in pkg
        val elapsed = e.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) && !e.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN)
        if (recorderApp || (elapsed && ("запис" in words || "record" in words))) return RecordingKind.AUDIO
        return null
    }

    private fun isRecording(sbn: StatusBarNotification) = sbn.isOngoing && recordingKind(sbn) != null

    private fun parseRecording(sbn: StatusBarNotification): RecordingLive {
        val n = sbn.notification
        val e = n.extras
        return RecordingLive(
            key = sbn.key,
            pkg = sbn.packageName,
            kind = recordingKind(sbn) ?: RecordingKind.AUDIO,
            title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
            // The chronometer base when shown; otherwise the first time we saw it.
            startedAt = if (e.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER)) n.`when` else (hub.state.value.lives[sbn.key] as? RecordingLive)?.startedAt ?: sbn.postTime,
            actions = n.actions.orEmpty().map { NotifAction(it.title?.toString().orEmpty(), it.actionIntent, null) },
            contentIntent = n.contentIntent,
        )
    }

    // --- Live Updates ----------------------------------------------------------------------------

    private fun isLiveUpdate(sbn: StatusBarNotification): Boolean {
        if (!settings.liveUpdates) return false
        val n = sbn.notification
        val promoted = n.flags and Notification.FLAG_PROMOTED_ONGOING != 0 ||
            n.extras.getBoolean(Notification.EXTRA_REQUEST_PROMOTED_ONGOING)
        val progressStyle = n.extras.getString(Notification.EXTRA_TEMPLATE)?.endsWith("ProgressStyle") == true
        return promoted || progressStyle || (sbn.isOngoing && sbn.packageName in settings.liveApps)
    }

    private fun parseLiveUpdate(sbn: StatusBarNotification): LiveUpdateLive {
        val n = sbn.notification
        val e = n.extras
        val demoPkg = if (sbn.tag == app.dynamiccloud.util.TestNotifications.TAG) e.getString("dc_demo_pkg") else null
        val pkg = demoPkg?.takeIf { runCatching { packageManager.getApplicationInfo(it, 0) }.isSuccess } ?: sbn.packageName
        val appName = if (pkg == sbn.packageName && demoPkg != null) e.getString("dc_demo_label") ?: appLabel(pkg) else appLabel(pkg)
        val style = runCatching { Notification.Builder.recoverBuilder(this, n).style as? Notification.ProgressStyle }.getOrNull()
        val color = settings.appColors[pkg] ?: n.color.takeIf { it != 0 && it != Notification.COLOR_DEFAULT }
            ?: appColor(pkg, settings.defaultColor)
        val segments = style?.progressSegments.orEmpty().map { it.length to it.color }
        val max = style?.progressMax ?: e.getInt(Notification.EXTRA_PROGRESS_MAX)
        return LiveUpdateLive(
            key = sbn.key,
            pkg = pkg,
            appName = appName,
            title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
            text = (e.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: e.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty(),
            chip = n.shortCriticalText ?: e.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.takeIf { it.length <= 12 },
            progress = style?.progress ?: e.getInt(Notification.EXTRA_PROGRESS),
            max = max,
            indeterminate = style?.isProgressIndeterminate ?: e.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE),
            segments = segments,
            points = style?.progressPoints.orEmpty().map { it.position to it.color },
            tracker = style?.progressTrackerIcon?.toBitmapOrNull(this, 96),
            largeIcon = n.getLargeIcon()?.toBitmapOrNull(this, 160),
            chronometerBase = if (e.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER)) n.`when` else 0,
            countDown = e.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN),
            color = color,
            actions = n.actions.orEmpty().map { NotifAction(it.title?.toString().orEmpty(), it.actionIntent, null) },
            contentIntent = n.contentIntent,
            navigation = pkg in NAVIGATION_APPS || n.category == Notification.CATEGORY_NAVIGATION,
        )
    }

    // --- Progress ------------------------------------------------------------------------------

    private fun isProgress(n: Notification): Boolean {
        val e = n.extras
        val max = e.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        val indeterminate = e.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE)
        return (max > 0 || indeterminate) && (n.flags and Notification.FLAG_ONGOING_EVENT != 0 || n.category == Notification.CATEGORY_PROGRESS)
    }

    private fun parseProgress(sbn: StatusBarNotification): ProgressLive {
        val n = sbn.notification
        val e = n.extras
        val title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val text = e.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
        return ProgressLive(
            key = sbn.key,
            pkg = sbn.packageName,
            appName = appLabel(sbn.packageName),
            kind = progressKind(sbn.packageName, n.channelId.orEmpty(), "$title $text"),
            title = title.ifEmpty { text },
            progress = e.getInt(Notification.EXTRA_PROGRESS),
            max = e.getInt(Notification.EXTRA_PROGRESS_MAX),
            indeterminate = e.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE) || e.getInt(Notification.EXTRA_PROGRESS_MAX) <= 0,
            contentIntent = n.contentIntent,
            cancel = n.actions.orEmpty().firstOrNull { CANCEL_ACTION_REGEX.containsMatchIn(it.title?.toString()?.lowercase().orEmpty()) }?.actionIntent,
        )
    }

    // --- Banners -------------------------------------------------------------------------------

    private fun banner(sbn: StatusBarNotification) {
        val cfg = settings
        if (!cfg.notificationsEnabled) return
        val n = sbn.notification
        val pkg = sbn.packageName
        val env = hub.state.value.env

        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (cfg.notifAllowAll == (pkg in cfg.notifApps)) return // block-list or allow-list
        if (cfg.ignoreOngoing && !sbn.isClearable) return
        if (cfg.ignoreScreenOff && !env.screenOn) return
        if (env.landscape && !cfg.showInLandscape) return
        if (cfg.hideIfAppForeground && env.foregroundPkg == pkg) return

        val ranking = Ranking().also { currentRanking?.getRanking(sbn.key, it) }
        if (cfg.ignoreDnd && !ranking.matchesInterruptionFilter()) return
        if (cfg.ignoreSilent && (ranking.isAmbient || ranking.importance < NotificationManager.IMPORTANCE_DEFAULT)) return

        // Lock screen: the system's own "show notifications" / "sensitive content" switches and the
        // channel's visibility override decide, exactly like the stock lock screen.
        var hidden = false
        if (env.locked) {
            if (!cfg.showOnLockscreen || secure("lock_screen_show_notifications", 1) == 0) return
            val visibility = ranking.lockscreenVisibilityOverride.takeIf { it != Ranking.VISIBILITY_NO_OVERRIDE } ?: n.visibility
            if (visibility == Notification.VISIBILITY_SECRET) return
            hidden = visibility == Notification.VISIBILITY_PRIVATE && secure("lock_screen_allow_private_notifications", 1) == 0
        }

        val parsed = parseNotification(sbn, hidden) ?: return
        val code = if (hidden) null else findCode(parsed.messages.lastOrNull()?.second ?: parsed.text)
        if (cfg.ignoreSensitive && code != null) return
        val live = parsed.copy(
            code = code.takeIf { cfg.showCodeChip },
            smartReplies = if (cfg.smartReplies && !hidden && parsed.actions.any { it.remoteInput != null }) ranking.smartReplies.orEmpty().map { it.toString() }.take(3) else emptyList(),
        )
        if (code != null && cfg.autoCopyCode) copyToClipboard(code, label = "code")

        // Updates that ask not to alert again only refresh what is already shown.
        // `when` changes with every new message, so a repeated "ок" still pops up; a silent
        // repost of the same notification does not.
        val print = java.util.Objects.hash(live.title, live.text, live.messages.lastOrNull(), n.`when`)
        val known = fingerprints.put(sbn.key, print)
        if (known == print) return
        if (known != null && n.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0) {
            hub.updateBanner(live)
            return
        }
        if (fingerprints.size > 256) fingerprints.remove(fingerprints.keys.first())
        hub.showBanner(live)
    }

    private fun parseNotification(sbn: StatusBarNotification, hidden: Boolean): NotificationLive? {
        val n = sbn.notification
        val e = n.extras
        val pkg = sbn.packageName
        val cfg = settings
        val messages = Notification.MessagingStyle.Message.getMessagesFromBundleArray(
            e.getParcelableArray(Notification.EXTRA_MESSAGES, Bundle::class.java),
        )
        val title = (e.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE) ?: e.getCharSequence(Notification.EXTRA_TITLE))?.toString().orEmpty()
        val text = (e.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: e.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (title.isBlank() && text.isBlank() && messages.isEmpty()) return null

        val lastSender = messages.lastOrNull()?.senderPerson
        val avatar = n.getLargeIcon()?.toBitmapOrNull(this, 160) ?: lastSender?.icon?.toBitmapOrNull(this, 160)
        val picture: Bitmap? = if (!cfg.showImages || hidden) null else
            e.getParcelable(Notification.EXTRA_PICTURE, Bitmap::class.java)
                ?: e.getParcelable(Notification.EXTRA_PICTURE_ICON, android.graphics.drawable.Icon::class.java)?.toBitmapOrNull(this, 720)

        val color = cfg.appColors[pkg] ?: if (cfg.autoColor) appColor(pkg, cfg.defaultColor) else cfg.defaultColor
        val appName = appLabel(pkg)
        return NotificationLive(
            key = sbn.key,
            pkg = pkg,
            appName = appName,
            title = if (hidden) appName else title,
            text = if (hidden) "Новое уведомление" else text,
            messages = if (hidden) emptyList() else messages.takeLast(3).map { (it.senderPerson?.name ?: "").toString() to it.text.toString() },
            avatar = if (hidden) null else avatar,
            smallIcon = n.smallIcon,
            picture = picture,
            actions = if (hidden) emptyList() else n.actions.orEmpty().map { a ->
                NotifAction(
                    title = a.title?.toString().orEmpty(),
                    intent = a.actionIntent,
                    remoteInput = a.remoteInputs?.firstOrNull { it.allowFreeFormInput }.takeIf { cfg.quickReply },
                )
            },
            contentIntent = n.contentIntent,
            color = color,
            postedAt = sbn.postTime,
            clearable = sbn.isClearable,
            autoExpand = pkg in cfg.autoExpandApps,
        )
    }

    private fun secure(name: String, default: Int) =
        android.provider.Settings.Secure.getInt(contentResolver, name, default)

    companion object {
        private var instance = WeakReference<NotifService>(null)
        val CANCEL_ACTION_REGEX = Regex("отмен|cancel|стоп|stop|прерв")

        private val CODE_AFTER = Regex("""(?i)(?:код|code|пароль|password|otp|pin|passcode)\D{0,30}?(\d{4,8})(?!\d)""")
        private val CODE_BEFORE = Regex("""(?<!\d)(\d{4,8})\D{0,12}(?:—|-|:|–)?\s*(?:ваш |your |это |is )?(?:код|code)""", RegexOption.IGNORE_CASE)
        private val GOOGLE_CODE = Regex("""\bG-(\d{6})\b""")

        /** A one-time code next to a "код / code" word; phone numbers and prices are left alone. */
        fun findCode(text: String): String? =
            GOOGLE_CODE.find(text)?.groupValues?.get(1)
                ?: CODE_AFTER.find(text)?.groupValues?.get(1)
                ?: CODE_BEFORE.find(text)?.groupValues?.get(1)
        private const val PROGRESS_THROTTLE_MS = 1000L

        /** Classifies a progress notification by its channel and text (RU + EN keywords). */
        private val NAVIGATION_APPS = setOf(
            "com.google.android.apps.maps", "ru.yandex.yandexnavi", "ru.yandex.yandexmaps", "ru.dublgis.dgismobile", "com.waze",
        )

        fun progressKind(pkg: String, channel: String, text: String): ProgressKind {
            val s = "$channel $text".lowercase()
            return when {
                listOf("quick share", "nearby", "передач", "transfer", "bluetooth").any { it in s } -> ProgressKind.TRANSFER
                listOf("sync", "синхрон", "backup", "резерв", "бэкап", "restor", "восстанов").any { it in s } -> ProgressKind.SYNC
                listOf("upload", "отправ", "выгруз", "загрузка на", "sending", "publishing").any { it in s } -> ProgressKind.UPLOAD
                listOf("install", "установ", "обновлен", "updating").any { it in s } -> ProgressKind.INSTALL
                listOf("download", "скачив", "загрузк", "загруз").any { it in s } -> ProgressKind.DOWNLOAD
                pkg == "com.android.vending" -> ProgressKind.DOWNLOAD
                else -> ProgressKind.GENERIC
            }
        }

        fun dismiss(key: String) {
            instance.get()?.cancelNotification(key)
        }

        fun reply(action: NotifAction, text: String): Boolean {
            val ri: RemoteInput = action.remoteInput ?: return false
            val intent = Intent()
            val results = Bundle().apply { putCharSequence(ri.resultKey, text) }
            RemoteInput.addResultsToIntent(arrayOf(ri), intent, results)
            return Island.actions.send(action.intent, intent)
        }
    }
}
