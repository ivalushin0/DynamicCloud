package app.dynamiccloud.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Weather as Google shows it in "At a Glance". */
data class GlanceWeather(val temp: String, val description: String, val icon: Bitmap?)

/**
 * Reads the phone's own "At a Glance" (Android System Intelligence) through the system
 * SmartspaceManager — the same weather Google shows on the lock screen, no network of our own.
 *
 * SmartspaceManager is a @SystemApi guarded by ACCESS_SMARTSPACE (signature|privileged), so this
 * works only when the KernelSU module installs the app as a privileged system app with hidden-API
 * access; otherwise [available] stays false and the weather card says so. All calls go through
 * reflection because the classes are not in the public SDK.
 */
object Smartspace {
    private val _weather = MutableStateFlow<GlanceWeather?>(null)
    val weather: StateFlow<GlanceWeather?> = _weather

    var available = false
        private set

    private var session: Any? = null
    private const val FEATURE_WEATHER = 1

    fun start(context: Context) {
        if (session != null) return
        runCatching {
            val manager = context.getSystemService("smartspace") ?: return
            val configClass = Class.forName("android.app.smartspace.SmartspaceConfig\$Builder")
            val builder = configClass.getConstructor(Context::class.java, String::class.java).newInstance(context, "lockscreen")
            configClass.getMethod("setSmartspaceTargetCount", Int::class.javaPrimitiveType).invoke(builder, 5)
            val config = configClass.getMethod("build").invoke(builder)
            val s = manager.javaClass.getMethod("createSmartspaceSession", config.javaClass).invoke(manager, config)!!
            val listenerClass = Class.forName("android.app.smartspace.SmartspaceSession\$OnTargetsAvailableListener")
            lateinit var listener: Any
            listener = java.lang.reflect.Proxy.newProxyInstance(listenerClass.classLoader, arrayOf(listenerClass)) { _, method, args ->
                // The session keeps listeners in an ArrayMap, so Object methods must work too.
                when (method.name) {
                    "onTargetsAvailable" -> { onTargets(context, args?.get(0) as? List<*>); null }
                    "hashCode" -> System.identityHashCode(listener)
                    "equals" -> args?.get(0) === listener
                    "toString" -> "DynamicCloudSmartspaceListener"
                    else -> null
                }
            }
            s.javaClass.getMethod("addOnTargetsAvailableListener", java.util.concurrent.Executor::class.java, listenerClass)
                .invoke(s, context.mainExecutor, listener)
            s.javaClass.getMethod("requestSmartspaceUpdate").invoke(s)
            session = s
            available = true
        }.onFailure { android.util.Log.w("dc_smartspace", "unavailable", (it as? java.lang.reflect.InvocationTargetException)?.targetException ?: it) }
    }

    fun refresh() {
        session?.let { s -> runCatching { s.javaClass.getMethod("requestSmartspaceUpdate").invoke(s) } }
    }

    fun stop() {
        session?.let { s -> runCatching { s.javaClass.getMethod("close").invoke(s) } }
        session = null
    }

    private fun onTargets(context: Context, targets: List<*>?) {
        val target = targets.orEmpty().firstOrNull { call(it, "getFeatureType") == FEATURE_WEATHER } ?: return
        val header = call(target, "getHeaderAction")
        // Template-based targets (Android 13+) keep the text in templateData.subtitleItem.
        val template = call(target, "getTemplateData")
        val subtitleItem = template?.let { call(it, "getSubtitleItem") }
        val temp = (call(header, "getTitle") as? CharSequence)?.toString()?.takeIf { it.isNotBlank() }
            ?: (subtitleItem?.let { call(call(it, "getText"), "getText") } as? CharSequence)?.toString()
            ?: return
        val description = (call(header, "getContentDescription") as? CharSequence)?.toString()
            ?: (call(header, "getSubtitle") as? CharSequence)?.toString().orEmpty()
        val icon = (call(header, "getIcon") as? Icon) ?: (subtitleItem?.let { call(call(it, "getIcon"), "getIcon") } as? Icon)
        _weather.value = GlanceWeather(temp, description, icon?.toBitmapOrNull(context, 96))
    }

    private fun call(target: Any?, name: String): Any? =
        target?.let { runCatching { it.javaClass.getMethod(name).invoke(it) }.getOrNull() }
}
