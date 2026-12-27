package app.dynamiccloud.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.dynamiccloud.core.BarcodeFormatKind
import app.dynamiccloud.core.CardConfig
import app.dynamiccloud.core.EventType
import app.dynamiccloud.core.Gesture
import app.dynamiccloud.core.GestureAction
import app.dynamiccloud.core.ShortcutItem
import app.dynamiccloud.core.SliderKind
import app.dynamiccloud.core.SliderToggle
import app.dynamiccloud.core.TapBehavior
import app.dynamiccloud.core.defaultColor
import app.dynamiccloud.util.appLabel

private val EVENT_LABELS = linkedMapOf(
    EventType.CHARGING_ON to "Зарядка подключена",
    EventType.CHARGING_OFF to "Зарядка отключена",
    EventType.BATTERY_LOW to "Низкий заряд",
    EventType.BATTERY_FULL to "Полностью заряжен",
    EventType.HEADPHONES_ON to "Наушники подключены",
    EventType.HEADPHONES_OFF to "Наушники отключены",
    EventType.BLUETOOTH_ON to "Другое Bluetooth-устройство",
    EventType.WIFI_ON to "Wi‑Fi подключён",
    EventType.WIFI_OFF to "Wi‑Fi отключён",
    EventType.AIRPLANE_ON to "Режим полёта вкл",
    EventType.AIRPLANE_OFF to "Режим полёта выкл",
    EventType.USB_ON to "USB подключено",
    EventType.USB_OFF to "USB отключено",
    EventType.RINGER_MODE to "Режим звука",
    EventType.BRIGHTNESS_MODE to "Автояркость",
    EventType.DND_ON to "«Не беспокоить» включено",
    EventType.DND_OFF to "«Не беспокоить» выключено",
    EventType.POWER_SAVE_ON to "Энергосбережение включено",
    EventType.POWER_SAVE_OFF to "Энергосбережение выключено",
    EventType.HOTSPOT_ON to "Точка доступа включена",
    EventType.HOTSPOT_OFF to "Точка доступа выключена",
    EventType.VPN_ON to "VPN подключён",
    EventType.VPN_OFF to "VPN отключён",
)

@Composable
fun EventsScreen(back: () -> Unit) {
    val s by settingsStore.state.collectAsState()
    ScreenScaffold("События", back) {
        Section {
            EVENT_LABELS.forEach { (type, label) ->
                SwitchRow(label, type in s.events) { v -> editSettings { it.copy(events = if (v) it.events + type else it.events - type) }; if (v) Preview.events(listOf(type)) }
            }
        }
        Section("Подпись под значком") {
            EVENT_LABELS.filter { (type, _) -> type in s.events }.forEach { (type, label) ->
                SwitchRow(label, type !in s.eventNoCaption, if (type in s.eventNoCaption) "Только значок и значение" else "Значок, значение и текст") { v ->
                    editSettings { it.copy(eventNoCaption = if (v) it.eventNoCaption - type else it.eventNoCaption + type) }
                    Preview.events(listOf(type))
                }
            }
        }
        Section("Цвет") {
            EVENT_LABELS.filter { (type, _) -> type in s.events }.forEach { (type, label) -> EventColorRow(type, label) }
        }
        Section {
            SwitchRow("Прятать значки строки состояния", s.hideStatusIconsForEvents, "Пока видна плашка события, часы и значки скрываются") { v ->
                editSettings { it.copy(hideStatusIconsForEvents = v) }; Preview.events()
            }
            SliderRow("Длительность, мс", s.eventDurationMs.toFloat(), 1000f..6000f, steps = 9) { v -> editSettings { it.copy(eventDurationMs = v.toInt()) }; Preview.events() }
        }
    }
}

/** The accent of one event: the dot shows the current colour, the dialog offers the palette. */
@Composable
private fun EventColorRow(type: EventType, label: String) {
    val s by settingsStore.state.collectAsState()
    var open by remember { mutableStateOf(false) }
    val custom = s.eventColors[type]
    Row(
        Modifier.fillMaxWidth().clickable { open = true }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (custom != null) {
            Text("свой", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(10.dp))
        }
        Box(Modifier.size(22.dp).clip(CircleShape).background(Color(custom ?: type.defaultColor)))
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(label) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        "Значок и значение в плашке события",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ColorSwatches(custom ?: type.defaultColor) { c ->
                        editSettings { it.copy(eventColors = it.eventColors + (type to c)) }
                        Preview.events(listOf(type))
                    }
                    if (custom != null) {
                        TextButton(onClick = {
                            editSettings { it.copy(eventColors = it.eventColors - type) }
                            Preview.events(listOf(type))
                            open = false
                        }) { Text("По умолчанию") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text("Готово") } },
        )
    }
}

