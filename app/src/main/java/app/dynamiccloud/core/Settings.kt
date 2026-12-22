package app.dynamiccloud.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Where the capsule lives relative to the camera cutout. */
@Serializable
enum class CapsuleMode { CAMERA, INDEPENDENT }

@Serializable
enum class Bounce { NONE, NORMAL, HIGH }

@Serializable
enum class GlowStyle { BORDER, BACKGROUND }

@Serializable
enum class PlayerBackground { NONE, COVER, GRADIENT, COVER_COLOR, SYSTEM }

@Serializable
enum class Gesture { TAP, DOUBLE_TAP, LONG_PRESS, SWIPE_LEFT, SWIPE_RIGHT }

@Serializable
enum class GestureAction {
    NONE, EXPAND, PLAY_PAUSE, NEXT_TRACK, PREV_TRACK, VOLUME_UP, VOLUME_DOWN,
    BACK, HOME, RECENTS, SCREENSHOT, LOCK, FLASHLIGHT, NOTIFICATIONS, QUICK_SETTINGS,
    @Deprecated("Unused")
    OPEN_LAST_NOTIFICATION, QUICK_APPS,
}

@Serializable
enum class EventType {
    CHARGING_ON, CHARGING_OFF, BATTERY_LOW, BATTERY_FULL,
    HEADPHONES_ON, HEADPHONES_OFF, BLUETOOTH_ON,
    WIFI_ON, WIFI_OFF, AIRPLANE_ON, AIRPLANE_OFF,
    USB_ON, USB_OFF, RINGER_MODE, BRIGHTNESS_MODE, UNLOCK, FLASHLIGHT,
    DND_ON, DND_OFF, POWER_SAVE_ON, POWER_SAVE_OFF, HOTSPOT_ON, HOTSPOT_OFF, VPN_ON, VPN_OFF,
}

/** Ringing alarm colour until the user picks another one: warm Material amber, not error red. */
val DefaultAlarmColor = 0xFFFFB74D.toInt()

/** The built-in accent of each event: Material 3 dark-surface semantic colours. */
val EventType.defaultColor: Int
    get() = when (this) {
        EventType.CHARGING_ON, EventType.BATTERY_FULL, EventType.HEADPHONES_ON,
        EventType.HOTSPOT_ON, EventType.VPN_ON, EventType.RINGER_MODE -> 0xFF6DD58C.toInt()
        EventType.BATTERY_LOW -> 0xFFF28B82.toInt()
        EventType.BLUETOOTH_ON, EventType.USB_ON -> 0xFF8AB4F8.toInt()
        EventType.AIRPLANE_ON, EventType.AIRPLANE_OFF -> 0xFFFCAD70.toInt()
        EventType.BRIGHTNESS_MODE, EventType.POWER_SAVE_ON, EventType.FLASHLIGHT -> 0xFFFDD663.toInt()
        EventType.DND_ON -> 0xFFC58AF9.toInt()
        else -> 0xFFE3E3E3.toInt()
    }

@Serializable
enum class SliderKind { VOLUME, BRIGHTNESS }

@Serializable
enum class SliderToggle { NONE, AUTO_BRIGHTNESS, RINGER_MODE, FLASHLIGHT, SCREENSHOT, LOCK, WIFI_PANEL, INTERNET_PANEL, VOLUME_PANEL }

@Serializable
enum class BarcodeFormatKind { QR, CODE_128, CODE_39, EAN_13, EAN_8, UPC_A, ITF, CODABAR }

@Serializable
sealed interface ShortcutItem {
    @Serializable @SerialName("app")
    data class App(val pkg: String) : ShortcutItem

    @Serializable @SerialName("contact")
    data class Contact(val name: String, val phone: String, val emoji: String = "") : ShortcutItem
}

/** User cards: opened by tapping the capsule, browsed with horizontal swipes. */
@Serializable
sealed interface CardConfig {
    val id: Long

    @Serializable @SerialName("shortcuts")
    data class Shortcuts(override val id: Long, val items: List<ShortcutItem> = emptyList(), val collapseOnClick: Boolean = true) : CardConfig

    @Serializable @SerialName("slider")
    data class Slider(override val id: Long, val kind: SliderKind = SliderKind.VOLUME, val toggle: SliderToggle = SliderToggle.NONE) : CardConfig

    @Serializable @SerialName("barcode")
    data class Barcode(override val id: Long, val content: String = "", val format: BarcodeFormatKind = BarcodeFormatKind.QR, val label: String = "") : CardConfig

    @Serializable @SerialName("quick_apps")
    data class QuickApps(override val id: Long, val packages: List<String> = emptyList()) : CardConfig

