<div align="center">

# Dynamic Cloud

**Системный Dynamic Island для Android 12–16 в языке Google Material Design 3 Expressive**

[![Android](https://img.shields.io/badge/Android-12%20–%2016%20(API%2031–36)-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://github.com/ivalushin0/DynamicCloud/releases/latest)
[![Material 3 Expressive](https://img.shields.io/badge/Material%203-Expressive-8AB4F8?style=for-the-badge&logo=materialdesign&logoColor=111318)](https://m3.material.io/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Kotlin-7F52FF?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Latest Release](https://img.shields.io/github/v/release/ivalushin0/DynamicCloud?style=for-the-badge&color=6DD58C&label=Release)](https://github.com/ivalushin0/DynamicCloud/releases/latest)

Капсула вокруг фронтальной камеры, спроектированная так, будто её сделал сам Google для Pixel / Android 16:  
шрифты **Google Sans**, динамические цвета **Material You**, 9-гранные формы **Cookie**, волнистые индикаторы прогресса, живой аудиовизуализатор, **Android 16 Live Updates**, заряд наушников **L · R · Кейс** и встроенное обновление прямо из настроек.

</div>

---

## Скриншоты (сняты вживую на Android 16)

### Музыкальный плеер и TWS-наушники
| Мини-плеер · Цвет обложки | Мини-плеер · Material You (Цвет Android) |
| :---: | :---: |
| ![Плеер — цвет обложки](docs/screenshots/player-cover.png) | ![Плеер — Material You](docs/screenshots/player-system.png) |

| TWS-наушники · Левый · Правый · Кейс | Быстрая / турбозарядка (Вт + ETA) |
| :---: | :---: |
| ![TWS L/R/Case](docs/screenshots/buds-lrc.png) | ![Турбозарядка](docs/screenshots/charging-turbo.png) |

### Live Updates, звонки и навигация
| Навигация Google Maps (полностью цветная) | Такси Live Update (`ProgressStyle` · Яндекс Go) |
| :---: | :---: |
| ![Навигация Google Maps](docs/screenshots/navigation-maps.png) | ![Такси Яндекс Go](docs/screenshots/taxi-live.png) |

| Активный звонок (Google Телефон стиль) | Quick Share · передача файлов |
| :---: | :---: |
| ![Активный звонок](docs/screenshots/call-expanded.png) | ![Quick Share](docs/screenshots/quick-share.png) |

### Уведомления, панель инструментов и настройки
| Уведомление с одноразовым кодом (OTP) | Панель инструментов (двойной тап) | Настройки (Android 16) |
| :---: | :---: | :---: |
| ![OTP уведомление](docs/screenshots/otp-banner.png) | ![Панель инструментов](docs/screenshots/tools-panel.png) | ![Настройки Dynamic Cloud](docs/screenshots/settings.png) |

---

## Основные возможности

- **Google Material Design 3 Expressive** — шрифты `Google Sans Display` + `Google Sans Text`, динамическая палитра обоев Material You, волнистые индикаторы Android 16, морфинг кнопок Play/Pause, тактильная отдача и плавные пружинные анимации.
- **Музыкальный мини-плеер** — волнистая шкала перемотки (`WavySeekBar`), живой FFT-визуализатор по реальному аудиопотоку, режимы фона («Цвет обложки», «Цвет Android», градиент, размытая обложка), мгновенный переход в приложение плеера по нажатию на карточку.
- **TWS-наушники: Левый · Правый · Кейс** — считывает Google Fast Pair метаданные (`BluetoothDevice.getMetadata` + резервный канал `dumpsys bluetooth_manager`) и показывает раздельный заряд каждого наушника и кейса с индикацией зарядки.
- **Android 16 Live Updates** — полноценная поддержка `ProgressStyle` (такси, доставка) с реальной иконкой поставщика, угловым бейджем и цветным трекером на волнистой полосе.
- **Навигация и активные звонки** — полностью цветная тёмно-изумрудная карточка поворота Google Maps без чёрной рамки и карточка активного разговора в стиле Google Телефона (Микрофон / Динамик / Завершить).
- **Quick Share, загрузки и турбозарядка** — аккуратная карточка передачи файлов с волнистым кольцом отмены, индикация мощности зарядки (Вт) и расчётного времени до 100%.
- **Уведомления и коды подтверждения** — чистый Android 16-баннер без дублирования иконок, мгновенное копирование OTP-кодов, быстрые ответы прямо из капсулы, подсказки Android Smart Replies и свайп-удаление.
- **Приватность и системные события** — индикатор активной камеры (как на Pixel), разблокировка по лицу (Face Unlock), фонарик с регулировкой яркости, точка доступа, Wi-Fi, VPN, DND и режим звука.
- **Двойная активность** — второе активное событие отображается пузырьком сбоку камеры; переключение между ними — простым свайпом по капсуле.
- **Панель инструментов по двойному тапу** — погода Google At a Glance, быстрые приложения, переключатели (фонарик, звук, автоповорот, автояркость, блокировка), слайдеры громкости/яркости, будильник, виджеты и штрихкоды.
- **Обновление через GitHub** — встроенная проверка, загрузка и установка новых релизов прямо из основных настроек приложения.

---

## Установка

### Вариант 1: Обычный APK (без root)
1. Скачайте актуальный `DynamicCloud-*.apk` со страницы [Releases](https://github.com/ivalushin0/DynamicCloud/releases/latest).
2. Установите APK и выдайте запрошенные разрешения в главном окне (Специальные возможности, Доступ к уведомлениям, Игнорирование оптимизации батареи).

### Вариант 2: Системный модуль KernelSU (рекомендуется для root)
1. Скачайте `DynamicCloud-*-ksu.zip` со страницы [Releases](https://github.com/ivalushin0/DynamicCloud/releases/latest).
2. Прошейте архив в **KernelSU / KernelSU-Next** и перезагрузите устройство.
3. Приложение установится в `/system/priv-app` с белым списком привилегированных прав (`WRITE_SECURE_SETTINGS`, `BLUETOOTH_PRIVILEGED`, `STATUS_BAR`, `ACCESS_SMARTSPACE`, `BIND_APPWIDGET`, `DUMP`):
   - службы включаются автоматически;
   - системные heads-up уведомления подменяются капсулой без дублирования;
   - работают погода At a Glance, Face Unlock, прямое чтение Fast Pair L/R/Кейс и скрытие иконок статус-бара.

### Обновление
- **Через KernelSU / Magisk Manager (для системного режима):** модуль поддерживает `updateJson` — при выходе нового релиза прямо на карточке модуля в KernelSU появится кнопка **«Обновить»** со списком изменений (обновляет сам APK, системные `privapp`-права и версию модуля).
- **Прямо из приложения (без перезагрузки):** откройте **Настройки Dynamic Cloud → Обновление → Обновление через GitHub** — приложение проверит последний релиз, скачает APK с индикатором прогресса и запустит установку.

---

## Сборка из исходников

Требования: **JDK 17+**, **Android SDK (compileSdk 37 / targetSdk 36)**, **Python 3** (для упаковки KernelSU-модуля).

```bash
# Юнит-тесты и релизный APK
./gradlew testDebugUnitTest assembleRelease

# Сборка KernelSU-модуля (создаст dist/DynamicCloud-<version>-ksu.zip)
python tools/build_module.py
```

---

## Производительность и стабильность

- Кэширование рефлексии `setTouchableInsets` (0 рефлексии на кадрах при 120 Гц).
- Отрисовка свечения в draw-фазе без лишних рекомпозиций Compose.
- Потокобезопасный `AudioVisualizer` и ограниченный `LruCache` для иконок приложений.
- Автоматическое освобождение всех слушателей и корутин при выключении экрана и остановке служб.