private val ACTION_LABELS = listOf(
    GestureAction.NONE to "Ничего",
    GestureAction.EXPAND to "Развернуть активность / панель",
    GestureAction.QUICK_APPS to "Панель инструментов",
    GestureAction.PLAY_PAUSE to "Пауза / играть",
    GestureAction.NEXT_TRACK to "Следующий трек",
    GestureAction.PREV_TRACK to "Предыдущий трек",
    GestureAction.VOLUME_UP to "Громче",
    GestureAction.VOLUME_DOWN to "Тише",
    GestureAction.BACK to "Назад",
    GestureAction.HOME to "Домой",
    GestureAction.RECENTS to "Недавние",
    GestureAction.NOTIFICATIONS to "Шторка уведомлений",
    GestureAction.QUICK_SETTINGS to "Быстрые настройки",
    GestureAction.SCREENSHOT to "Скриншот",
    GestureAction.LOCK to "Заблокировать",
    GestureAction.FLASHLIGHT to "Фонарик",
)

@Composable
fun GesturesScreen(back: () -> Unit) {
    val s by settingsStore.state.collectAsState()
    val labels = mapOf(
        Gesture.TAP to "Тап", Gesture.DOUBLE_TAP to "Двойной тап", Gesture.LONG_PRESS to "Удержание",
        Gesture.SWIPE_LEFT to "Свайп влево", Gesture.SWIPE_RIGHT to "Свайп вправо",
    )
    ScreenScaffold("Жесты", back) {
        Section("Активность (плеер, такси, таймер…)") {
            ChoiceRow(
                "Тап по капсуле", s.tapBehavior,
                listOf(TapBehavior.EXPAND to "Развернуть в капсуле (удержание — открыть приложение)", TapBehavior.OPEN_APP to "Открыть приложение, как на iPhone (удержание — развернуть)"),
            ) { v -> editSettings { it.copy(tapBehavior = v) } }
        }
        Section("Пустая капсула и свайпы") {
            Gesture.entries.forEach { g ->
                ChoiceRow(labels.getValue(g), s.gestures[g] ?: GestureAction.NONE, ACTION_LABELS) { v -> editSettings { it.copy(gestures = it.gestures + (g to v)) } }
            }
        }
        Text(
            "Когда активностей несколько, свайп по капсуле переключает их. Двойной тап немного задерживает одиночный.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp),
        )
    }
}

@Composable
fun LiveScreen(back: () -> Unit) {
    val s by settingsStore.state.collectAsState()
    var picker by remember { mutableStateOf(false) }
    ScreenScaffold("Live Updates", back) {
        Section {
            SwitchRow("Live Updates в капсуле", s.liveUpdates, "Android 16 Live Updates и постоянные уведомления выбранных приложений") { v -> editSettings { it.copy(liveUpdates = v) } }
            NavRow("Приложения", "${s.liveApps.size} прил.: такси, доставка, навигация…") { picker = true }
        }
        Text(
            "Приложения с поддержкой Android 16 Live Updates попадают в капсулу сами. Для остальных выберите их здесь — " +
                "их постоянное уведомление (поездка, заказ, маршрут) станет живой активностью со статусом и прогрессом.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
    if (picker) {
        AppPickerDialog("Live-приложения", s.liveApps, onDismiss = { picker = false }) { l -> editSettings { it.copy(liveApps = l.toSet()) }; picker = false }
    }
}

@Composable
fun CardsScreen(back: () -> Unit) {
    val s by settingsStore.state.collectAsState()
    val context = LocalContext.current
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Long?>(null) }
    ScreenScaffold("Панель инструментов", back) {
        Text(
            "Открывается двойным тапом по капсуле. Блоки идут сверху вниз в этом порядке.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp),
        )
        Section {
            s.cards.forEachIndexed { i, card ->
                val configurable = card !is CardConfig.Weather && card !is CardConfig.NextAlarm
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        if (configurable) {
                            NavRow(card.title(), card.summary()) { editing = card.id }
                        } else {
                            InfoRow(card.title(), card.summary())
                        }
                    }
                    IconButton(onClick = { move(i, -1) }, enabled = i > 0) { Icon(Icons.Rounded.KeyboardArrowUp, "Выше") }
                    IconButton(onClick = { move(i, 1) }, enabled = i < s.cards.lastIndex) { Icon(Icons.Rounded.KeyboardArrowDown, "Ниже") }
                    IconButton(onClick = {
                        if (card is CardConfig.Widget) app.dynamiccloud.util.Widgets.release(context, card.widgetId)
                        editSettings { st -> st.copy(cards = st.cards.filter { it.id != card.id }) }
                    }) { Icon(Icons.Rounded.Delete, "Удалить") }
                }
            }
        }
        FilledTonalButton(onClick = { adding = true }, modifier = Modifier.padding(start = 8.dp)) {
            Icon(Icons.Rounded.Add, null); Text("Добавить блок")
        }
    }
    if (adding) {
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("Новый блок") },
            text = {
                Column {
                    val id = System.currentTimeMillis()
                    listOf(
                        CardConfig.QuickApps(id) as CardConfig, CardConfig.Shortcuts(id), CardConfig.Slider(id, SliderKind.VOLUME, SliderToggle.RINGER_MODE),
                        CardConfig.Slider(id, SliderKind.BRIGHTNESS, SliderToggle.AUTO_BRIGHTNESS), CardConfig.Barcode(id),
                        CardConfig.Weather(id), CardConfig.Toggles(id), CardConfig.NextAlarm(id), CardConfig.Widget(id),
                    ).forEach { c ->
                        TextButton(onClick = {
                            editSettings { it.copy(cards = it.cards + c) }
                            adding = false
                            if (c !is CardConfig.Weather && c !is CardConfig.NextAlarm) editing = c.id
                        }, modifier = Modifier.fillMaxWidth()) { Text(c.title()) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { adding = false }) { Text("Отмена") } },
        )
    }
    editing?.let { id -> s.cards.firstOrNull { it.id == id }?.let { CardEditor(it) { editing = null } } }
}