    @Serializable @SerialName("weather")
    data class Weather(override val id: Long) : CardConfig

    @Serializable @SerialName("toggles")
    data class Toggles(override val id: Long, val toggles: List<SliderToggle> = DEFAULT_TOGGLES) : CardConfig

    @Serializable @SerialName("next_alarm")
    data class NextAlarm(override val id: Long) : CardConfig

    @Serializable @SerialName("widget")
    data class Widget(override val id: Long, val widgetId: Int = -1, val heightDp: Int = 140) : CardConfig
}

val DEFAULT_TOGGLES = listOf(SliderToggle.FLASHLIGHT, SliderToggle.RINGER_MODE, SliderToggle.AUTO_BRIGHTNESS, SliderToggle.SCREENSHOT, SliderToggle.LOCK)

/**
 * SYSTEM: Android's own heads-up shows the notification, the capsule only flashes the sender
 * (avatar + app icon + glow). CAPSULE: the capsule draws the whole notification itself.
 */
@Serializable
enum class NotifStyle { SYSTEM, CAPSULE }

/** What a tap on a live activity does; the other action goes to long press. */
@Serializable
enum class TapBehavior { EXPAND, OPEN_APP }

/** Taxi, delivery, navigation and travel apps whose ongoing notifications become Live Updates. */
val DEFAULT_LIVE_APPS = setOf(
    "ru.yandex.taxi", "com.ubercab", "com.ubercab.eats", "ru.foodfox.client", "ru.yandex.lavka",
    "ru.samokat.android", "ru.ozon.app.android", "com.wildberries.ru", "com.deliveryclub", "ru.sbermarket.client",
    "ru.yandex.yandexnavi", "ru.yandex.yandexmaps", "ru.dublgis.dgismobile", "com.google.android.apps.maps",
    "com.waze", "com.bolt.client", "ee.mtakso.client", "ru.citymobil.passenger", "ru.rzd.pass", "ru.aviasales",
)

