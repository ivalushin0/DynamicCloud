package app.dynamiccloud.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.dynamiccloud.Island
import app.dynamiccloud.core.Bounce
import app.dynamiccloud.core.CapsuleMode
import app.dynamiccloud.core.DefaultAlarmColor
import app.dynamiccloud.core.PlayerBackground
import app.dynamiccloud.service.SystemIntegration

/** Where the capsule is, how big, how it moves and feels. */
@Composable
fun AppearanceScreen(back: () -> Unit) {
    val s by settingsStore.state.collectAsState()
    val context = LocalContext.current
    ScreenScaffold("Внешний вид", back) {
        Section("Расположение") {
            ChoiceRow("Где капсула", s.mode, listOf(CapsuleMode.CAMERA to "Вокруг камеры", CapsuleMode.INDEPENDENT to "Под строкой состояния")) { v -> editSettings { it.copy(mode = v) } }
            SwitchRow("Видна без активностей", s.collapsedVisible, "Чёрная пилюля вокруг камеры") { v -> editSettings { it.copy(collapsedVisible = v) } }
            SwitchRow("В альбомной ориентации", s.showInLandscape) { v -> editSettings { it.copy(showInLandscape = v) } }
        }
        Section("Подгонка под камеру, px") {
            SliderRow("Сдвиг по горизонтали", s.offsetX.toFloat(), -300f..300f) { v -> editSettings { it.copy(offsetX = v.toInt()) }; Preview.mini() }
            SliderRow("Сдвиг по вертикали", s.offsetY.toFloat(), -100f..200f) { v -> editSettings { it.copy(offsetY = v.toInt()) }; Preview.mini() }
            SliderRow("Шире", s.extraWidth.toFloat(), -100f..300f) { v -> editSettings { it.copy(extraWidth = v.toInt()) }; Preview.mini() }
            SliderRow("Выше", s.extraHeight.toFloat(), -60f..120f) { v -> editSettings { it.copy(extraHeight = v.toInt()) }; Preview.mini() }
            TextButton(onClick = { editSettings { it.copy(offsetX = 0, offsetY = 0, extraWidth = 0, extraHeight = 0) } }, modifier = Modifier.padding(start = 8.dp)) { Text("Сбросить подгонку") }
        }
        Section("Плашки событий") {
            SliderRow("Ширина, dp", s.eventWidthDp.toFloat(), 100f..320f) { v -> editSettings { it.copy(eventWidthDp = v.toInt()) }; Preview.events() }
            SliderRow("Значки от краёв, dp", s.eventInsetDp.toFloat(), 4f..40f) { v -> editSettings { it.copy(eventInsetDp = v.toInt()) }; Preview.events() }
            SliderRow("Размер текста, sp", s.eventTextSp.toFloat(), 11f..18f, steps = 6) { v -> editSettings { it.copy(eventTextSp = v.toInt()) }; Preview.events() }
            TextButton(onClick = { Preview.events() }, modifier = Modifier.padding(start = 8.dp)) { Text("Показать примеры") }
        }
        Section("Мини-капсула") {
            SliderRow("Отступ от камеры, dp", s.miniCameraGapDp.toFloat(), 0f..30f) { v -> editSettings { it.copy(miniCameraGapDp = v.toInt()) }; Preview.mini() }
            SliderRow("Отступ от краёв, dp", s.miniEdgeDp.toFloat(), 2f..24f) { v -> editSettings { it.copy(miniEdgeDp = v.toInt()) }; Preview.mini() }
        }
        Section("Раскрытая капсула") {
            SliderRow("Ширина, dp", s.expandedWidthDp.toFloat(), 280f..440f) { v -> editSettings { it.copy(expandedWidthDp = v.toInt()) }; Preview.expanded() }
            SliderRow("Скругление, dp", s.cornerRadiusDp.toFloat(), 12f..48f) { v -> editSettings { it.copy(cornerRadiusDp = v.toInt()) }; Preview.expanded() }
        }
        Section("Анимации и отклик") {
            SliderRow("Скорость", s.animSpeed, 0.6f..1.6f, format = { "%.1fx".format(it) }) { v -> editSettings { it.copy(animSpeed = v) }; Preview.events() }
            ChoiceRow("Пружина", s.bounce, listOf(Bounce.NONE to "Без пружины", Bounce.NORMAL to "Обычная", Bounce.HIGH to "Сильная")) { v -> editSettings { it.copy(bounce = v) }; Preview.events() }
            SwitchRow("Меньше анимаций", s.reduceAnimations, "Без бесконечных анимаций — экономнее") { v -> editSettings { it.copy(reduceAnimations = v) } }
            SwitchRow("Вибрация", s.haptics, "Звуков капсула не издаёт") { v -> editSettings { it.copy(haptics = v) } }
            SwitchRow("Экономия в энергосбережении", s.pauseInPowerSave, "Останавливает анимации и визуализатор") { v -> editSettings { it.copy(pauseInPowerSave = v) } }
        }
        Section {
            SwitchRow("Прятать при открытой шторке", s.hideWithShade) { v -> editSettings { it.copy(hideWithShade = v) } }
            SwitchRow("Иконка на рабочем столе", s.launcherIcon, "Настройки всегда есть в «Настройки → Dynamic Cloud»") { v ->
                editSettings { it.copy(launcherIcon = v) }
                SystemIntegration.setLauncherIcon(context, v)
            }
        }
    }
}

