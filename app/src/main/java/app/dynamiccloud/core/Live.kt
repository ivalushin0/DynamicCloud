package app.dynamiccloud.core

import android.app.PendingIntent
import android.app.RemoteInput
import android.graphics.Bitmap
import android.graphics.drawable.Icon

/** Something the capsule can show. Higher priority wins the mini capsule. */
sealed interface Live {
    val key: String
    val priority: Int
}

data class MediaLive(
    override val key: String,
    val pkg: String,
    val appName: String,
    val title: String,
    val artist: String,
    val art: Bitmap?,
    val isPlaying: Boolean,
    val durationMs: Long,
    val positionMs: Long,
    /** elapsedRealtime when [positionMs] was sampled; the UI extrapolates. */
    val positionAt: Long,
    val speed: Float,
    val color: Int?,
    /** The app's own buttons (like, shuffle, repeat…) as the Android 16 shade player shows them. */
    val customActions: List<MediaAction> = emptyList(),
) : Live {
    override val priority get() = if (isPlaying) 40 else 15
}

data class MediaAction(val action: String, val name: String, val icon: Bitmap?)

data class TimerLive(
    override val key: String,
    val pkg: String,
    val title: String,
    /** Chronometer base in System.currentTimeMillis. */
    val base: Long,
    val countDown: Boolean,
    val running: Boolean,
    val text: String,
    val actions: List<NotifAction>,
    val contentIntent: PendingIntent?,
    /** A ringing alarm or a finished timer: louder look, above everything but calls. */
    val ringing: Boolean = false,
) : Live {
    override val priority get() = if (ringing) 90 else 35
}

/**
 * Android 16 Live Update (ProgressStyle / promoted ongoing) or an ongoing notification from an app
 * the user marked as "live": taxi, delivery, navigation, rides.
 */
data class LiveUpdateLive(
    override val key: String,
    val pkg: String,
    val appName: String,
    val title: String,
    val text: String,
    /** Short status for the compact capsule ("5 мин", "Едет"), from setShortCriticalText. */
    val chip: String?,
    val progress: Int,
    val max: Int,
    val indeterminate: Boolean,
    val segments: List<Pair<Int, Int>>,
    val points: List<Pair<Int, Int>>,
    val tracker: Bitmap?,
    val largeIcon: Bitmap?,
    val chronometerBase: Long,
    val countDown: Boolean,
    val color: Int,
    val actions: List<NotifAction>,
    val contentIntent: PendingIntent?,
    /** Turn-by-turn navigation: the large icon is the next manoeuvre, the title the distance. */
    val navigation: Boolean = false,
) : Live {
    override val priority get() = 45
    val hasProgress get() = max > 0 || indeterminate
}

enum class RecordingKind { SCREEN, AUDIO }

/** Screen recording or a voice recorder running: red dot and the elapsed time (iPhone / Honor). */
data class RecordingLive(
    override val key: String,
    val pkg: String,
    val kind: RecordingKind,
    val title: String,
    /** System.currentTimeMillis when the recording started, 0 if unknown. */
    val startedAt: Long,
    val actions: List<NotifAction>,
    val contentIntent: PendingIntent?,
) : Live {
    override val priority get() = 70
}

/** Personal hotspot switched on. */
data class HotspotLive(val on: Boolean = true) : Live {
    override val key get() = "hotspot"
    override val priority get() = 12
}

/** What a progress notification is doing; each kind gets its own badge on the ring. */
enum class ProgressKind { DOWNLOAD, UPLOAD, SYNC, INSTALL, TRANSFER, GENERIC }

data class ProgressLive(
    override val key: String,
    val pkg: String,
    val appName: String,
    val kind: ProgressKind,
    val title: String,
    val progress: Int,
    val max: Int,
    val indeterminate: Boolean,
    val contentIntent: PendingIntent?,
    /** The cancel / stop button of the notification, if it has one. */
    val cancel: PendingIntent? = null,
) : Live {
    override val priority get() = 25
}

data class FlashlightLive(val on: Boolean) : Live {
    override val key get() = "flashlight"
    override val priority get() = 30
}

/** Lock screen indicator: a closed lock while locked, opens once on unlock. */
/** [face]: just unlocked by face, shown as Google's face-unlock glyph in a small square. */
data class LockLive(val locked: Boolean, val face: Boolean = false) : Live {
    override val key get() = "lock"
    // Locked: above paused media (15) and charging (10), below playing media, timers and progress.
    override val priority get() = if (locked) 20 else 55
}

data class NotifAction(
    val title: String,
    val intent: PendingIntent?,
    val remoteInput: RemoteInput?,
)

/** A regular notification from any app, shown briefly as a banner. */
data class NotificationLive(
    override val key: String,
    val pkg: String,
    val appName: String,
    val title: String,
    val text: String,
    val messages: List<Pair<String, String>>,
    val avatar: Bitmap?,
    val smallIcon: Icon?,
    val picture: Bitmap?,
    val actions: List<NotifAction>,
    val contentIntent: PendingIntent?,
    val color: Int,
    val postedAt: Long,
    val clearable: Boolean,
    val autoExpand: Boolean,
    /** One-time code found in the text, offered as a "copy" chip. */
    val code: String? = null,
    /** Replies suggested by Android (Ranking.smartReplies), sent with one tap. */
    val smartReplies: List<String> = emptyList(),
) : Live {
    override val priority get() = 60
}

/** Individual Left / Right / Case battery levels for TWS earbuds (Google Fast Pair metadata). */
data class BudsBattery(
    val left: Int? = null,
    val right: Int? = null,
    val case: Int? = null,
    val leftCharging: Boolean = false,
    val rightCharging: Boolean = false,
    val caseCharging: Boolean = false,
)

/** Ongoing phone call (Google Phone Material 3 Expressive capsule). */
data class CallLive(
    override val key: String,
    val pkg: String,
    val caller: String,
    val subtitle: String,
    val startedAt: Long,
    val avatar: Bitmap?,
    val actions: List<NotifAction>,
    val contentIntent: PendingIntent?,
) : Live {
    override val priority get() = 85
}

/** Active camera privacy indicator (Pixel privacy dot). */
data class PrivacyLive(val camera: Boolean = true) : Live {
    override val key get() = "privacy"
    override val priority get() = 5
}

/** A short system event (charger plugged, headphones…), expands the mini capsule for a moment. */
data class EventLive(
    val type: EventType,
    val title: String,
    val value: String,
    val color: Int,
    val progress: Float? = null,
    /** Secondary detail line (e.g. "45 Вт · ~18 мин до 100%"). */
    val subtitle: String? = null,
    /** Individual L / R / Case battery percentages for TWS earbuds. */
    val buds: BudsBattery? = null,
) : Live {
    override val key get() = "event"
    override val priority get() = 50
}
