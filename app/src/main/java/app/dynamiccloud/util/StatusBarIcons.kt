package app.dynamiccloud.util

import android.content.Context

/**
 * Hides the status bar icons (notification icons, system icons, clock) while an event pill is up,
 * so the pill stands alone. Uses StatusBarManager.disable, the same switch SystemUI uses itself:
 * the icons fade out and back, and the system drops the request if our process dies, so they can
 * never get stuck hidden. Needs STATUS_BAR (privileged, whitelisted by the module).
 */
object StatusBarIcons {
    private const val DISABLE_NOTIFICATION_ICONS = 0x00020000
    private const val DISABLE_SYSTEM_INFO = 0x00100000
    private const val DISABLE_CLOCK = 0x00800000
    private const val HIDE = DISABLE_NOTIFICATION_ICONS or DISABLE_SYSTEM_INFO or DISABLE_CLOCK

    private var hidden = false

    fun set(context: Context, hide: Boolean) {
        if (hide == hidden) return
        val ok = runCatching {
            val sbm = context.getSystemService("statusbar") ?: return
            sbm.javaClass.getMethod("disable", Int::class.javaPrimitiveType).invoke(sbm, if (hide) HIDE else 0)
        }.isSuccess
        if (ok) hidden = hide
    }
}
