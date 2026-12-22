package app.dynamiccloud

import android.app.Application
import app.dynamiccloud.core.IslandHub
import app.dynamiccloud.core.SettingsStore
import app.dynamiccloud.service.Actions
import app.dynamiccloud.service.AudioVisualizer
import app.dynamiccloud.service.MediaTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Process-wide singletons shared by the services, the overlay and the settings screens. */
object Island {
    lateinit var app: DynamicCloudApp
        private set
    lateinit var settings: SettingsStore
        private set
    lateinit var hub: IslandHub
        private set
    lateinit var media: MediaTracker
        private set
    lateinit var actions: Actions
        private set
    lateinit var visualizer: AudioVisualizer
        private set

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /**
     * Preferences in device-protected storage: readable right after a reboot, before the PIN is
     * entered, so the capsule (and its lock) is there on the very first lock screen.
     */
    fun prefs(name: String): android.content.SharedPreferences =
        app.createDeviceProtectedStorageContext().getSharedPreferences(name, android.content.Context.MODE_PRIVATE)

    /** One-time move of the old credential-protected preferences, once the user storage is unlocked. */
    private fun migrateToDeviceStorage(app: DynamicCloudApp) {
        val um = app.getSystemService(android.os.UserManager::class.java)
        if (!um.isUserUnlocked) return
        val de = app.createDeviceProtectedStorageContext()
        for (name in listOf("settings", "runtime")) runCatching { de.moveSharedPreferencesFrom(app, name) }
    }

    internal fun init(app: DynamicCloudApp) {
        this.app = app
        migrateToDeviceStorage(app)
        settings = SettingsStore(prefs("settings"))
        hub = IslandHub(scope, settings)
        media = MediaTracker(app, hub, settings)
        actions = Actions(app)
        visualizer = AudioVisualizer(app)
    }
}

class DynamicCloudApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Island.init(this)
        app.dynamiccloud.service.SystemIntegration.ensureServices(this)
        // As a system app the settings live in the Settings app; the launcher icon is opt-in.
        if (app.dynamiccloud.service.SystemIntegration.isSystemApp(this)) {
            app.dynamiccloud.service.SystemIntegration.setLauncherIcon(this, Island.settings.value.launcherIcon)
        }
    }
}
