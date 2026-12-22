package app.dynamiccloud.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.os.Build
import android.util.LruCache
import android.widget.Toast
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette

private val labelCache = LruCache<String, String>(128)
private val iconCache = LruCache<String, Bitmap>(48)
private val colorCache = LruCache<String, Int>(128)

fun Context.appLabel(pkg: String): String = labelCache[pkg] ?: runCatching {
    packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
}.getOrDefault(pkg).also { labelCache.put(pkg, it) }

fun Context.appIcon(pkg: String, sizePx: Int = 144): Bitmap? = iconCache["$pkg:$sizePx"] ?: runCatching {
    packageManager.getApplicationIcon(pkg).toBitmap(sizePx, sizePx)
}.getOrNull()?.also { iconCache.put("$pkg:$sizePx", it) }

/** A vivid colour from the app icon, cached per package. */
fun Context.appColor(pkg: String, fallback: Int): Int = colorCache[pkg] ?: run {
    val bmp = appIcon(pkg, 96) ?: return fallback
    val p = Palette.from(bmp).maximumColorCount(8).generate()
    val c = (p.vibrantSwatch ?: p.lightVibrantSwatch ?: p.dominantSwatch)?.rgb ?: fallback
    colorCache.put(pkg, c)
    c
}

fun formatDuration(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = total / 60 % 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

fun Context.copyToClipboard(text: String, label: String = "Dynamic Cloud", showToastOnLegacy: Boolean = false) {
    getSystemService(ClipboardManager::class.java)
        .setPrimaryClip(ClipData.newPlainText(label, text))
    if (showToastOnLegacy && Build.VERSION.SDK_INT < 33) {
        Toast.makeText(this, "Скопировано", Toast.LENGTH_SHORT).show()
    }
}

data class AppEntry(val pkg: String, val label: String)

/** Launchable apps, sorted by label. */
fun Context.launchableApps(): List<AppEntry> {
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        .map { it.activityInfo.packageName }
        .distinct()
        .filter { it != packageName }
        .map { AppEntry(it, appLabel(it)) }
        .sortedBy { it.label.lowercase() }
}

fun Icon.toBitmapOrNull(context: Context, sizePx: Int = 144): Bitmap? =
    runCatching { loadDrawable(context)?.toBitmapSafe(sizePx) }.getOrNull()

fun Drawable.toBitmapSafe(sizePx: Int): Bitmap {
    if (this is BitmapDrawable && bitmap != null) return bitmap
    val w = if (intrinsicWidth > 0) intrinsicWidth.coerceAtMost(sizePx) else sizePx
    val h = if (intrinsicHeight > 0) intrinsicHeight.coerceAtMost(sizePx) else sizePx
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    setBounds(0, 0, w, h)
    draw(Canvas(bmp))
    return bmp
}