@Composable
fun MusicScreen(back: () -> Unit) {
    val s by settingsStore.state.collectAsState()
    var picker by remember { mutableStateOf(false) }
    ScreenScaffold("Музыка", back) {
        Section {
            SwitchRow("Плеер в капсуле", s.dynMedia) { v -> editSettings { it.copy(dynMedia = v) }; Island.media.publish() }
            SliderRow("Убирать на паузе через, мин", s.pausedPlayerTimeoutMin.toFloat(), 0f..10f, steps = 9, format = { if (it < 1f) "никогда" else it.toInt().toString() }) { v ->
                editSettings { it.copy(pausedPlayerTimeoutMin = v.toInt()) }
                Island.media.publish()
            }
            NavRow("Не показывать для", "${s.mediaAppsBlocked.size} прил.") { picker = true }
        }
        Section("Вид плеера") {
            ChoiceRow(
                "Фон", s.playerBackground,
                listOf(
                    PlayerBackground.COVER to "Размытая обложка",
                    PlayerBackground.COVER_COLOR to "Цвет обложки",
                    PlayerBackground.GRADIENT to "Градиент обложки",
                    PlayerBackground.SYSTEM to "Цвет Android",
                    PlayerBackground.NONE to "Чёрный",
                ),
            ) { v -> editSettings { it.copy(playerBackground = v) }; Preview.player() }
            SwitchRow("Цвета из обложки", s.useCoverColors) { v ->
                editSettings { it.copy(useCoverColors = v) }
                Island.media.publish()
            }
        }
        Section("Визуализатор") {
            SwitchRow("По реальному звуку", s.realVisualizer, "Слушает только то, что играет телефон") { v -> editSettings { it.copy(realVisualizer = v) } }
            SwitchRow("Анимация, если звук недоступен", s.equalizer) { v -> editSettings { it.copy(equalizer = v) } }
        }
    }
    if (picker) {
        AppPickerDialog("Плеер не для", s.mediaAppsBlocked, onDismiss = { picker = false }) { l ->
            editSettings { it.copy(mediaAppsBlocked = l.toSet()) }; Island.media.publish(); picker = false
        }
    }
}

/** Timers, downloads, charging, flashlight, lock — the small ongoing things. */
@Composable
fun OngoingScreen(back: () -> Unit) {
    val s by settingsStore.state.collectAsState()
    ScreenScaffold("Таймеры и загрузки", back) {
        Section {
            SwitchRow("Активные звонки", s.dynCall, "Таймер разговора и кнопки в стиле Google Телефона") { v -> editSettings { it.copy(dynCall = v) } }
            SwitchRow("Таймеры, секундомеры, будильник", s.dynTimer) { v -> editSettings { it.copy(dynTimer = v) } }
            SwitchRow("Загрузки, синхронизация, передача файлов", s.dynProgress, "Значок приложения в кольце прогресса") { v -> editSettings { it.copy(dynProgress = v) } }
            SwitchRow("Запись экрана и диктофон", s.dynRecording, "Красная точка и время записи") { v -> editSettings { it.copy(dynRecording = v) } }
        }
        Section("Цвет") {
            ColorPickerRow(
                "Звонящий будильник", s.alarmColor, DefaultAlarmColor,
                "Значок и время, когда будильник звонит",
            ) { v -> editSettings { it.copy(alarmColor = v) }; Preview.alarm() }
        }
        Section {
            SwitchRow("Фонарик", s.dynFlashlight, "Тап по капсуле выключает") { v -> editSettings { it.copy(dynFlashlight = v) } }
            SwitchRow("Точка доступа", s.dynHotspot, "Тап открывает настройки модема") { v -> editSettings { it.copy(dynHotspot = v) } }
            SwitchRow("Индикатор камеры", s.dynPrivacy, "Зелёный значок, когда приложение использует камеру") { v -> editSettings { it.copy(dynPrivacy = v) } }
            SwitchRow("Замок на экране блокировки", s.lockIndicator) { v -> editSettings { it.copy(lockIndicator = v) } }
        }
    }
}

