package app.dynamiccloud.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LocalTaxi
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.dynamiccloud.Island
import app.dynamiccloud.core.EventLive
import app.dynamiccloud.core.EventType
import app.dynamiccloud.core.GlowStyle
import app.dynamiccloud.core.ProgressKind
import app.dynamiccloud.core.ProgressLive
import app.dynamiccloud.core.defaultColor
import app.dynamiccloud.core.eventColor
import app.dynamiccloud.service.IslandService
import app.dynamiccloud.util.AppUpdater
import app.dynamiccloud.util.UpdateState
import app.dynamiccloud.util.compareVersions
import app.dynamiccloud.util.currentAppVersion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Bumps on every ON_RESUME so permission rows refresh after returning from system settings. */
@Composable
private fun resumeTick(): Int {
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    return tick
}

private fun Context.granted(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

@Composable
fun HomeScreen(nav: (String) -> Unit) {
    val context = LocalContext.current
    val tick = resumeTick()
    val running by IslandService.running.collectAsState()
    val perms = remember(tick, running) {
        listOf(
            Triple("Служба спец. возможностей", "Рисует капсулу", IslandService.isEnabled(context)),
            Triple("Доступ к уведомлениям", "Уведомления, плеер, звонки, загрузки", NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)),
            Triple("Без ограничений батареи", "Чтобы система не выгружала капсулу в фоне", context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)),
            Triple("Изменение настроек", "Слайдер яркости, автояркость", AndroidSettings.System.canWrite(context)),
            Triple("Микрофон", "Визуализатор по реальному звуку (только вывод звука)", context.granted(Manifest.permission.RECORD_AUDIO)),
        )
    }
    val runtime = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }
    val s by settingsStore.state.collectAsState()
    val system = remember(tick) { app.dynamiccloud.service.SystemIntegration.isSystemApp(context) }
    val secure = remember(tick) { app.dynamiccloud.service.SystemIntegration.hasSecureSettings(context) }
    val missing = perms.withIndex().filter { !it.value.third }

    ScreenScaffold("Dynamic Cloud", onBack = null) {
        MainSwitchCard(
            title = "Использовать Dynamic Cloud",
            subtitle = if (running) "Капсула работает" else "Служба не запущена",
            checked = s.enabled,
        ) { v -> editSettings { it.copy(enabled = v) } }
        Section {
            InfoRow(
                title = if (system) "Системный режим" else "Обычное приложение",
                subtitle = when {
                    system && secure -> "Установлено модулем KernelSU: службы и замена всплывающих уведомлений работают сами"
                    system -> "Модуль установлен, но нет WRITE_SECURE_SETTINGS — проверьте privapp-разрешения"
                    else -> "Установите модуль KernelSU, чтобы встроить капсулу в систему"
                },
                icon = Icons.Rounded.Bolt,
            )
        }
        if (missing.isNotEmpty()) {
            Section("Нужны разрешения") {
                missing.forEach { (i, p) ->
                    PermissionRow(p.first, p.second, false) {
                        when (i) {
                            0 -> context.startActivity(Intent(AndroidSettings.ACTION_ACCESSIBILITY_SETTINGS))
                            1 -> context.startActivity(Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                            2 -> context.startActivity(Intent(AndroidSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}")))
                            3 -> context.startActivity(Intent(AndroidSettings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}")))
                            4 -> runtime.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                        }
                    }
                }
            }
        }
        // One flat list, one topic per row, like the system Settings app.
        Section {
            NavRow("Внешний вид", "Положение, размер, анимации, вибрация", Icons.Rounded.Straighten) { nav("appearance") }
            NavRow("Уведомления", "Как у Google или в капсуле, коды, свечение", Icons.Rounded.Notifications) { nav("notifications") }
            NavRow("Музыка", "Плеер, визуализатор, когда убирать", Icons.Rounded.MusicNote) { nav("music") }
            NavRow("Live Updates", "Такси, доставка, навигация", Icons.Rounded.LocalTaxi) { nav("live") }
            NavRow("Таймеры и загрузки", "Таймеры, загрузки, зарядка, фонарик, замок", Icons.Rounded.Timer) { nav("ongoing") }
            NavRow("События", "Наушники, Wi‑Fi, режим звука, зарядка", Icons.Rounded.Headphones) { nav("events") }
            NavRow("Жесты", "Тап, удержание, двойной тап, свайпы", Icons.Rounded.Gesture) { nav("gestures") }
            NavRow("Панель инструментов", "Двойной тап по капсуле: погода, приложения, переключатели", Icons.Rounded.ViewCarousel) { nav("cards") }
        }
        Section("Система") {
            UpdateRow(system)
            NavRow("Проверка капсулы", "Тестовые сценарии уведомлений, звонков и событий", Icons.Rounded.Science) { nav("diagnostics") }
        }
    }
}

@Composable
fun DiagnosticsScreen(back: () -> Unit) {
    ScreenScaffold("Проверка капсулы", back) {
        Section("Тестовые сценарии") { TestButtons() }
    }
}

@Composable
private fun PermissionRow(title: String, subtitle: String, ok: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Error, null, tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
        Column(Modifier.weight(1f)) { NavRow(title, if (ok) "Включено" else subtitle, onClick = onClick) }
    }
}

@Composable
private fun UpdateRow(system: Boolean) {
    val context = LocalContext.current
    val state by AppUpdater.state.collectAsState()
    val scope = rememberCoroutineScope()
    val ver = remember { currentAppVersion(context) }
    androidx.compose.runtime.LaunchedEffect(ver) {
        val st = AppUpdater.state.value
        if (st is UpdateState.ReadyToInstall && compareVersions(st.release.version, ver) <= 0) {
            AppUpdater.reset()
        }
    }

    val icon = when (state) {
        is UpdateState.UpToDate -> Icons.Rounded.CheckCircle
        is UpdateState.Error -> Icons.Rounded.Error
        else -> Icons.Rounded.SystemUpdate
    }

    val iconTint = when (state) {
        is UpdateState.Error -> MaterialTheme.colorScheme.error
        is UpdateState.Available, is UpdateState.UpToDate, is UpdateState.ReadyToInstall -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val subtitle = when (val s = state) {
        is UpdateState.Idle -> "Версия $ver · Нажмите, чтобы проверить"
        is UpdateState.Checking -> "Проверка обновлений…"
        is UpdateState.UpToDate -> "Установлена последняя версия (${s.currentVersion})"
        is UpdateState.Available -> "Доступна версия ${s.release.tag}"
        is UpdateState.Downloading -> if (s.progress != null) "Загрузка… ${(s.progress * 100).toInt()}%" else "Загрузка…"
        is UpdateState.ReadyToInstall -> "Готово к установке (${s.release.tag})"
        is UpdateState.Error -> s.message
    }

    val clickable = state is UpdateState.Idle || state is UpdateState.UpToDate || state is UpdateState.Error

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(enabled = clickable) { scope.launch { AppUpdater.check(context) } }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = iconTint)
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Text("Обновление через GitHub", style = MaterialTheme.typography.bodyLarge)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (state is UpdateState.Checking) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            } else if (clickable) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
            }
        }

        when (val s = state) {
            is UpdateState.Available -> {
                if (s.release.notes.trim().isNotEmpty()) {
                    Text(
                        s.release.notes.trim().take(280),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 4,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                Row(
                    Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(onClick = { scope.launch { AppUpdater.downloadAndInstall(context, s.release) } }) {
                        Text("Скачать и установить")
                    }
                    TextButton(onClick = { AppUpdater.openReleasePage(context, s.release.htmlUrl) }) {
                        Text(if (system && s.release.ksuZipUrl != null) "KSU / GitHub" else "GitHub")
                    }
                }
            }
            is UpdateState.Downloading -> {
                if (s.progress != null) {
                    val progress = s.progress
                    LinearWavyProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    )
                } else {
                    LinearWavyProgressIndicator(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    )
                }
                Text(
                    "${formatMb(s.downloadedBytes)} / ${formatMb(s.totalBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp),
                )
            }
            is UpdateState.ReadyToInstall -> {
                if (s.needsPermission) {
                    Text(
                        "Разрешите установку из этого источника и нажмите «Установить»",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
                Button(
                    onClick = { AppUpdater.installApk(context, s.apkFile, s.release) },
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 14.dp),
                ) {
                    Text("Установить ${s.release.tag}")
                }
            }
            is UpdateState.Error -> {
                TextButton(
                    onClick = { AppUpdater.openReleasePage(context) },
                    modifier = Modifier.padding(start = 12.dp, bottom = 8.dp),
                ) {
                    Text("Открыть GitHub")
                }
            }
            else -> Unit
        }
    }
}

