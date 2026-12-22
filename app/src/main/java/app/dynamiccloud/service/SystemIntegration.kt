package app.dynamiccloud.service

import android.Manifest
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import app.dynamiccloud.Island

/**
 * What the app can do when the KernelSU module installs it as a privileged system app
 * (WRITE_SECURE_SETTINGS granted by privapp-permissions). As a normal app every call here is a
 * harmless no-op and the user enables things by hand.
 */
object SystemIntegration {
    private const val HEADS_UP = "heads_up_notifications_enabled"
    private const val PREF_HEADS_UP_OFF = "heads_up_off_by_us"

    fun isSystemApp(context: Context) = context.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0

    fun hasSecureSettings(context: Context) =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    /** Turns our accessibility service and notification listener on if something turned them off. */
    fun ensureServices(context: Context) {
        if (!hasSecureSettings(context)) return
        val cr = context.contentResolver
        runCatching {
            val a11y = ComponentName(context, IslandService::class.java).flattenToString()
            val list = Settings.Secure.getString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            if (a11y !in list.split(':')) {
                Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, listOf(list, a11y).filter { it.isNotEmpty() }.joinToString(":"))
            }
            // The master switch can be reset by the system on its own; the list alone is not enough.
            if (Settings.Secure.getInt(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 0) != 1) {
                Settings.Secure.putInt(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            }
            val nls = ComponentName(context, NotifService::class.java).flattenToString()
            val listeners = Settings.Secure.getString(cr, "enabled_notification_listeners").orEmpty()
            if (nls !in listeners.split(':')) {
                Settings.Secure.putString(cr, "enabled_notification_listeners", listOf(listeners, nls).filter { it.isNotEmpty() }.joinToString(":"))
            }
        }
    }

    /**
     * Heads-up replacement: while the capsule is running and shows notifications, the system
     * heads-up is off so nothing pops up twice. Only a value we changed is ever restored.
     */
    fun applyHeadsUp(context: Context, capsuleRunning: Boolean) {
        if (!hasSecureSettings(context)) return
        val s = Island.settings.value
        val want = capsuleRunning && s.enabled && s.notificationsEnabled && s.replaceHeadsUp &&
            s.notifStyle == app.dynamiccloud.core.NotifStyle.CAPSULE
        val prefs = Island.prefs("runtime")
        val cr = context.contentResolver
        runCatching {
            if (want) {
                if (Settings.Global.getInt(cr, HEADS_UP, 1) != 0) {
                    Settings.Global.putInt(cr, HEADS_UP, 0)
                    prefs.edit().putBoolean(PREF_HEADS_UP_OFF, true).apply()
                }
            } else if (prefs.getBoolean(PREF_HEADS_UP_OFF, false)) {
                Settings.Global.putInt(cr, HEADS_UP, 1)
                prefs.edit().putBoolean(PREF_HEADS_UP_OFF, false).apply()
            }
        }
    }

    /**
     * While the capsule shows charging, the status bar battery is redundant: SystemUI's
     * `icon_blacklist` hides it. Only our own "battery" entry is ever added or removed.
     */
    fun setBatteryHidden(context: Context, hidden: Boolean) {
        if (!hasSecureSettings(context)) return
        val cr = context.contentResolver
        runCatching {
            val list = Settings.Secure.getString(cr, ICON_BLACKLIST).orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
            val prefs = Island.prefs("runtime")
            if (hidden && "battery" !in list) {
                Settings.Secure.putString(cr, ICON_BLACKLIST, (list + "battery").joinToString(","))
                prefs.edit().putBoolean(PREF_BATTERY_HIDDEN, true).apply()
            } else if (!hidden && prefs.getBoolean(PREF_BATTERY_HIDDEN, false)) {
                Settings.Secure.putString(cr, ICON_BLACKLIST, (list - "battery").joinToString(","))
                prefs.edit().putBoolean(PREF_BATTERY_HIDDEN, false).apply()
            }
        }
    }

    private const val ICON_BLACKLIST = "icon_blacklist"
    private const val PREF_BATTERY_HIDDEN = "battery_hidden_by_us"

    fun setLauncherIcon(context: Context, visible: Boolean) {
        context.packageManager.setComponentEnabledSetting(
            ComponentName(context, "app.dynamiccloud.LauncherAlias"),
            if (visible) PackageManager.COMPONENT_ENABLED_STATE_DEFAULT else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP,
        )
    }
}

/** After boot or an update: services back on (system app) and the heads-up state re-checked. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        SystemIntegration.ensureServices(context)
        SystemIntegration.applyHeadsUp(context, IslandService.running.value)
    }
}

/** Quick settings tile: capsule on / off. */
class CapsuleTileService : TileService() {
    override fun onStartListening() = refresh()

    override fun onClick() {
        Island.settings.update { it.copy(enabled = !it.enabled) }
        SystemIntegration.applyHeadsUp(this, IslandService.running.value)
        refresh()
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val on = Island.settings.value.enabled
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.subtitle = if (on) "Вкл" else "Выкл"
        tile.updateTile()
    }
}