@Serializable
data class Settings(
    /** Master switch (quick settings tile): hides the capsule without killing the services. */
    val enabled: Boolean = true,

    // Geometry. Offsets are in px on top of the measured cutout.
    val mode: CapsuleMode = CapsuleMode.CAMERA,
    val offsetX: Int = 0,
    val offsetY: Int = 0,
    val extraWidth: Int = 0,
    val extraHeight: Int = 0,
    val expandedWidthDp: Int = 380,
    val cornerRadiusDp: Int = 32,
    val collapsedVisible: Boolean = true,
    // Event pills: the block width, how far icon / value sit from its edges, text size, and
    // which events show without the words underneath (one row only).
    val eventWidthDp: Int = 140,
    val eventInsetDp: Int = 14,
    val eventTextSp: Int = 14,
    val eventNoCaption: Set<EventType> = emptySet(),
    /** Status bar icons fade out while an event pill is shown. */
    val hideStatusIconsForEvents: Boolean = true,
    // Mini capsule row: extra room between the camera and the side content, and at the ends.
    val miniCameraGapDp: Int = 6,
    val miniEdgeDp: Int = 8,

    // Behaviour.
    val animSpeed: Float = 1f,
    val bounce: Bounce = Bounce.NORMAL,
    val reduceAnimations: Boolean = false,
    val haptics: Boolean = true,
    val showOnLockscreen: Boolean = true,
    val showInLandscape: Boolean = false,
    val hideWithShade: Boolean = true,
    val pauseInPowerSave: Boolean = true,

    // Notifications in the capsule.
    val notificationsEnabled: Boolean = true,
    val notifStyle: NotifStyle = NotifStyle.SYSTEM,
    val notifAllowAll: Boolean = true,
    val notifApps: Set<String> = emptySet(),
    val autoExpandApps: Set<String> = emptySet(),
    val ignoreScreenOff: Boolean = true,
    val ignoreDnd: Boolean = true,
    val ignoreOngoing: Boolean = true,
    val ignoreSilent: Boolean = true,
    val ignoreSensitive: Boolean = false,
    val hideIfAppForeground: Boolean = true,
    val bannerTimeoutSec: Int = 5,
    val expandedTimeoutSec: Int = 12,
    val showImages: Boolean = true,
    val quickReply: Boolean = true,
    val swipeToDismiss: Boolean = true,
    val maxLines: Int = 4,
    val allowTwoPopups: Boolean = true,

    val showCodeChip: Boolean = true,
    val autoCopyCode: Boolean = false,
    val smartReplies: Boolean = true,
    /** System app only: turn off the system heads-up while the capsule shows notifications. */
    val replaceHeadsUp: Boolean = true,

    // Live Updates (Android 16 API + ongoing notifications of chosen apps).
    val liveUpdates: Boolean = true,
    val liveApps: Set<String> = DEFAULT_LIVE_APPS,

    // How live activities react: tap and long press swap these two.
    val tapBehavior: TapBehavior = TapBehavior.EXPAND,
    /** Off: the app lives only in Settings → Dynamic Cloud (the KernelSU module build). */
    val launcherIcon: Boolean = false,

    // Glow on new notifications.
    val glowEnabled: Boolean = true,
    val glowStyle: GlowStyle = GlowStyle.BORDER,
    val autoColor: Boolean = true,
    val defaultColor: Int = 0xFF8AB4F8.toInt(),
    val appColors: Map<String, Int> = emptyMap(),

    // Dynamic cards.
    val dynMedia: Boolean = true,
    val dynTimer: Boolean = true,
    val dynProgress: Boolean = true,
    val dynFlashlight: Boolean = true,
    val dynRecording: Boolean = true,
    val dynHotspot: Boolean = true,
    val dynCall: Boolean = true,
    val dynPrivacy: Boolean = true,
    val mediaAppsBlocked: Set<String> = emptySet(),
    val playerBackground: PlayerBackground = PlayerBackground.COVER,
    val useCoverColors: Boolean = true,
    val equalizer: Boolean = true,
    /** Visualizer driven by the real audio output (needs the microphone permission). */
    val realVisualizer: Boolean = true,
    val lockIndicator: Boolean = true,
    /** A ringing alarm and a finished timer; picked in Settings → Timers. */
    val alarmColor: Int = DefaultAlarmColor,
    /** A paused player leaves the capsule after this many minutes (0 = stays). */
    val pausedPlayerTimeoutMin: Int = 1,

    // Events shown as a short mini-capsule expansion.
    val events: Set<EventType> = setOf(
        EventType.CHARGING_ON, EventType.CHARGING_OFF, EventType.BATTERY_LOW,
        EventType.HEADPHONES_ON, EventType.HEADPHONES_OFF, EventType.RINGER_MODE, EventType.FLASHLIGHT,
        EventType.DND_ON, EventType.DND_OFF, EventType.POWER_SAVE_ON, EventType.POWER_SAVE_OFF,
        EventType.HOTSPOT_ON, EventType.HOTSPOT_OFF, EventType.VPN_ON, EventType.VPN_OFF,
    ),
    /** Colours picked per event; an event missing here keeps its built-in colour. */
    val eventColors: Map<EventType, Int> = emptyMap(),
    val eventDurationMs: Int = 2500,

    val gestures: Map<Gesture, GestureAction> = mapOf(
        Gesture.TAP to GestureAction.EXPAND,
        // A swipe down from the top edge belongs to SystemUI (shade), so the panel is on double tap.
        Gesture.DOUBLE_TAP to GestureAction.QUICK_APPS,
        Gesture.LONG_PRESS to GestureAction.EXPAND,
        Gesture.SWIPE_LEFT to GestureAction.PREV_TRACK,
        Gesture.SWIPE_RIGHT to GestureAction.NEXT_TRACK,
    ),

    /** The tools panel opened from the idle capsule, top to bottom. */
    val cards: List<CardConfig> = listOf(
        CardConfig.Weather(4),
        CardConfig.QuickApps(1, emptyList()),
        CardConfig.Toggles(5),
        CardConfig.Slider(2, SliderKind.VOLUME, SliderToggle.NONE),
        CardConfig.Slider(3, SliderKind.BRIGHTNESS, SliderToggle.NONE),
        CardConfig.NextAlarm(6),
    ),
)

/** The user's colour for this event, or [default] (some events turn red as a warning). */
fun Settings.eventColor(type: EventType, default: Int): Int = eventColors[type] ?: default

/** Settings in one JSON blob in SharedPreferences, exposed as a StateFlow. */
class SettingsStore(private val prefs: android.content.SharedPreferences) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    private val _state = MutableStateFlow(load())
    val state: StateFlow<Settings> = _state

    val value: Settings get() = _state.value

    private fun load(): Settings =
        prefs.getString(KEY, null)?.let { runCatching { json.decodeFromString<Settings>(it) }.getOrNull() } ?: Settings()

    fun update(block: (Settings) -> Settings) {
        val next = block(_state.value)
        if (next == _state.value) return
        _state.value = next
        prefs.edit().putString(KEY, json.encodeToString(Settings.serializer(), next)).apply()
    }

    private companion object {
        // v2: the tools panel replaced the swipeable card pager.
        const val KEY = "settings_v2"
    }
}
