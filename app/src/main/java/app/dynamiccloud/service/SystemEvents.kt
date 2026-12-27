package app.dynamiccloud.service

import android.app.KeyguardManager
import android.app.NotificationManager
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.hardware.camera2.CameraManager
import android.hardware.usb.UsbManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import app.dynamiccloud.Island
import app.dynamiccloud.core.BudsBattery
import app.dynamiccloud.core.EventLive
import app.dynamiccloud.core.EventType
import app.dynamiccloud.core.LockLive
import app.dynamiccloud.core.PrivacyLive
import app.dynamiccloud.core.defaultColor
import app.dynamiccloud.core.eventColor
import app.dynamiccloud.util.BluetoothBattery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * System events as broadcasts and callbacks only. The battery level is followed only while
 * charging (ACTION_BATTERY_CHANGED fires often, so it is not kept registered otherwise).
 */
class SystemEvents(private val context: Context) {
    private val hub get() = Island.hub
    private val settings get() = Island.settings.value
    private val main = Handler(Looper.getMainLooper())
    private val keyguard = context.getSystemService(KeyguardManager::class.java)
    private val power = context.getSystemService(PowerManager::class.java)
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val cameraManager = context.getSystemService(CameraManager::class.java)
    private val activeCameras = mutableSetOf<String>()
    private var privacyJob: Job? = null

    private val cameraCallback = object : CameraManager.AvailabilityCallback() {
        override fun onCameraUnavailable(cameraId: String) {
            if (!settings.dynPrivacy || Island.actions.torchOn || hub.state.value.env.locked || "flashlight" in hub.state.value.lives) return
            activeCameras += cameraId
            privacyJob?.cancel()
            privacyJob = Island.scope.launch {
                delay(250)
                if (activeCameras.isNotEmpty() && settings.dynPrivacy && !Island.actions.torchOn && !hub.state.value.env.locked) {
                    hub.put(PrivacyLive(camera = true))
                }
            }
        }
        override fun onCameraAvailable(cameraId: String) {
            activeCameras -= cameraId
            if (activeCameras.isEmpty()) {
                privacyJob?.cancel()
                privacyJob = null
                hub.remove("privacy")
            }
        }
    }

