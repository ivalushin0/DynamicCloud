package app.dynamiccloud.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

const val GITHUB_REPO = "ivalushin0/DynamicCloud"
const val RELEASES_API = "https://api.github.com/repos/$GITHUB_REPO/releases/latest"
const val RELEASES_URL = "https://github.com/$GITHUB_REPO/releases/latest"

data class ReleaseInfo(
    val tag: String,
    val version: String,
    val title: String,
    val notes: String,
    val htmlUrl: String,
    val apkUrl: String?,
    val apkName: String?,
    val apkSize: Long,
    val ksuZipUrl: String?,
)

sealed interface UpdateState {
    object Idle : UpdateState
    object Checking : UpdateState
    data class UpToDate(val currentVersion: String) : UpdateState
    data class Available(val release: ReleaseInfo) : UpdateState
    data class Downloading(
        val release: ReleaseInfo,
        val progress: Float?,
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : UpdateState
    data class ReadyToInstall(
        val release: ReleaseInfo,
        val apkFile: File,
        val needsPermission: Boolean = false,
    ) : UpdateState
    data class Error(val message: String) : UpdateState
}

fun compareVersions(latest: String, current: String): Int {
    fun normalize(v: String): List<Int> {
        val withoutV = v.trim().trimStart('v', 'V')
        val beforeSuffix = withoutV.substringBefore('-')
        return beforeSuffix.split('.').map { it.toIntOrNull() ?: 0 }
    }

    val a = normalize(latest)
    val b = normalize(current)
    val n = maxOf(a.size, b.size)

    for (i in 0 until n) {
        val av = a.getOrElse(i) { 0 }
        val bv = b.getOrElse(i) { 0 }
        if (av != bv) return av.compareTo(bv)
    }
    return 0
}

fun currentAppVersion(context: Context): String =
    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "0.0"

object AppUpdater {
    private const val USER_AGENT = "DynamicCloud-Updater"

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state

    fun reset() {
        _state.value = UpdateState.Idle
    }

    private fun openWithRedirects(url: String, accept: String, userAgent: String, maxHops: Int = 5): HttpURLConnection {
        var currentUrl = url
        var connection = openConnection(currentUrl, accept, userAgent)

        try {
            for (hop in 0 until maxHops) {
                val code = connection.responseCode
                if (code == HttpURLConnection.HTTP_MOVED_PERM ||
                    code == HttpURLConnection.HTTP_MOVED_TEMP ||
                    code == HttpURLConnection.HTTP_SEE_OTHER ||
                    code == 307 ||
                    code == 308
                ) {
                    val location = connection.getHeaderField("Location")
                        ?: throw IOException("Redirect without Location")
                    connection.disconnect()
                    currentUrl = URL(URL(currentUrl), location).toString()
                    connection = openConnection(currentUrl, accept, userAgent)
                } else {
                    return connection
                }
            }
            throw IOException("Too many redirects")
        } catch (e: Exception) {
            connection.disconnect()
            throw e
        }
    }

    private fun openConnection(url: String, accept: String, userAgent: String): HttpURLConnection {
        return (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            instanceFollowRedirects = false
            setRequestProperty("Accept", accept)
            setRequestProperty("User-Agent", userAgent)
        }
    }

    suspend fun check(context: Context) {
        val current = state.value
        if (current is UpdateState.Checking || current is UpdateState.Downloading) return

        withContext(Dispatchers.IO) {
            _state.value = UpdateState.Checking
            try {
                val connection = openWithRedirects(RELEASES_API, "application/vnd.github+json", USER_AGENT)
                try {
                    when (val code = connection.responseCode) {
                        HttpURLConnection.HTTP_NOT_FOUND -> {
                            _state.value = UpdateState.Error("Релизов на GitHub пока нет")
                            return@withContext
                        }
                        HttpURLConnection.HTTP_FORBIDDEN -> {
                            _state.value = UpdateState.Error("Лимит запросов GitHub, попробуйте позже")
                            return@withContext
                        }
                        HttpURLConnection.HTTP_OK -> Unit
                        else -> {
                            _state.value = UpdateState.Error("Ошибка GitHub: HTTP $code")
                            return@withContext
                        }
                    }

                    val json = connection.inputStream.bufferedReader().use { it.readText() }
                    val release = parseRelease(json)
                    val currentVersion = currentAppVersion(context)

                    if (compareVersions(release.version, currentVersion) > 0) {
                        _state.value = UpdateState.Available(release)
                    } else {
                        _state.value = UpdateState.UpToDate(currentVersion)
                    }
                } finally {
                    connection.disconnect()
                }
            } catch (e: Exception) {
                val msg = when (e) {
                    is java.net.UnknownHostException -> "Нет соединения с GitHub (проверьте доступ к сети в «О приложении»)"
                    is java.net.SocketTimeoutException -> "Превышено время ожидания GitHub"
                    else -> "Ошибка сети: ${e.message ?: e.javaClass.simpleName}"
                }
                _state.value = UpdateState.Error(msg)
            }
        }
    }