private fun move(i: Int, d: Int) = editSettings { s ->
    val l = s.cards.toMutableList()
    val j = (i + d).coerceIn(0, l.lastIndex)
    l.add(j, l.removeAt(i))
    s.copy(cards = l)
}

private fun replaceCard(card: CardConfig) = editSettings { s -> s.copy(cards = s.cards.map { if (it.id == card.id) card else it }) }

private fun CardConfig.title() = when (this) {
    is CardConfig.QuickApps -> "Быстрые приложения"
    is CardConfig.Shortcuts -> "Ярлыки"
    is CardConfig.Slider -> if (kind == SliderKind.VOLUME) "Громкость" else "Яркость"
    is CardConfig.Barcode -> if (format == BarcodeFormatKind.QR) "QR-код" else "Штрихкод"
    is CardConfig.Weather -> "Погода Google"
    is CardConfig.Toggles -> "Переключатели"
    is CardConfig.NextAlarm -> "Ближайший будильник"
    is CardConfig.Widget -> "Виджет"
}

@Composable
private fun CardConfig.summary(): String {
    val context = LocalContext.current
    return when (this) {
        is CardConfig.QuickApps -> packages.joinToString { context.appLabel(it) }.ifEmpty { "Не выбраны" }
        is CardConfig.Shortcuts -> "${items.size} ярлык."
        is CardConfig.Slider -> "Кнопка: ${TOGGLES.firstOrNull { it.first == toggle }?.second}"
        is CardConfig.Barcode -> label.ifEmpty { content.ifEmpty { "Пусто" } }
        is CardConfig.Weather -> "Как в «Краткой информации»"
        is CardConfig.Toggles -> toggles.joinToString { t -> TOGGLES.firstOrNull { it.first == t }?.second.orEmpty() }
        is CardConfig.NextAlarm -> "Время и переход в «Часы»"
        is CardConfig.Widget -> app.dynamiccloud.util.Widgets.info(context, widgetId)?.loadLabel(context.packageManager) ?: "Не выбран"
    }
}

private val TOGGLES = listOf(
    SliderToggle.NONE to "нет", SliderToggle.RINGER_MODE to "режим звука", SliderToggle.AUTO_BRIGHTNESS to "автояркость",
    SliderToggle.FLASHLIGHT to "фонарик", SliderToggle.SCREENSHOT to "скриншот", SliderToggle.LOCK to "блокировка",
    SliderToggle.WIFI_PANEL to "панель Wi‑Fi", SliderToggle.INTERNET_PANEL to "панель интернета", SliderToggle.VOLUME_PANEL to "панель громкости",
)

