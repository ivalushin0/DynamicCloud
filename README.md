<div align="center">

# Dynamic Cloud

**Системный Dynamic Island для Android 12–16 в языке Google Material Design 3 Expressive**

[![Android](https://img.shields.io/badge/Android-12%20–%2016%20(API%2031–36)-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://github.com/ivalushin0/DynamicCloud/releases/latest)
[![Material 3 Expressive](https://img.shields.io/badge/Material%203-Expressive-8AB4F8?style=for-the-badge&logo=materialdesign&logoColor=111318)](https://m3.material.io/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Kotlin-7F52FF?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Latest Release](https://img.shields.io/github/v/release/ivalushin0/DynamicCloud?style=for-the-badge&color=6DD58C&label=Release)](https://github.com/ivalushin0/DynamicCloud/releases/latest)

Капсула вокруг фронтальной камеры, спроектированная в эстетике системного интерфейса Google Pixel / Android 16:  
шрифты **Google Sans**, динамические цвета **Material You**, 9-гранные формы **Cookie**, волнистые индикаторы прогресса с вертикальным бегунком, живой аудиовизуализатор, **Android 16 Live Updates**, заряд наушников **L · R · Кейс**, нативные обновления в **KernelSU** и встроенный апдейтер в настройках.

</div>

---

## Скриншоты (сняты вживую на Android 16 · `v0.19`)

### Музыкальный плеер, наушники и питание
| Мини-плеер · Цвет обложки + бегунок Android 16 | Мини-плеер · Material You (Цвет Android) |
| :---: | :---: |
| ![Плеер — цвет обложки](docs/screenshots/player-cover.png) | ![Плеер — Material You](docs/screenshots/player-system.png) |

| TWS-наушники · Левый · Правый · Кейс | Быстрая / турбозарядка (Вт + ETA) |
| :---: | :---: |
| ![TWS L/R/Case](docs/screenshots/buds-lrc.png) | ![Турбозарядка](docs/screenshots/charging-turbo.png) |

### Live Updates, звонки, будильник и навигация
| Навигация Google Maps (полностью цветная) | Такси Live Update (`ProgressStyle` · Яндекс Go) |
| :---: | :---: |
| ![Навигация Google Maps](docs/screenshots/navigation-maps.png) | ![Такси Яндекс Go](docs/screenshots/taxi-live.png) |

| Активный звонок (Google Телефон стиль) | Звонящий будильник (Google Часы стиль) |
| :---: | :---: |
| ![Активный звонок](docs/screenshots/call-expanded.png) | ![Звонящий будильник](docs/screenshots/alarm-ringing.png) |

| Quick Share · передача файлов | Запись экрана / диктофон |
| :---: | :---: |
| ![Quick Share](docs/screenshots/quick-share.png) | ![Запись экрана](docs/screenshots/recording.png) |

### Уведомления, Панель инструментов Material You и настройки
| Уведомление с одноразовым кодом (OTP) | Развёрнутое сообщение (1-тап + `⌄`) |
| :---: | :---: |
| ![OTP уведомление](docs/screenshots/otp-banner.png) | ![Развёрнутое уведомление](docs/screenshots/notif-expanded.png) |

| Панель инструментов Material You (двойной тап) | Главный экран настроек (Android 16) |
| :---: | :---: |
| ![Панель инструментов](docs/screenshots/tools-panel.png) | ![Настройки Dynamic Cloud](docs/screenshots/settings.png) |

---

## Основные возможности

- **Google Material Design 3 Expressive** — шрифты `Google Sans Display` + `Google Sans Text`, табличные цифры `tnum` во всех таймерах (ширина капсулы не дёргается), динамическая палитра Material You, 9-гранные формы Cookie, морфинг кнопок и физичные пружинные анимации.
- **Музыкальный мини-плеер** — волнистая шкала `WavySeekBar` с фирменным вертикальным бегунком Android 16, живой FFT-визуализатор по реальному аудиопотоку, режимы фона («Цвет обложки», «Цвет Android», градиент, мягко размытая обложка), надёжный переход в плеер по нажатию.
- **TWS-наушники: Левый · Правый · Кейс** — чтение Google Fast Pair метаданных (`BluetoothDevice.getMetadata` + резервный канал `dumpsys bluetooth_manager`) с раздельным зарядом и индикацией зарядки.
- **Android 16 Live Updates** — полноценная поддержка `ProgressStyle` (такси, доставка) с реальной иконкой поставщика, угловым бейджем, вертикальными разделителями чекпоинтов и цветным трекером на волнистой полосе.
- **Навигация, звонки и будильники** — полностью цветная тёмно-изумрудная карточка поворота Google Maps, честный таймер звонка (не тикает во время гудков и на удержании) с красной кнопкой «Завершить», а также будильник с парсингом времени и чёткой иерархией «Отложить / Выключить».
- **Единые системные события и Quick Share** — все 23 системных события (зарядка, батарея, Не беспокоить, режим звука, Wi-Fi, VPN, экономия энергии, Bluetooth) оформлены в единой карточке Google M3 с 9-гранным бейджем, волнистым кольцом или статус-чипом и поддержкой смахивания вверх.
- **Уведомления и коды подтверждения** — нативный 1-тап для открытия приложения, круглая кнопка разворота `⌄`, мгновенное копирование OTP-кодов, быстрый ответ из капсулы, подсказки Android Smart Replies и свайп-удаление.
- **Приватность и двойная активность** — индикатор активной камеры (без ложных срабатываний на Face Unlock и фонарик), разблокировка по лицу, фонарик с регулировкой яркости, пузырёк второй активности с переключением свайпом.
- **Панель инструментов Material You** — прокручиваемая панель по двойному тапу: погода Google At a Glance, быстрые приложения, тоглы с морфингом формы (круги ↔ скруглённые квадраты, 3 состояния режима звука), слайдеры громкости/яркости, ближайший будильник, виджеты и штрихкоды.
- **Удобные обновления** — нативные обновления модуля прямо в **KernelSU / Magisk Manager** (`updateJson`) и встроенная проверка/установка APK из основных настроек приложения.

---

## Установка

### Вариант 1: Обычный APK (без root)
1. Скачайте актуальный `DynamicCloud-*.apk` со страницы [Releases](https://github.com/ivalushin0/DynamicCloud/releases/latest).
2. Установите APK и выдайте запрошенные разрешения на главном экране (Специальные возможности, Доступ к уведомлениям, Игнорирование оптимизации батареи).

### Вариант 2: Системный модуль KernelSU / Magisk (рекомендуется для root)
1. Скачайте `DynamicCloud-*-ksu.zip` со страницы [Releases](https://github.com/ivalushin0/DynamicCloud/releases/latest).
2. Прошейте архив в **KernelSU / KernelSU-Next / Magisk** и перезагрузите устройство.
3. Приложение установится в `/system/priv-app` с белым списком привилегированных прав (`WRITE_SECURE_SETTINGS`, `BLUETOOTH_PRIVILEGED`, `STATUS_BAR`, `ACCESS_SMARTSPACE`, `BIND_APPWIDGET`, `DUMP`):
   - службы включаются автоматически;
   - системные heads-up уведомления подменяются капсулой без дублирования;
   - работают погода At a Glance, Face Unlock, прямое чтение Fast Pair L/R/Кейс и скрытие иконок статус-бара.

### Обновление
- **Через KernelSU / Magisk Manager (для системного режима):** модуль поддерживает `updateJson` — при выходе нового релиза прямо на карточке модуля появится кнопка **«Обновить»** со списком изменений (обновляет APK, системные `privapp`-права и версию модуля).
- **Прямо из приложения (без перезагрузки):** откройте **Настройки Dynamic Cloud → Система → Обновление через GitHub** — приложение проверит последний релиз, скачает APK с волнистым прогрессом и запустит установку.

---

## Сборка из исходников

Требования: **JDK 17+**, **Android SDK (compileSdk 37 / targetSdk 36)**, **Python 3** (для упаковки KernelSU-модуля).

```bash
# Юнит-тесты и релизный APK
./gradlew testDebugUnitTest assembleRelease

# Сборка KernelSU-модуля (создаст dist/DynamicCloud-<version>-ksu.zip и обновит update.json)
python tools/build_module.py
```

---

## Производительность и стабильность

- Кэширование рефлексии `setTouchableInsets` (0 рефлексии на кадрах при 120 Гц).
- Отрисовка свечения в draw-фазе без лишних рекомпозиций Compose.
- Потокобезопасный `AudioVisualizer` и ограниченный `LruCache` для иконок приложений.
- Автоматическое освобождение всех слушателей и корутин при выключении экрана и остановке служб.