    private var lastLevel = -1
    private var unlockJob: Job? = null
    /** While charging the level is followed, so the "fully charged" event can be announced once. */
    private var levelWatched = false
    private var fullAnnounced = false
    private var lastRingerMode = -1
    private var lastDndOn: Boolean? = null

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            if (isInitialStickyBroadcast) return
            onBroadcast(intent)
        }
    }

    private val levelReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            if (isInitialStickyBroadcast) return
            val level = readLevel()
            lastLevel = level
            if (level >= 100 && !fullAnnounced) {
                fullAnnounced = true
                event(EventType.BATTERY_FULL, "Заряжено", "100%", CHARGE_COLOR, 1f)
            }
        }
    }

    // With location info, so the event can name the network (needs the location permission and
    // location turned on; otherwise Android hides the name and it just says Wi-Fi).
    private val wifiCallback = object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
        private var connected = false
        private var first = true
        @Volatile private var ssid: String? = null
        /** Posted with a delay; kept so it can be cancelled when the service stops or Wi-Fi drops. */
        val up = Runnable { change(true) }
        // The name arrives with the capabilities right after onAvailable, so the event waits a moment.
        override fun onAvailable(network: Network) {
            main.removeCallbacks(up)
            main.postDelayed(up, 700)
        }
        override fun onLost(network: Network) {
            main.removeCallbacks(up)
            main.post { change(false) }
        }
        override fun onCapabilitiesChanged(network: Network, caps: android.net.NetworkCapabilities) {
            (caps.transportInfo as? android.net.wifi.WifiInfo)?.ssid?.trim('"')
                ?.takeIf { it.isNotEmpty() && it != "<unknown ssid>" }?.let { ssid = it }
        }
        private fun change(on: Boolean) {
            if (on == connected) return
            connected = on
            if (first) { first = false; return }
            event(if (on) EventType.WIFI_ON else EventType.WIFI_OFF, ssid ?: "Wi‑Fi", if (on) "Вкл" else "Выкл", NEUTRAL)
        }
    }

    private val vpnCallback = object : ConnectivityManager.NetworkCallback() {
        private var up = false
        private var first = true
        override fun onAvailable(network: Network) = main.post { change(true) }.let { }
        override fun onLost(network: Network) = main.post { change(false) }.let { }
        private fun change(on: Boolean) {
            if (on == up) return
            up = on
            if (first) { first = false; if (on) return }
            event(if (on) EventType.VPN_ON else EventType.VPN_OFF, "VPN", if (on) "Вкл" else "Выкл", if (on) EventType.VPN_ON.defaultColor else NEUTRAL)
        }
    }

    private val brightnessObserver = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) {
            val auto = Island.actions.autoBrightness()
            event(EventType.BRIGHTNESS_MODE, "Яркость", if (auto) "Авто" else "Ручная", EventType.BRIGHTNESS_MODE.defaultColor)
        }
    }

    fun start() {
        lastRingerMode = context.getSystemService(AudioManager::class.java).ringerMode
        lastDndOn = context.getSystemService(NotificationManager::class.java).currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_LOW)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BT_BATTERY_ACTION)
            addAction(BT_METADATA_ACTION)
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            addAction(android.app.NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
            addAction(HOTSPOT_ACTION)
        }
        context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        runCatching {
            connectivity.registerNetworkCallback(
                NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(), wifiCallback,
            )
        }
        context.contentResolver.registerContentObserver(Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS_MODE), false, brightnessObserver)
        runCatching {
            // A VPN network appearing / going away (any VPN app).
            connectivity.registerNetworkCallback(
                NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_VPN)
                    .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build(),
                vpnCallback,
            )
        }
        runCatching { cameraManager.registerAvailabilityCallback(cameraCallback, main) }

        val locked = keyguard.isKeyguardLocked
        hub.env { it.copy(screenOn = power.isInteractive, locked = locked, powerSave = power.isPowerSaveMode) }
        if (locked && settings.lockIndicator) hub.put(LockLive(true))
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let { onBattery(it, announce = false) }
    }

    fun stop() {
        unlockJob?.cancel()
        unlockJob = null
        privacyJob?.cancel()
        privacyJob = null
        watchLevel(false)
        main.removeCallbacksAndMessages(null)
        runCatching { context.unregisterReceiver(receiver) }
        runCatching { connectivity.unregisterNetworkCallback(wifiCallback) }
        runCatching { connectivity.unregisterNetworkCallback(vpnCallback) }
        runCatching { cameraManager.unregisterAvailabilityCallback(cameraCallback) }
        activeCameras.clear()
        hub.remove("privacy")
        context.contentResolver.unregisterContentObserver(brightnessObserver)
    }

    /** ACTION_BATTERY_CHANGED fires every few seconds, so it is only listened to while charging. */
    private fun watchLevel(on: Boolean) {
        if (on == levelWatched) return
        levelWatched = on
        if (on) {
            runCatching { context.registerReceiver(levelReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), Context.RECEIVER_EXPORTED) }
        } else {
            runCatching { context.unregisterReceiver(levelReceiver) }
        }
    }

    private fun onBroadcast(intent: Intent) {
        when (intent.action) {
            Intent.ACTION_POWER_CONNECTED, Intent.ACTION_POWER_DISCONNECTED -> {
                val sticky = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return
                onBattery(sticky, announce = true, forcePlugged = intent.action == Intent.ACTION_POWER_CONNECTED)
            }
            Intent.ACTION_BATTERY_LOW -> {
                val level = readLevel()
                lastLevel = level
                event(EventType.BATTERY_LOW, "Низкий заряд", "$level%", LOW_COLOR, level / 100f)
            }
            Intent.ACTION_SCREEN_ON -> {
                val locked = keyguard.isKeyguardLocked
                hub.env { it.copy(screenOn = true, locked = locked) }
                if (locked && settings.lockIndicator) hub.put(LockLive(true)) else hub.remove("lock")
                if (locked && faceBefore == null) snapshotFace()
            }
            Intent.ACTION_SCREEN_OFF -> {
                hub.env { it.copy(screenOn = false, locked = keyguard.isKeyguardLocked) }
                snapshotFace()
                hub.clearBanners()
                unlockJob?.cancel()
                if (settings.lockIndicator) hub.put(LockLive(true)) else hub.remove("lock")
            }
            Intent.ACTION_USER_PRESENT -> onUnlock()
            Intent.ACTION_AIRPLANE_MODE_CHANGED -> {
                val on = intent.getBooleanExtra("state", false)
                event(if (on) EventType.AIRPLANE_ON else EventType.AIRPLANE_OFF, "Режим полёта", if (on) "Вкл" else "Выкл", EventType.AIRPLANE_ON.defaultColor)
            }
            AudioManager.RINGER_MODE_CHANGED_ACTION -> {
                val mode = intent.getIntExtra(AudioManager.EXTRA_RINGER_MODE, AudioManager.RINGER_MODE_NORMAL)
                if (mode == lastRingerMode) return
                lastRingerMode = mode
                val (value, color) = when (mode) {
                    AudioManager.RINGER_MODE_SILENT -> "Тихо" to LOW_COLOR
                    AudioManager.RINGER_MODE_VIBRATE -> "Вибро" to EventType.AIRPLANE_ON.defaultColor
                    else -> "Звук" to CHARGE_COLOR
                }
                event(EventType.RINGER_MODE, "Режим звука", value, color)
            }
            PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> {
                val on = power.isPowerSaveMode
                hub.env { it.copy(powerSave = on) }
                event(if (on) EventType.POWER_SAVE_ON else EventType.POWER_SAVE_OFF, "Экономия энергии", if (on) "Вкл" else "Выкл", if (on) EventType.POWER_SAVE_ON.defaultColor else NEUTRAL)
            }
            NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED -> {
                val nm = context.getSystemService(NotificationManager::class.java)
                val on = nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
                if (on == lastDndOn) return
                lastDndOn = on
                event(if (on) EventType.DND_ON else EventType.DND_OFF, "Не беспокоить", if (on) "Вкл" else "Выкл", if (on) EventType.DND_ON.defaultColor else NEUTRAL)
            }
            HOTSPOT_ACTION -> {
                when (intent.getIntExtra("wifi_state", 0)) {
                    HOTSPOT_ENABLED -> {
                        if (settings.dynHotspot) hub.put(app.dynamiccloud.core.HotspotLive())
                        event(EventType.HOTSPOT_ON, "Точка доступа", "Вкл", EventType.HOTSPOT_ON.defaultColor)
                    }
                    HOTSPOT_DISABLED -> {
                        hub.remove("hotspot")
                        event(EventType.HOTSPOT_OFF, "Точка доступа", "Выкл", NEUTRAL)
                    }
                }
            }
            BluetoothDevice.ACTION_ACL_CONNECTED, BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                val device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java) ?: return
                val name = runCatching { device.alias ?: device.name }.getOrNull() ?: "Bluetooth"
                val audio = runCatching { device.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO }.getOrDefault(false)
                val on = intent.action == BluetoothDevice.ACTION_ACL_CONNECTED
                when {
                    audio && on -> {
                        event(EventType.HEADPHONES_ON, name, "", BT_COLOR)
                        // Battery and TWS L/R/Case metadata arrive right after link setup.
                        main.postDelayed({ fetchHeadphoneBattery(device, name) }, 1400)
                    }
                    audio -> event(EventType.HEADPHONES_OFF, name, "", NEUTRAL)
                    on -> event(EventType.BLUETOOTH_ON, name, "", BT_COLOR)
                }
            }
            BT_BATTERY_ACTION -> {
                val level = intent.getIntExtra(BT_BATTERY_EXTRA, -1)
                val device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                val audio = runCatching { device?.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO }.getOrDefault(false)
                // Show the battery right after the "connected" event if it came in first.
                if (level in 0..100 && audio && hub.state.value.event?.type == EventType.HEADPHONES_ON) {
                    val name = runCatching { device?.alias ?: device?.name }.getOrNull() ?: "Наушники"
                    if (device != null) fetchHeadphoneBattery(device, name, fallbackLevel = level)
                    else showHeadphoneBattery(name, level, null)
                }
            }
            BT_METADATA_ACTION -> {
                val device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java) ?: return
                val audio = runCatching { device.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO }.getOrDefault(false)
                if (audio && hub.state.value.event?.type == EventType.HEADPHONES_ON) {
                    val name = runCatching { device.alias ?: device.name }.getOrNull() ?: "Наушники"
                    fetchHeadphoneBattery(device, name)
                }
            }
            UsbManager.ACTION_USB_DEVICE_ATTACHED -> event(EventType.USB_ON, "USB-устройство", "Вкл", BT_COLOR)
            UsbManager.ACTION_USB_DEVICE_DETACHED -> event(EventType.USB_OFF, "USB-устройство", "Выкл", NEUTRAL)
        }
    }

    private fun fetchHeadphoneBattery(device: BluetoothDevice, name: String, fallbackLevel: Int? = null) {
        if (EventType.HEADPHONES_ON !in settings.events) return
        Island.scope.launch {
            val (buds, level) = withContext(Dispatchers.IO) {
                BluetoothBattery.readBuds(device) to (BluetoothBattery.mainLevel(device) ?: fallbackLevel)
            }
            if (buds != null) {
                val avg = listOfNotNull(buds.left, buds.right).takeIf { it.isNotEmpty() }?.average()?.toInt() ?: level ?: 0
                showHeadphoneBattery(name, avg, buds)
            } else if (level != null) {
                showHeadphoneBattery(name, level, null)
            }
        }
    }

    private fun showHeadphoneBattery(name: String, level: Int, buds: BudsBattery?) {
        if (EventType.HEADPHONES_ON !in settings.events) return
        val low = (buds?.let { listOfNotNull(it.left, it.right).minOrNull() } ?: level) <= 20
        hub.showEvent(
            EventLive(
                type = EventType.HEADPHONES_ON,
                title = name,
                value = "$level%",
                color = settings.eventColor(EventType.HEADPHONES_ON, if (low) LOW_COLOR else CHARGE_COLOR),
                progress = level / 100f,
                buds = buds,
            ),
        )
    }

    /** Face unlock counter when the phone got locked; compared on unlock. */
    @Volatile private var faceBefore: Int? = null

    private fun snapshotFace() {
        Island.scope.launch(kotlinx.coroutines.Dispatchers.IO) { faceBefore = app.dynamiccloud.util.Biometrics.faceAccepts() }
    }

    private fun onUnlock() {
        hub.env { it.copy(locked = false) }
        if (!settings.lockIndicator) {
            hub.remove("lock")
            return
        }
        // The lock springs open for a moment (face: in a small square, like Face ID), then goes.
        unlockJob?.cancel()
        unlockJob = Island.scope.launch {
            val before = faceBefore
            faceBefore = null
            val after = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { app.dynamiccloud.util.Biometrics.faceAccepts() }
            hub.put(LockLive(false, face = before != null && after != null && after > before))
            delay(1700)
            hub.remove("lock")
        }
    }

    /**
     * The charge as the status bar shows it. `BatteryManager.BATTERY_PROPERTY_CAPACITY` is the fuel
     * gauge itself and is always current; the sticky ACTION_BATTERY_CHANGED intent is a cached
     * copy that can be a few seconds — and on HyperOS a percent — behind, which is what made the
     * plug-in pill and the low-battery warning show the wrong number.
     */
    private fun readLevel(): Int {
        val capacity = runCatching {
            context.getSystemService(BatteryManager::class.java)?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        }.getOrDefault(-1)
        if (capacity in 0..100) return capacity
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val percent = when {
            level < 0 -> return lastLevel.coerceAtLeast(0)
            // Some ROMs put the percentage straight into EXTRA_LEVEL without a valid scale.
            scale > 0 -> level * 100 / scale
            else -> level
        }
        return percent.coerceIn(0, 100)
    }

    private fun onBattery(intent: Intent, announce: Boolean, forcePlugged: Boolean? = null) {
        val level = readLevel()
        val plugged = forcePlugged ?: (intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0)
        val source = when (intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)) {
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Беспроводная зарядка"
            BatteryManager.BATTERY_PLUGGED_USB -> "Зарядка по USB"
            else -> "Зарядка"
        }
        lastLevel = level
        // Plugged in: follow the level so "fully charged" is caught; unplugged: stop listening.
        watchLevel(plugged)
        fullAnnounced = plugged && level >= 100
        // Charging is only announced: one short pill on plug-in and one on unplug. Nothing stays
        // in the capsule meanwhile and the status bar battery is left alone.
        if (!announce) return
        // Plugging in often wakes the screen a moment later, so these don't wait for screen-on.
        if (plugged) {
            val color = settings.eventColor(EventType.CHARGING_ON, if (level <= 20) LOW_COLOR else CHARGE_COLOR)
            val (chargeTitle, chargeSub) = chargingDetails(intent, source, level)
            hub.showEvent(EventLive(EventType.CHARGING_ON, chargeTitle, "$level%", color, level / 100f, subtitle = chargeSub))
        } else {
            val color = settings.eventColor(EventType.CHARGING_OFF, if (level <= 20) LOW_COLOR else NEUTRAL)
            hub.showEvent(EventLive(EventType.CHARGING_OFF, "Зарядка отключена", "$level%", color, level / 100f))
        }
    }

    /** Reads live wattage and remaining charge time (Pixel Adaptive / Fast Charging pill). */
    private fun chargingDetails(intent: Intent, fallbackSource: String, level: Int): Pair<String, String?> {
        val bm = context.getSystemService(BatteryManager::class.java)
        val maxUa = intent.getIntExtra("max_charging_current", 0)
        val maxUv = intent.getIntExtra("max_charging_voltage", 0)
        val watts = when {
            maxUa > 0 && maxUv > 0 -> ((maxUa.toLong() * maxUv.toLong()) / 1_000_000_000_000L).toInt()
            else -> {
                val mv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
                val ua = runCatching { kotlin.math.abs(bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)) }.getOrDefault(0)
                if (mv > 0 && ua > 0) ((ua.toLong() * mv.toLong()) / 1_000_000_000L).toInt() else 0
            }
        }
        val title = when {
            watts >= 30 -> "Турбозарядка"
            watts >= 15 -> "Быстрая зарядка"
            else -> fallbackSource
        }
        val parts = mutableListOf<String>()
        if (watts in 1..250) parts += "$watts Вт"
        val remainMs = runCatching { bm.computeChargeTimeRemaining() }.getOrDefault(-1L)
        if (level < 100 && remainMs > 60_000L) {
            val mins = (remainMs / 60_000L).toInt()
            parts += if (mins >= 60) "~${mins / 60} ч ${mins % 60} мин до 100%" else "~$mins мин до 100%"
        }
        return title to parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }

    private fun event(type: EventType, title: String, value: String, color: Int, progress: Float? = null) {
        if (!hub.state.value.env.screenOn) return
        // A colour picked in Settings → Events wins over the built-in one.
        hub.showEvent(EventLive(type, title, value, settings.eventColor(type, color), progress))
    }

    companion object {
        private const val BT_BATTERY_ACTION = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        private const val BT_BATTERY_EXTRA = "android.bluetooth.device.extra.BATTERY_LEVEL"
        private const val BT_METADATA_ACTION = "android.bluetooth.device.action.METADATA_CHANGED"
        val CHARGE_COLOR = EventType.CHARGING_ON.defaultColor
        val LOW_COLOR = EventType.BATTERY_LOW.defaultColor
        val BT_COLOR = EventType.BLUETOOTH_ON.defaultColor
        /** "Off" states: readable light grey, not the dark grey that disappeared on black. */
        val NEUTRAL = EventType.CHARGING_OFF.defaultColor
        private const val HOTSPOT_ACTION = "android.net.wifi.WIFI_AP_STATE_CHANGED"
        private const val HOTSPOT_ENABLED = 13
        private const val HOTSPOT_DISABLED = 11
    }
}