private fun formatMb(bytes: Long): String {
    if (bytes <= 0) return "—"
    return String.format(java.util.Locale.ROOT, "%.1f МБ", bytes / 1024.0 / 1024.0)
}

@Composable
private fun TestButtons() {
    val context = LocalContext.current
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
        fun post(block: () -> Unit) {
            if (!context.granted(Manifest.permission.POST_NOTIFICATIONS)) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS) else block()
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { post { app.dynamiccloud.util.TestNotifications.message(context) } }) { Text("Сообщение") }
            FilledTonalButton(onClick = { post { app.dynamiccloud.util.TestNotifications.code(context) } }) { Text("Код") }
            FilledTonalButton(onClick = {
                post {
                    Island.scope.launch {
                        for (i in 0..11) {
                            app.dynamiccloud.util.TestNotifications.ride(context, i)
                            delay(2500)
                        }
                    }
                }
            }) { Text("Такси") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = {
                Island.hub.showEvent(EventLive(EventType.CHARGING_ON, "Зарядка", "76%", Island.settings.value.eventColor(EventType.CHARGING_ON, EventType.CHARGING_ON.defaultColor), 0.76f))
            }) { Text("Событие") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { fakeProgress(context, ProgressKind.DOWNLOAD) }) { Text("Скачивание") }
            FilledTonalButton(onClick = { fakeProgress(context, ProgressKind.SYNC) }) { Text("Синхронизация") }
        }
    }
}

