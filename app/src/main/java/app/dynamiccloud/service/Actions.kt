package app.dynamiccloud.service

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.ActivityOptions
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.util.Log
import app.dynamiccloud.Island
import app.dynamiccloud.core.FlashlightLive
import app.dynamiccloud.core.GestureAction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.lang.ref.WeakReference

/** Everything the capsule can *do*: system actions, toggles, launching. Sounds are never played. */
class Actions(private val context: Context) {
    private var serviceRef = WeakReference<AccessibilityService>(null)
    val service: AccessibilityService? get() = serviceRef.get()

    private val mainHandler = Handler(Looper.getMainLooper())
    private val audio = context.getSystemService(AudioManager::class.java)
    private val camera = context.getSystemService(CameraManager::class.java)
    private val vibrator = context.getSystemService(Vibrator::class.java)
    private val torchId: String? = runCatching {
        camera.cameraIdList.firstOrNull { camera.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
    }.getOrNull()

    private val _torchState = MutableStateFlow(false)
    val torchState: StateFlow<Boolean> = _torchState
    val torchOn: Boolean get() = _torchState.value

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId != torchId || enabled == torchOn) return
            _torchState.value = enabled
            if (Island.settings.value.dynFlashlight) {
                if (enabled) Island.hub.put(FlashlightLive(true)) else Island.hub.remove("flashlight")
            }
        }
    }

    fun attach(service: AccessibilityService) {
        serviceRef = WeakReference(service)
        runCatching { camera.registerTorchCallback(torchCallback, mainHandler) }
    }

    fun detach() {
        serviceRef = WeakReference(null)
        runCatching { camera.unregisterTorchCallback(torchCallback) }
    }

    /** The overlay root; haptics go through it so the system haptic settings apply. */
    var hapticView: android.view.View? = null

    /**
     * Haptics the Android way (View.performHapticFeedback): CONFIRM for a completed action,
     * CLOCK_TICK for light taps. Falls back to the vibrator only without a view.
     */
    fun haptic(strong: Boolean = false) {
        if (!Island.settings.value.haptics) return
        val view = hapticView
        if (view != null) {
            view.performHapticFeedback(if (strong) android.view.HapticFeedbackConstants.CONFIRM else android.view.HapticFeedbackConstants.CLOCK_TICK)
            return
        }
        runCatching {
            vibrator.vibrate(VibrationEffect.createPredefined(if (strong) VibrationEffect.EFFECT_HEAVY_CLICK else VibrationEffect.EFFECT_TICK))
        }
    }

    /** Long press / expand gesture feedback. */
    fun hapticLong() {
        if (!Island.settings.value.haptics) return
        hapticView?.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
    }

    fun global(action: Int) = service?.performGlobalAction(action) ?: false

    fun run(action: GestureAction) {
        when (action) {
            GestureAction.NONE, GestureAction.EXPAND, GestureAction.QUICK_APPS, GestureAction.OPEN_LAST_NOTIFICATION -> Unit
            GestureAction.PLAY_PAUSE -> Island.media.playPause()
            GestureAction.NEXT_TRACK -> Island.media.next()
            GestureAction.PREV_TRACK -> Island.media.previous()
            GestureAction.VOLUME_UP -> audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
            GestureAction.VOLUME_DOWN -> audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
            GestureAction.BACK -> global(AccessibilityService.GLOBAL_ACTION_BACK)
            GestureAction.HOME -> global(AccessibilityService.GLOBAL_ACTION_HOME)
            GestureAction.RECENTS -> global(AccessibilityService.GLOBAL_ACTION_RECENTS)
            GestureAction.NOTIFICATIONS -> global(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)
            GestureAction.QUICK_SETTINGS -> global(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)
            // Let the collapse animation finish so the capsule is not in the picture.
            GestureAction.SCREENSHOT -> mainHandler.postDelayed({ global(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT) }, 450)
            GestureAction.LOCK -> global(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
            GestureAction.FLASHLIGHT -> toggleTorch()
        }
    }

    /** Torch brightness levels (Android 13+, 1 when the flash can only be on/off). */
    fun torchMaxLevel(): Int {
        val id = torchId ?: return 1
        return runCatching {
            camera.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
        }.getOrDefault(1)
    }

    fun torchLevel(): Int {
        val id = torchId ?: return 1
        return runCatching { camera.getTorchStrengthLevel(id) }.getOrDefault(1)
    }

    fun setTorchLevel(level: Int) {
        val id = torchId ?: return
        runCatching { camera.turnOnTorchWithStrengthLevel(id, level.coerceIn(1, torchMaxLevel())) }
    }

    fun toggleTorch() {
        val id = torchId ?: return
        runCatching { camera.setTorchMode(id, !torchOn) }
    }

    // Volume.
    fun volume(stream: Int = AudioManager.STREAM_MUSIC): Float =
        audio.getStreamVolume(stream).toFloat() / audio.getStreamMaxVolume(stream).coerceAtLeast(1)

    fun setVolume(fraction: Float, stream: Int = AudioManager.STREAM_MUSIC) {
        val max = audio.getStreamMaxVolume(stream)
        audio.setStreamVolume(stream, (fraction * max).toInt().coerceIn(0, max), 0)
    }

    fun ringerMode(): Int = audio.ringerMode

    /** Normal → vibrate → silent (silent only with DND access, otherwise back to normal). */
    fun cycleRingerMode() {
        val nm = context.getSystemService(NotificationManager::class.java)
        val next = when (audio.ringerMode) {
            AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
            AudioManager.RINGER_MODE_VIBRATE -> if (nm.isNotificationPolicyAccessGranted) AudioManager.RINGER_MODE_SILENT else AudioManager.RINGER_MODE_NORMAL
            else -> AudioManager.RINGER_MODE_NORMAL
        }
        runCatching { audio.ringerMode = next }
    }

    // Brightness. The real maximum is not public on Android 13+, so it is learned from what the system reports.
    fun canWriteSettings() = Settings.System.canWrite(context)

    private fun brightnessMax(): Int {
        val res = context.resources.getIdentifier("config_screenBrightnessSettingMaximum", "integer", "android")
        val fromRes = if (res != 0) runCatching { context.resources.getInteger(res) }.getOrDefault(255) else 255
        val prefs = Island.prefs("runtime")
        val current = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 0)
        val learned = maxOf(prefs.getInt("brightness_max", 0), current, fromRes)
        if (learned != prefs.getInt("brightness_max", 0)) prefs.edit().putInt("brightness_max", learned).apply()
        return learned
    }

    fun brightness(): Float {
        val v = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 0)
        // Perceived brightness is roughly the square root of the linear value.
        val max = brightnessMax().coerceAtLeast(1)
        return kotlin.math.sqrt((v.toFloat() / max).coerceIn(0f, 1f))
    }

    fun setBrightness(fraction: Float) {
        if (!canWriteSettings()) return
        val max = brightnessMax().coerceAtLeast(1)
        val f = fraction.coerceIn(0f, 1f)
        val v = (f * f * max).toInt().coerceIn(1, max)
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, v)
    }

    fun autoBrightness(): Boolean =
        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC

    fun toggleAutoBrightness() {
        if (!canWriteSettings()) return
        Settings.System.putInt(
            context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
            if (autoBrightness()) Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL else Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC,
        )
    }

    // Launching.
    fun launchApp(pkg: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)
            ?: run {
                Log.w("DynamicCloud", "No launch intent for $pkg")
                return false
            }
        return startActivity(intent)
    }

    fun startActivity(intent: Intent): Boolean {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            (service ?: context).startActivity(intent)
            true
        }.getOrElse { e ->
            Log.w("DynamicCloud", "startActivity failed: ${intent.component ?: intent.action}", e)
            false
        }
    }

    fun openPanel(action: String) = startActivity(Intent(action))

    fun call(phone: String) {
        val granted = context.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        startActivity(Intent(if (granted) Intent.ACTION_CALL else Intent.ACTION_DIAL, Uri.parse("tel:$phone")))
    }

    /** Sends a notification PendingIntent; allowed to bring an activity to the front from the overlay. */
    fun send(pi: PendingIntent?, fillIn: Intent? = null): Boolean {
        pi ?: return false
        val sender = service ?: context
        return runCatching {
            if (Build.VERSION.SDK_INT >= 34) {
                val opts = ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS)
                pi.send(sender, 0, fillIn, null, null, null, opts.toBundle())
            } else {
                pi.send(sender, 0, fillIn)
            }
            true
        }.getOrElse { e ->
            Log.w("DynamicCloud", "PendingIntent.send failed", e)
            false
        }
    }
}
