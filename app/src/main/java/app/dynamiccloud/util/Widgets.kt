package app.dynamiccloud.util

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context

/**
 * Home-screen widgets inside the tools panel. Binding goes through bindAppWidgetIdIfAllowed,
 * which needs BIND_APPWIDGET (privileged, granted by the KernelSU module) — no system dialog.
 */
object Widgets {
    private const val HOST_ID = 4021
    private var host: AppWidgetHost? = null

    fun host(context: Context): AppWidgetHost =
        host ?: AppWidgetHost(context.applicationContext, HOST_ID).also { host = it }

    fun start(context: Context) = runCatching { host(context).startListening() }

    fun stop() = runCatching { host?.stopListening() }

    fun providers(context: Context): List<AppWidgetProviderInfo> =
        AppWidgetManager.getInstance(context).installedProviders
            // Widgets that must be configured first need an activity flow; skip them here.
            .filter { it.configure == null }
            .sortedBy { it.loadLabel(context.packageManager).lowercase() }

    /** Returns the new widget id, or -1 if binding is not allowed. */
    fun bind(context: Context, provider: ComponentName): Int {
        val h = host(context)
        val id = h.allocateAppWidgetId()
        val ok = runCatching { AppWidgetManager.getInstance(context).bindAppWidgetIdIfAllowed(id, provider) }.getOrDefault(false)
        if (!ok) {
            h.deleteAppWidgetId(id)
            return -1
        }
        return id
    }

    fun release(context: Context, id: Int) {
        if (id >= 0) runCatching { host(context).deleteAppWidgetId(id) }
    }

    fun info(context: Context, id: Int): AppWidgetProviderInfo? =
        runCatching { AppWidgetManager.getInstance(context).getAppWidgetInfo(id) }.getOrNull()
}