private fun fakeProgress(context: Context, kind: ProgressKind) {
    val key = "test-$kind"
    Island.scope.launch {
        for (p in 0..100 step 4) {
            Island.hub.put(ProgressLive(key, "com.whatsapp".takeIf { kind == ProgressKind.SYNC } ?: context.packageName, "Тест", kind, kind.name, p, 100, false, null))
            delay(250)
        }
        delay(800)
        Island.hub.remove(key)
    }
}

@Composable
fun NotificationsScreen(back: () -> Unit) {
    val s by settingsStore.state.collectAsState()
    var picker by remember { mutableStateOf<String?>(null) }
    ScreenScaffold("Уведомления", back) {
        Section {
            SwitchRow("Уведомления в капсуле", s.notificationsEnabled) { v -> editSettings { it.copy(notificationsEnabled = v) } }
            ChoiceRow(
                "Вид", s.notifStyle,
                listOf(
                    app.dynamiccloud.core.NotifStyle.SYSTEM to "Как в Android: системное окно, в капсуле — аватар и свечение",
                    app.dynamiccloud.core.NotifStyle.CAPSULE to "Целиком в капсуле: текст, ответ, кнопка кода",
                ),
            ) { v -> editSettings { it.copy(notifStyle = v) } }
            if (s.notifStyle == app.dynamiccloud.core.NotifStyle.CAPSULE) SwitchRow(
                "Вместо системных всплывающих", s.replaceHeadsUp,
                if (app.dynamiccloud.service.SystemIntegration.hasSecureSettings(LocalContext.current)) "Системные heads-up выключены, пока работает капсула" else "Только в системном режиме (модуль KernelSU)",
            ) { v -> editSettings { it.copy(replaceHeadsUp = v) } }
            ChoiceRow("Какие приложения", s.notifAllowAll, listOf(true to "Все, кроме выбранных", false to "Только выбранные")) { v -> editSettings { it.copy(notifAllowAll = v, notifApps = emptySet()) } }
            NavRow(if (s.notifAllowAll) "Исключения" else "Выбранные приложения", "${s.notifApps.size} прил.") { picker = "apps" }
            NavRow("Авто-разворот", "Сразу показывать полностью: ${s.autoExpandApps.size} прил.") { picker = "expand" }
        }
        Section("Одноразовые коды") {
            SwitchRow("Кнопка «Скопировать код»", s.showCodeChip, "Код из SMS и уведомлений — одним нажатием") { v -> editSettings { it.copy(showCodeChip = v) } }
            SwitchRow("Копировать автоматически", s.autoCopyCode, "Код сразу попадает в буфер обмена") { v -> editSettings { it.copy(autoCopyCode = v) } }
        }
        Section("Не показывать") {
            SwitchRow("При выключенном экране", s.ignoreScreenOff) { v -> editSettings { it.copy(ignoreScreenOff = v) } }
            SwitchRow("В режиме «Не беспокоить»", s.ignoreDnd) { v -> editSettings { it.copy(ignoreDnd = v) } }
            SwitchRow("Несмахиваемые", s.ignoreOngoing, "Кроме музыки, таймеров, звонков и загрузок") { v -> editSettings { it.copy(ignoreOngoing = v) } }
            SwitchRow("Беззвучные", s.ignoreSilent) { v -> editSettings { it.copy(ignoreSilent = v) } }
            SwitchRow("С одноразовыми кодами", s.ignoreSensitive) { v -> editSettings { it.copy(ignoreSensitive = v) } }
            SwitchRow("Если приложение открыто", s.hideIfAppForeground, "Как на iPhone") { v -> editSettings { it.copy(hideIfAppForeground = v) } }
            SwitchRow("На экране блокировки", !s.showOnLockscreen) { v -> editSettings { it.copy(showOnLockscreen = !v) } }
        }
        Section("Вид и действия") {
            SliderRow("Показывать, с", s.bannerTimeoutSec.toFloat(), 2f..15f) { v -> editSettings { it.copy(bannerTimeoutSec = v.toInt()) } }
            SliderRow("Развёрнутое, с", s.expandedTimeoutSec.toFloat(), 4f..30f) { v -> editSettings { it.copy(expandedTimeoutSec = v.toInt()) } }
            SliderRow("Строк текста", s.maxLines.toFloat(), 1f..10f) { v -> editSettings { it.copy(maxLines = v.toInt()) } }
            SwitchRow("Картинки из уведомлений", s.showImages) { v -> editSettings { it.copy(showImages = v) } }
            SwitchRow("Быстрый ответ", s.quickReply) { v -> editSettings { it.copy(quickReply = v) } }
            SwitchRow("Смахнуть, чтобы удалить", s.swipeToDismiss) { v -> editSettings { it.copy(swipeToDismiss = v) } }
            SwitchRow("Подсказки ответов Android", s.smartReplies, "Готовые ответы от системы — отправка одним нажатием") { v -> editSettings { it.copy(smartReplies = v) } }
            SwitchRow("Две капсулы сразу", s.allowTwoPopups, "Второе уведомление маленькой пилюлей ниже") { v -> editSettings { it.copy(allowTwoPopups = v) } }
        }
        Section("Свечение") {
            SwitchRow("Свечение при новом уведомлении", s.glowEnabled) { v -> editSettings { it.copy(glowEnabled = v) } }
            ChoiceRow("Стиль", s.glowStyle, listOf(GlowStyle.BORDER to "Обводка", GlowStyle.BACKGROUND to "Фон")) { v -> editSettings { it.copy(glowStyle = v) } }
            SwitchRow("Цвет по иконке приложения", s.autoColor) { v -> editSettings { it.copy(autoColor = v) } }
            ColorPickerRow("Цвет по умолчанию", s.defaultColor) { v -> editSettings { it.copy(defaultColor = v) } }
        }
    }
    when (picker) {
        "apps" -> AppPickerDialog(if (s.notifAllowAll) "Исключения" else "Приложения", s.notifApps, onDismiss = { picker = null }) { l -> editSettings { it.copy(notifApps = l.toSet()) }; picker = null }
        "expand" -> AppPickerDialog("Авто-разворот", s.autoExpandApps, onDismiss = { picker = null }) { l -> editSettings { it.copy(autoExpandApps = l.toSet()) }; picker = null }
    }
}