@Composable
private fun CardEditor(card: CardConfig, close: () -> Unit) {
    var apps by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(card.title()) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (card) {
                    is CardConfig.QuickApps -> TextButton(onClick = { apps = true }) { Text("Выбрать приложения (до 6)") }
                    is CardConfig.Shortcuts -> {
                        TextButton(onClick = { apps = true }) { Text("Приложения") }
                        ContactAdder { contact -> replaceCard(card.copy(items = card.items + contact)) }
                        card.items.filterIsInstance<ShortcutItem.Contact>().forEach { c ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${c.name} · ${c.phone}", modifier = Modifier.weight(1f))
                                IconButton(onClick = { replaceCard(card.copy(items = card.items - c)) }) { Icon(Icons.Rounded.Delete, null) }
                            }
                        }
                    }
                    is CardConfig.Slider -> {
                        ChoiceRow("Слайдер", card.kind, listOf(SliderKind.VOLUME to "Громкость", SliderKind.BRIGHTNESS to "Яркость")) { replaceCard(card.copy(kind = it)) }
                        ChoiceRow("Кнопка", card.toggle, TOGGLES) { replaceCard(card.copy(toggle = it)) }
                    }
                    is CardConfig.Barcode -> {
                        var content by remember { mutableStateOf(card.content) }
                        var label by remember { mutableStateOf(card.label) }
                        OutlinedTextField(content, { content = it; replaceCard(card.copy(content = it)) }, label = { Text("Содержимое") })
                        OutlinedTextField(label, { label = it; replaceCard(card.copy(label = it)) }, label = { Text("Подпись") })
                        ChoiceRow("Формат", card.format, BarcodeFormatKind.entries.map { it to it.name.replace('_', '-') }) { replaceCard(card.copy(format = it)) }
                    }
                    is CardConfig.Toggles -> TOGGLES.filter { it.first != SliderToggle.NONE }.forEach { (t, label) ->
                        SwitchRow(label.replaceFirstChar { it.uppercase() }, t in card.toggles) { on ->
                            replaceCard(card.copy(toggles = if (on) (card.toggles + t).take(6) else card.toggles - t))
                        }
                    }
                    is CardConfig.Weather, is CardConfig.NextAlarm -> Text("Блок работает автоматически и не требует настройки")
                    is CardConfig.Widget -> WidgetPicker(card)
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("Готово") } },
    )
    if (apps) {
        when (card) {
            is CardConfig.QuickApps -> AppPickerDialog("Быстрые приложения", card.packages.toSet(), max = 6, onDismiss = { apps = false }) {
                replaceCard(card.copy(packages = it)); apps = false
            }
            is CardConfig.Shortcuts -> AppPickerDialog("Ярлыки", card.items.filterIsInstance<ShortcutItem.App>().map { it.pkg }.toSet(), onDismiss = { apps = false }) { l ->
                replaceCard(card.copy(items = l.map { ShortcutItem.App(it) } + card.items.filterIsInstance<ShortcutItem.Contact>())); apps = false
            }
            else -> apps = false
        }
    }
}

@Composable
private fun ContactAdder(onAdd: (ShortcutItem.Contact) -> Unit) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf("") }
    Column {
        OutlinedTextField(name, { name = it }, label = { Text("Имя контакта") }, singleLine = true)
        OutlinedTextField(phone, { phone = it }, label = { Text("Телефон") }, singleLine = true)
        OutlinedTextField(emoji, { emoji = it.take(2) }, label = { Text("Эмодзи (необязательно)") }, singleLine = true)
        TextButton(onClick = {
            if (name.isNotBlank() && phone.isNotBlank()) {
                onAdd(ShortcutItem.Contact(name.trim(), phone.trim(), emoji))
                name = ""; phone = ""; emoji = ""
            }
        }) { Text("Добавить контакт") }
    }
}

@Composable
private fun WidgetPicker(card: CardConfig.Widget) {
    val context = LocalContext.current
    val providers = remember { app.dynamiccloud.util.Widgets.providers(context) }
    var error by remember { mutableStateOf<String?>(null) }
    Column {
        SliderRow("Высота, dp", card.heightDp.toFloat(), 80f..320f) { v -> replaceCard(card.copy(heightDp = v.toInt())) }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 360.dp)) {
            items(providers.size) { i ->
                val p = providers[i]
                TextButton(onClick = {
                    app.dynamiccloud.util.Widgets.release(context, card.widgetId)
                    val id = app.dynamiccloud.util.Widgets.bind(context, p.provider)
                    if (id < 0) error = "Нет права BIND_APPWIDGET — нужен системный режим (модуль)"
                    else replaceCard(card.copy(widgetId = id))
                }, modifier = Modifier.fillMaxWidth()) {
                    Text(p.loadLabel(context.packageManager) + " · " + context.appLabel(p.provider.packageName), modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}
