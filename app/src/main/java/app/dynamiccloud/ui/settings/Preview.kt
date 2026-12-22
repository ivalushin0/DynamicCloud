package app.dynamiccloud.ui.settings

import app.dynamiccloud.Island
import app.dynamiccloud.core.EventLive
import app.dynamiccloud.core.EventType
import app.dynamiccloud.core.defaultColor
import app.dynamiccloud.core.eventColor
import app.dynamiccloud.core.IslandHub
import app.dynamiccloud.core.ProgressKind
import app.dynamiccloud.core.ProgressLive
import app.dynamiccloud.core.RecordingKind
import app.dynamiccloud.core.RecordingLive
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Live preview while tuning: any change to a look setting shows the capsule as it will look, and
 * when a setting affects several kinds of pills they take turns, so each can be checked. It keeps
 * going while the user keeps changing things and goes away a few seconds after the last change.
 */
object Preview {
    private enum class Kind { EVENTS, MINI, EXPANDED, PLAYER, ALARM }

    private var job: Job? = null
    private var current: Pair<Kind, List<EventType>>? = null
    @Volatile private var lastChange = 0L

    /** Event pills: the given ones, or a typical set (long words, a warning, a short value). */
    fun events(types: List<EventType> = DEFAULT_EVENTS) = run(Kind.EVENTS, types)

    /** Small pills around the camera (recording, download). */
    fun mini() = run(Kind.MINI, emptyList())

    /** The expanded player, when something is playing (otherwise there is nothing to show). */
    fun player() = run(Kind.PLAYER, emptyList())

    /** The expanded capsule (the tools panel stands in for any expanded view). */
    fun expanded() = run(Kind.EXPANDED, emptyList())

    /** A ringing alarm in the mini capsule, to tune its colour. */
    fun alarm() = run(Kind.ALARM, emptyList())

    private fun run(kind: Kind, types: List<EventType>) {
        lastChange = System.currentTimeMillis()
        val key = kind to types
        // Same preview already cycling: the change is picked up by it, nothing restarts.
        if (current == key && job?.isActive == true) return
        job?.cancel()
        cleanup()
        current = key
        job = Island.scope.launch {
            var i = 0
            while (System.currentTimeMillis() - lastChange < IDLE_MS) {
                when (kind) {
                    Kind.EVENTS -> Island.hub.flashEvent(sample(types[i % types.size]))
                    Kind.MINI -> Island.hub.put(miniSample(i))
                    Kind.ALARM -> Island.hub.put(alarmSample())
                    Kind.EXPANDED -> if (i == 0) Island.hub.expand(IslandHub.TOOLS)
                    Kind.PLAYER -> if (i == 0) {
                        val media = Island.hub.state.value.lives.values.firstOrNull { it is app.dynamiccloud.core.MediaLive }
                        if (media != null) Island.hub.expand(media.key) else return@launch
                    }
                }
                i++
                delay(STEP_MS)
            }
            cleanup()
            current = null
        }
    }

    private fun cleanup() {
        when (current?.first) {
            Kind.MINI, Kind.ALARM -> Island.hub.remove(KEY)
            Kind.EXPANDED, Kind.PLAYER -> Island.hub.collapse()
            else -> Unit
        }
    }

    /** A ringing alarm: the mini capsule shows the alarm glyph and the alarm colour. */
    private fun alarmSample() = app.dynamiccloud.core.TimerLive(
        key = KEY,
        pkg = Island.app.packageName,
        title = "Будильник",
        base = System.currentTimeMillis(),
        countDown = false,
        running = false,
        text = "07:00",
        actions = emptyList(),
        contentIntent = null,
        ringing = true,
    )

    private fun miniSample(i: Int) = if (i % 2 == 0) {
        RecordingLive(KEY, Island.app.packageName, RecordingKind.AUDIO, "Пример", System.currentTimeMillis() - 83_000, emptyList(), null)
    } else {
        ProgressLive(KEY, "com.android.vending", "Google Play", ProgressKind.DOWNLOAD, "Пример", 60, 100, false, null)
    }

    /** A believable pill for each event type, in the colours the real events use. */
    fun sample(type: EventType): EventLive {
        val e = rawSample(type)
        return e.copy(color = Island.settings.value.eventColor(type, e.color))
    }

    private fun rawSample(type: EventType): EventLive {
        val c = type.defaultColor
        return when (type) {
            EventType.CHARGING_ON -> EventLive(type, "Зарядка", "84%", c, 0.84f)
            EventType.CHARGING_OFF -> EventLive(type, "Зарядка отключена", "84%", c, 0.84f)
            EventType.BATTERY_LOW -> EventLive(type, "Низкий заряд", "15%", c, 0.15f)
            EventType.BATTERY_FULL -> EventLive(type, "Заряжено", "100%", c, 1f)
            EventType.HEADPHONES_ON -> EventLive(type, "Galaxy Buds2 Pro", "70%", c, 0.7f)
            EventType.HEADPHONES_OFF -> EventLive(type, "Galaxy Buds2 Pro", "", c)
            EventType.BLUETOOTH_ON -> EventLive(type, "Часы", "Вкл", c)
            EventType.WIFI_ON -> EventLive(type, "Домашняя сеть", "Вкл", c)
            EventType.WIFI_OFF -> EventLive(type, "Домашняя сеть", "Выкл", c)
            EventType.AIRPLANE_ON -> EventLive(type, "Режим полёта", "Вкл", c)
            EventType.AIRPLANE_OFF -> EventLive(type, "Режим полёта", "Выкл", c)
            EventType.USB_ON -> EventLive(type, "USB-устройство", "Вкл", c)
            EventType.USB_OFF -> EventLive(type, "USB-устройство", "Выкл", c)
            EventType.RINGER_MODE -> EventLive(type, "Режим звука", "Вибро", EventType.AIRPLANE_ON.defaultColor)
            EventType.BRIGHTNESS_MODE -> EventLive(type, "Яркость", "Авто", c)
            EventType.DND_ON -> EventLive(type, "Не беспокоить", "Вкл", c)
            EventType.DND_OFF -> EventLive(type, "Не беспокоить", "Выкл", c)
            EventType.POWER_SAVE_ON -> EventLive(type, "Экономия энергии", "Вкл", c)
            EventType.POWER_SAVE_OFF -> EventLive(type, "Экономия энергии", "Выкл", c)
            EventType.HOTSPOT_ON -> EventLive(type, "Точка доступа", "Вкл", c)
            EventType.HOTSPOT_OFF -> EventLive(type, "Точка доступа", "Выкл", c)
            EventType.VPN_ON -> EventLive(type, "VPN", "Вкл", c)
            EventType.VPN_OFF -> EventLive(type, "VPN", "Выкл", c)
            EventType.UNLOCK, EventType.FLASHLIGHT -> EventLive(type, "Фонарик", "Вкл", EventType.FLASHLIGHT.defaultColor)
        }
    }

    private val DEFAULT_EVENTS = listOf(EventType.CHARGING_OFF, EventType.RINGER_MODE, EventType.BATTERY_LOW, EventType.WIFI_ON)
    private const val KEY = "preview"
    private const val STEP_MS = 1800L
    private const val IDLE_MS = 3500L
}