    private fun parseRelease(json: String): ReleaseInfo {
        val root = JSONObject(json)
        val tag = root.optString("tag_name", "")
        val name = root.optString("name", tag)
        val body = root.optString("body", "")
        val htmlUrl = root.optString("html_url", RELEASES_URL)
        val assets = root.optJSONArray("assets")

        var apkUrl: String? = null
        var apkName: String? = null
        var apkSize = 0L
        var ksuZipUrl: String? = null

        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val assetName = asset.optString("name")
                val downloadUrl = asset.optString("browser_download_url")

                if (assetName.endsWith(".apk", ignoreCase = true) && apkUrl == null) {
                    apkUrl = downloadUrl
                    apkName = assetName
                    apkSize = asset.optLong("size", 0L)
                }

                if (assetName.endsWith("-ksu.zip", ignoreCase = true) ||
                    (assetName.endsWith(".zip", ignoreCase = true) && assetName.contains("ksu", ignoreCase = true))
                ) {
                    if (ksuZipUrl == null) ksuZipUrl = downloadUrl
                }
            }
        }

        val version = tag.trim().removePrefix("v").removePrefix("V").substringBefore('-')

        return ReleaseInfo(
            tag = tag,
            version = version,
            title = name,
            notes = body,
            htmlUrl = htmlUrl,
            apkUrl = apkUrl,
            apkName = apkName,
            apkSize = apkSize,
            ksuZipUrl = ksuZipUrl,
        )
    }

    suspend fun downloadAndInstall(context: Context, release: ReleaseInfo) {
        if (state.value is UpdateState.Downloading) return

        val apkUrl = release.apkUrl
        if (apkUrl == null) {
            withContext(Dispatchers.Main) { openReleasePage(context, release.htmlUrl) }
            return
        }

        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            dir.listFiles { f -> f.extension.equals("apk", ignoreCase = true) || f.extension.equals("part", ignoreCase = true) }
                ?.forEach { it.delete() }

            val apkName = release.apkName ?: "${release.tag}.apk"
            val part = File(dir, "$apkName.part")
            val final = File(dir, apkName)

            try {
                _state.value = UpdateState.Downloading(release, null, 0L, release.apkSize)

                val connection = openWithRedirects(
                    apkUrl,
                    "application/vnd.android.package-archive,application/octet-stream,*/*",
                    USER_AGENT,
                )

                try {
                    val code = connection.responseCode
                    if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_PARTIAL) {
                        _state.value = UpdateState.Error("Ошибка загрузки: HTTP $code")
                        return@withContext
                    }

                    val total = connection.contentLengthLong.takeIf { it > 0 } ?: release.apkSize
                    connection.inputStream.use { input ->
                        part.outputStream().use { output ->
                            val buffer = ByteArray(8192)
                            var bytes = 0L
                            var lastEmit = 0L

                            fun emit(force: Boolean = false) {
                                val now = System.currentTimeMillis()
                                if (force || now - lastEmit >= 120) {
                                    val progress = if (total > 0) (bytes.toFloat() / total).coerceIn(0f, 1f) else null
                                    _state.value = UpdateState.Downloading(release, progress, bytes, total)
                                    lastEmit = now
                                }
                            }

                            emit(force = true)

                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                bytes += read
                                emit()
                            }

                            emit(force = true)
                        }
                    }

                    if (!part.renameTo(final)) {
                        part.copyTo(final, overwrite = true)
                        part.delete()
                    }

                    withContext(Dispatchers.Main) {
                        installApk(context, final, release)
                    }
                } finally {
                    connection.disconnect()
                }
            } catch (e: Exception) {
                part.delete()
                _state.value = UpdateState.Error("Ошибка загрузки: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    fun installApk(context: Context, apkFile: File, release: ReleaseInfo) {
        if (!context.packageManager.canRequestPackageInstalls()) {
            _state.value = UpdateState.ReadyToInstall(release, apkFile, needsPermission = true)
            val intent = Intent(
                AndroidSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } else {
            _state.value = UpdateState.ReadyToInstall(release, apkFile, needsPermission = false)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    fun openReleasePage(context: Context, url: String = RELEASES_URL) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
