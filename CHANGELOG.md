# Nebula Changelog

Все заметные изменения в кроссплатформенном прокси- и VPN-клиенте **Nebula** (Android и Windows) фиксируются в этом файле.

Формат основан на [Keep a Changelog](https://keepachangelog.com/en/1.0.0/), проект придерживается [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

---

## [2.0.8] - 2026-12-26

### Добавлено (Облачный каталог GitHub для кнопок-персонажей и тем)
- **Облачный клиент `CloudCatalogManager` (`:core`) + `CloudCatalogStore` (`:app`):**
  - Загрузка манифеста `catalog/index.json` и ассетов строго по HTTPS с доверенных хостов GitHub (`raw.githubusercontent.com`), защита от path traversal, лимиты размера, обязательная проверка **SHA-256** и локальное офлайн-кеширование (`filesDir/cloud_catalog/`).
- **8 анимированных 3-состоянных персонажей-кнопок (`catalog/buttons/*.zip`):**
  - `groove_buddy` (Весёлый Танцор: сидит → оборачивается → танцует), `cyber_duck` (Кибер-Утка в очках), `astro_cat` (Космо-Кот), `chill_capybara` (Чилл Капибара с мандаринкой и наушниками), `cozy_frog` (Король-Лягуш), `bleep_bot` (Неон-Бот), `neon_slime` (Космо-Слайм) и `cyber_flame` (Живое Пламя).
  - Интеграция в **Студию кнопок и стикеров** (`ButtonStudio.kt`) с загрузкой по нажатию, прогрессом, мгновенным предпросмотром всех 3 состояний и офлайн-сохранением.
- **10 облачных тем (`catalog/themes/*.json`):**
  - Интеграция в **Хаб оформления** (`ThemeHub.kt`) с живым мини-превью `PolarisSky` ещё до загрузки, фильтрацией/поиском, установкой в 1 тап и сохранением во вкладке «Скачанные».
- **Инфраструктура и локализация:** генератор `tools/catalog/build_catalog.py`, инструкция `catalog/README.md` для добавления собственных паков/стикеров Telegram в репозиторий, 5-язычный паритет (`StringsParityTest`), правила R8 (`proguard-rules.pro`) и автотест целостности всех файлов каталога (`CloudCatalogManagerTest`).

---

## [2.0.7] - 2026-12-23

### Исправлено (Windows Desktop — рендеринг, NVIDIA G-Sync/180Hz и стабильность старта)
- **Устранено мерцание всего экрана, кратковременное отключение изображения/окна и баг с артефактом снизу окна на Windows 11 + NVIDIA RTX + 144–240Hz G-Sync/VRR + HAGS:**
  - В `desktop/build.gradle.kts` (`jvmArgs`) и `Main.kt` рендерер Skiko по умолчанию переведён на `SOFTWARE_FAST` (`-Dskiko.renderApi=SOFTWARE_FAST`, `-Dskiko.vsync.enabled=false`) с полным отключением конфликтующего Java2D D3D9/DDraw/OpenGL (`-Dsun.java2d.d3d=false`, `-Dsun.java2d.noddraw=true`, `-Dsun.java2d.opengl=false`). Переопределение доступно через переменную среды `NEBULA_RENDER_API`.
  - В `WindowsWindowStyling.kt` вызовы `DwmSetWindowAttribute` дедуплицированы, перенесены на Swing EDT с проверкой `isDisplayable`, а устаревший атрибут `19` вызывается только при неуспехе атрибута `20`.
  - В `DesktopAppState.kt` добавлена синхронная предзагрузка лёгкого `settings.json` до открытия окна (нулевой скачок темы/иконки на старте) и атомарная публикация через `Snapshot.withMutableSnapshot`.
  - В `DesktopTray.kt` закеширован `BitmapPainter` иконки трея; в `Main.kt` коллбэки `SingleInstanceGuard` и `GlobalHotkeyManager` переведены на `SwingUtilities.invokeLater`.

---

## [2.0.6] - 2026-12-23

### Обновлено ядро (`sing-box` v1.14.4 → v1.14.10)
- **Windows:** обновлён встроенный `sing-box.exe` до официального релиза `v1.14.10` (обновлён SHA-256 в `SingBoxBinaryVerifier`).
- **Android:** собран свежий `libbox.aar` напрямую из `SagerNet/sing-box v1.14.10` (`-s -w -trimpath`, `arm64-v8a`, `armeabi-v7a`, `x86_64`), размер AAR сокращён со 119 МБ до 65 МБ; обновлена реализация `PlatformInterface.underAppStore()` в `LibboxCore.kt`.

### Исправлено и улучшено (генератор конфигов и парсер Xray/v2rayN)
- **Отказ от deprecated-полей sing-box:** удалён устаревший outbound `type: "block"`, правила `RuleAction.BLOCK` генерируют современное действие `"action": "reject"`. Автотесты `CoreConfigAndCompatibilityRegressionTest` проверяют отсутствие предупреждений `deprecated` в выводе реального `sing-box v1.14.10 check`.
- **VLESS / VMess / Trojan:** нормализация Xray `flow=xtls-rprx-vision-udp443` → `xtls-rprx-vision`, добавлен `TransportType.HTTP` для Xray `type=http`, `type=h2` и `type=tcp&headerType=http`, поддержка `fp` в `vmess://`.
- **Shadowsocks SIP002:** исправлена потеря порта при наличии `?plugin=...` или `/` после `host:port`.
- **Hysteria 2 & TUIC v5:** поддержка port hopping (`mport` → `server_ports`), `pinSHA256`, `obfs=none`, валидация `host:port`, а также TUIC `congestion_control`, `udp_relay_mode`, `reduce_rtt` (`zero_rtt_handshake`) и `disable_sni`.
- **Подписки Xray/v2rayN/Marzban/Happ:** `SubscriptionDecoder` теперь парсит JSON-массивы конфигов (`[...]`), извлекает имена серверов из `remarks`, декодирует `profile-title: base64:...`, читает `# subscription-userinfo:` из комментариев и снимает UTF-8 BOM.

---

## [2.0.5] - 2026-12-23

### Добавлено (Android и Windows Desktop)
- **Встроенное автообновление через GitHub Releases (`AppUpdateManager`, `AndroidAppUpdater`, `WindowsAppUpdater`):**
  - Фоновая проверка при запуске приложения и аккуратная верхняя плашка при выходе новой версии.
  - Кнопка **«Проверить обновления»** в настройках Android (`О приложении`) и Windows Desktop (`Настройки → Бэкап и о программе → О Nebula Desktop`).
  - Точный подбор бинарника под платформу: нужный ABI (`arm64-v8a` / `armeabi-v7a` / `x86_64` / `universal`) на Android; автоматическое определение **Setup `.exe`** vs **Portable `.zip`** на Windows.
  - Обязательная проверка контрольной суммы **SHA-256** по `SHA256SUMS`, строгий allowlist доверенных HTTPS-хостов GitHub, защита от Zip Slip и автоматический перезапуск установщика (`RestartApplications=yes`).
- **Синхронизация версий Desktop:** все элементы Windows-клиента (заголовок окна, боковая панель, Mini-Mode, бэкапы, отчёт Доктора и «О программе») привязаны к единой константе `DesktopAppState.APP_VERSION` (`2.0.5`).

### Оптимизировано (Android — батарея и 120Hz OLED)
- **Фоновая работа `ProxyVpnService`:** интервал IPC-обновлений постоянного уведомления увеличен до 10 с (20 с при Battery Saver), подавлены лишние пробуждения от `< 2 КБ/с` keepalive-трафика, обновления UI-состояния статистики полностью пропускаются в фоне, таймер переведён на системный `Chronometer`.
- **Жизненный цикл анимаций (`Theme.kt`):** строгая привязка к `Lifecycle.State.RESUMED` обеспечивает 0% нагрузки на GPU/CPU при сворачивании и выключенном экране.
- **Адаптивный фрейм-пейсинг (`Polaris`, `OrbitControl`, `ButtonFace`):** 30 FPS в покое, 45 FPS в подключённом состоянии и 60 FPS во время коннекта/пульса с реальным интегрированием `dt` — в 3–4 раза меньше нагрузки на GPU на 120Hz-экранах при сохранении плавности.

---

## [2.0.4] - 2026-12-21

### Добавлено и улучшено (Android)
- **Живой движок анимаций (Live Motion Engine, 60/120 FPS):**
  - Исправлено принудительное отключение анимаций на **Samsung (One UI / Android 16–17)** из-за системного режима адаптивного энергосбережения (`PowerManager.isPowerSaveMode`) и ложного сброса `LocalWindowInfo.isWindowFocused`.
  - Переработаны все 9 процедурных фонов (`PolarisSky`): **Потоки** с летящими светящимися частицами, **Шёлк**, **Меш** со звёздной пылью, **Градиент** с восходящими боке-огнями, **Сияние** с расходящимися кольцами, **Космос** с параллаксом и метеорами, **3D-лепестки Сакуры**, **Снег** и **Матрица**, плюс двойная световая волна при подключении.
  - Оживлена орбитальная кнопка (`OrbitControl`): реальное движение спутников со шлейфами по наклонным эллипсам, мерцание звёзд, плавное дыхание в `Idle`, встречные дуги при подключении и верхний стеклянный блик.
- **Студия «Кнопки и стикеры» (`ButtonStudio` / `ButtonFace`):**
  - Добавлено настоящее **3D-вращение кристалла (`Face.CRYSTAL`)** вокруг оси Y с сортировкой 4 граней по глубине, динамическим освещением, 3D-орбитой спереди/сзади и 20 восходящими искрами.
  - Проработаны встроенные стили (**Классика**, **Стекло**, **Минимализм**, **Аура**, **Монолит**), механические пресеты (**Тумблер**, **Рычаг**) и персонажи (**Кот**, **Робот**).
  - Поддержка кастомных кнопок из **PNG / WEBP / GIF / Lottie / TGS** и ZIP-паков Telegram с 3 независимыми слотами (`Выкл`, `Подкл.`, `Вкл`).
- **Хаб «Оформление и темы» (`ThemeHub`) и вкладка «Интерфейс»:**
  - Применение встроенных тем в **1 тап** с сохранением всех родных свойств пресета (без затирания через `ThemeExchange`) + отдельная кнопка редактирования в Конструкторе.
  - Интерактивный **split-сравнитель «День / Ночь»** с прямым перетягиванием пальцем и центральным бегунком.
  - Аппаратное декодирование GIF-обоев (`ImageDecoder` + `AnimatedImageDrawable` на Android 9+), фикс краша `getScaledFrameAtTime` на Android 8.0 (API 26) и полный перевод чтения `SharedPreferences`/`File` с главного потока на `Dispatchers.IO`.
- **Раздельное туннелирование (Приложения) и импорт списков обхода:**
  - Компактная верхняя панель вкладки «Приложения» (однострочный переключатель режима, поиск с кнопками **Импорт** и **Копировать список**).
  - Умный парсер `PackageNameParser`: поддержка форматов **v2rayNG, Hiddify, FlClash, NekoBox, JSON, YAML**, префиксов `package:`/`app:` и **масок** (`ru.yandex.*`, `ru.yande*`, `ru.tinkoff.`).
  - Режимы **Добавить / Заменить**, кнопка **Вставить из буфера**, живой счётчик распознанных записей, загрузка всех установленных пользовательских пакетов и автопереключение в режим **Обход приложений** при импорте.
- **Локализация и сборка:**
  - Полный паритет переводов на 5 языках (`en`, `ru`, `uk`, `zh-CN`, `de`) для всех XML-файлов (`strings`, `phone`, `button_studio`, `designer`, `interface_options`), подтверждённый расширенным `StringsParityTest`.
  - Усилены правила R8 / ProGuard (`proguard-rules.pro`) для Lottie и сериализуемых моделей Studio/Theme.

### Проверка
- Юнит-тесты: `:core` **109**, `:desktop` **27**, `:app` **138** (`0` failures), `:app:lintDebug` **0 errors**, подписанные Release APK (`v2/v3`) проверены вживую на Android 15 Emulator (`nebula_api35`).

---

## [2.0.1 – 2.0.3] - 2026-12-18 — 2026-12-20

### Исправлено и усилено (Windows Desktop & Core)
- **Сетевая безопасность Windows (`WindowsNetworkGuard` + нативный `guard.cpp`):**
  - Устранена причина потери интернета в Windows после аварийного закрытия клиента: внедрён нативный сторожевой механизм отката системного прокси WinINET, маршрутов TUN и DNS.
  - Добавлен автономный скрипт восстановления интернета [`packaging/windows/Repair-Internet.bat`](packaging/windows/Repair-Internet.bat) и подробный отчёт аудита [`docs/DESKTOP_AUDIT_AND_FIX_REPORT.md`](docs/DESKTOP_AUDIT_AND_FIX_REPORT.md).
- **Улучшения транспорта и подписок:**
  - Улучшен `SubscriptionTransport` / `SubscriptionFetcher` и `TrafficSampling` на Android.
  - Выпущены обновлённые сборки Windows (`Nebula-Setup-2.0.3.exe`, `Nebula-Portable-2.0.3.zip`).

---

## [2.0.0] - 2026-12-13

### Добавлено
- **Полный редизайн Android-приложения (Material 3) и Theme Engine V2**:
  - Три фирменных визуальных направления: **Aurora Glass** (по умолчанию), **Clean Mono** и **Soft Material**, плюс 15+ встроенных пресетов.
  - Версионируемая модель `ThemeConfig` v2 (`kotlinx.serialization`) с экспортом и импортом `.nebulatheme`, выбором цвета HSV/HEX, автоматическим **WCAG AA Contrast Guard** (4.5:1 / 3.0:1), вариативными шрифтами (`Inter`, `JetBrains Mono` SIL OFL-1.1) + импорт `.ttf`/`.otf`, 10-секундным откатом рискованных настроек и защитой от циклов сбоя.
  - Анимированный SplashScreen (Android 12+), Edge-to-Edge, Predictive Back, `NavigationRail`, виджет на рабочий стол (`NebulaVpnWidgetProvider`) и плитка быстрых настроек (`VpnTileService`).
- **Редизайн Windows Desktop v2.0.0 и группы подписок**:
  - Обновлены **Dark**, **AMOLED** и **Light** темы с проверкой контраста WCAG AA, 4-вкладочным разделом настроек и исправлением скроллбаров.
  - Сворачиваемые **группы подписок** (обновление, пинг, редактирование, удаление, миграция старых серверов и парсинг `happ://` / `v2rayng://` / `clash://` / `sub://`).
  - Двухколоночный главный экран, проверка Exit IP / HTTP 204, **Mini-Mode HUD**, глобальные горячие клавиши (`Ctrl+Shift+V`, `Ctrl+Shift+N`), раздача по LAN с DPAPI-шифрованием и бэкапы `.nebulabackup`.
- **Ядро (`sing-box` v1.14.4) и протоколы**:
  - **WireGuard** (`endpoints` sing-box v1.14), **SOCKS5**, **HTTP/HTTPS**, обфускация **Hysteria 2 Salamander**, **Auto-Select** (`Single` / `URL-Test` / `Fallback`), TLS-фрагментация, GeoSite/GeoIP, `ClashApiClient`, миграция Room v2 → v3 и горячая перезагрузка туннеля.

### Изменено и исправлено
- Полностью удалён Tor из Android-клиента в пользу единого ядра `sing-box` v1.14.4.
- Устранена утечка файловых дескрипторов `/dev/tun` (`ZERO_TUN_FDS_LEAKED`), переработан `LatencyTester` / `PingTester` в обход VPN.
- Исправлен системный трей Windows (`TrayTextSanitizer` без `□□□□`).
- Проведён аудит безопасности: изоляция виджета, `HttpFetchGuard` против SSRF, лимиты YAML-алиасов, Android Keystore AES-GCM и Windows DPAPI.

---

## [1.2.1] & Earlier Architecture Milestones
- Initial multi-platform release introducing `:core`, `:app` (`libbox.aar` v1.14.4), `:desktop` Windows client, D1–D8 reliability/latency/benchmarking sweeps, Material 3 Routing (`SmartRuleParser`, `RuleConflictDetector`), 5-language parity (`en`, `ru`, `uk`, `zh-CN`, `de`), and baseline soak testing.
