# Nebula v2.0.8 — Кроссплатформенный прокси- и VPN-клиент (Android и Windows)

**Nebula** — открытый, быстрый и ориентированный на приватность прокси- и VPN-клиент для **Android** и **Windows**, написанный полностью на **Kotlin** с использованием **Jetpack Compose**, **Compose Multiplatform** и официального ядра [sing-box](https://github.com/SagerNet/sing-box) (`libbox` **v1.14.10**).

Nebula v2.0.8 добавляет **Облачный каталог GitHub прямо внутри приложения** (`catalog/`): 8 готовых **анимированных 3-состоянных персонажей-кнопок** (сидит → оборачивается → танцует) и **10 облачных тем**, загружаемых по требованию с проверкой SHA-256 без увеличения размера APK, а также включает все улучшения ядра `sing-box v1.14.10`, автообновления и фикс рендеринга Windows 11 / NVIDIA 144–240Hz.

---

## Скачать (`v2.0.8` — актуальный релиз)

Готовые установочные пакеты и подписанные APK доступны на странице [GitHub Releases (`v2.0.8`)](https://github.com/gamma228/nebula/releases/tag/v2.0.8):

### Android (8.0+ / API 26–35, включая Android 15–17 и Samsung One UI)
| Файл | Архитектура / Назначение | Примечание |
|---|---|---|
| `Nebula-2.0.8-arm64-v8a.apk` | 64-bit ARM (`arm64-v8a`) | **Рекомендуется** для современных смартфонов (Samsung S25 Ultra, Pixel, Xiaomi и др.) |
| `Nebula-2.0.8-armeabi-v7a.apk` | 32-bit ARM (`armeabi-v7a`) | Для старых 32-разрядных ARM-устройств |
| `Nebula-2.0.8-x86_64.apk` | 64-bit x86 (`x86_64`) | Для эмуляторов Android и устройств x86_64 |
| `Nebula-2.0.8-universal.apk` | Универсальный APK | Все архитектуры в одном файле |

### Windows (Windows 10 1809+ / 11 x64)
| Файл | Тип | Примечание |
|---|---|---|
| `Nebula-Setup-2.0.8.exe` | Установщик Inno Setup | **Рекомендуется** (включает JRE, `sing-box.exe v1.14.10`, `wintun.dll`, `guard`, `Repair-Internet.bat` и автообновление) |
| `Nebula-Portable-2.0.8.zip` | Портативный ZIP-архив | Распакуйте в любую папку и запускайте `Nebula.exe` без установки (поддерживает автообновление) |

### Проверка контрольных сумм (`SHA256SUMS-v2.0.8.txt`)
```powershell
# PowerShell (Windows)
Get-FileHash .\Nebula-2.0.8-arm64-v8a.apk -Algorithm SHA256
Get-FileHash .\Nebula-Setup-2.0.8.exe -Algorithm SHA256
```
```bash
# Linux / macOS / Git Bash
sha256sum -c SHA256SUMS-v2.0.8.txt
```

---

## Что нового в v2.0.8

### Облачный каталог кнопок-персонажей и тем с GitHub (`catalog/`)
- **8 готовых анимированных 3-состоянных персонажей-кнопок в «Студии кнопок и стикеров»:**
  - Загружаются по нажатию прямо из репозитория `gamma228/nebula/catalog/` с проверкой **SHA-256** и локальным офлайн-кешем (размер каждого пака ~4–5 КБ — 0 лишнего веса в APK!).
  - У каждого персонажа **3 полноценные Lottie-анимации** (`Выкл` → `Подкл.` → `Вкл`): **Весёлый Танцор** (сидит → оборачивается → танцует), **Кибер-Утка** (в духе Telegram-стикеров, в очках), **Космо-Кот**, **Чилл Капибара** (с мандаринкой и наушниками), **Король-Лягуш**, **Неон-Бот**, **Космо-Слайм** и **Живое Пламя**.
  - Вы можете добавлять любые собственные паки стикеров (`.tgs` / `.json` / `.gif` / `.webp` / `.png` в ZIP с `off`, `connecting`, `on`) как локально на телефоне, так и в папку [`catalog/`](catalog/README.md) репозитория — приложение подхватит их без пересборки APK!
- **10 облачных тем в «Хабе оформления» (`ThemeHub`):**
  - *Токио Кибердождь*, *Сумерки Сакуры*, *Северное Сияние*, *Солнечная Вспышка AMOLED*, *Синтвейв 1984*, *Изумрудная Матрица*, *Океанская Бездна*, *Розовое Золото*, *Арктический Лёд*, *Туманность Ориона* — с живым превью до скачивания, проверкой SHA-256 и установкой в 1 тап.

---

## Что нового в v2.0.7

### Исправление рендеринга на Windows 11 + NVIDIA 144–240Hz G-Sync/VRR
- **Устранено мерцание экрана, отключение монитора на 2–3 сек и артефакты снизу окна:**
  - По умолчанию Skiko переведён на стабильный движок **`SOFTWARE_FAST`** с отключением конфликтующих `Direct3D 9/12` / `OpenGL` DXGI-цепочек (`-Dskiko.renderApi=SOFTWARE_FAST`, `-Dskiko.vsync.enabled=false`, `-Dsun.java2d.d3d=false`, `-Dsun.java2d.noddraw=true`). Это полностью исключает ложные переключения **NVIDIA G-Sync / HDMI VRR / MPO** на высокогерцовых мониторах и снижает расход VRAM (при желании можно переопределить через переменную среды `NEBULA_RENDER_API`).
  - Исправлен `WindowsWindowStyling.applyWindowTheme`: вызовы `DwmSetWindowAttribute` дедуплицированы, перенесены строго на Swing EDT с проверкой `isDisplayable`, убран лишний вызов устаревшего атрибута `19` на Windows 11.
  - Лёгкий `settings.json` предзагружается синхронно до показа первого кадра окна (0 вспышек смены темы при запуске), а мутации состояния в `DesktopAppState` объединены в атомарный `Snapshot.withMutableSnapshot`.
  - В `DesktopTray` закеширован `BitmapPainter`, чтобы системный трей не перерисовывал иконку на каждой рекомпозиции, а `SingleInstanceGuard` и `GlobalHotkeyManager` переведены на `SwingUtilities.invokeLater`.

---

## Что нового в v2.0.6

### Обновление ядра `sing-box` до `v1.14.10` и отказ от deprecated-схемы
- **Ядро `sing-box v1.14.10` на Android и Windows:**
  - Обновлён `desktop/resources/windows-x64/sing-box.exe` до официального релиза `v1.14.10` (обновлён эталонный SHA-256 в `SingBoxBinaryVerifier`).
  - Пересобран Android `libbox.aar` напрямую из `SagerNet/sing-box v1.14.10` (`-s -w -trimpath`, `arm64-v8a`, `armeabi-v7a`, `x86_64`) — размер ядра снизился со **119 МБ до 65 МБ**, а Android APK стали заметно легче.
- **Чистый генератор конфигов `SingBoxConfigBuilder` без deprecated-полей:**
  - Полностью удалён устаревший outbound `type: "block"`; правила блокировки (`RuleAction.BLOCK`) теперь используют современное действие маршрутизации `"action": "reject"`.
  - Автоматические тесты прогоняют сгенерированные конфиги через реальный `sing-box v1.14.10 check` и гарантируют **0 ошибок и 0 предупреждений `deprecated`**.

### Улучшенный конвертер Xray / v2rayN / Happ / Hiddify подписок
- **VLESS `flow=xtls-rprx-vision-udp443` → `xtls-rprx-vision`:** автоматическая нормализация Xray-специфичных значений `flow` (раньше `sing-box` отклонял такие узлы).
- **Транспорт HTTP / H2 / TCP+HTTP-обфускация (`TransportType.HTTP`):** полноценная поддержка Xray `type=http`, `type=h2` и `type=tcp&headerType=http` в `LinkParser`, `XrayJsonParser`, `SingBoxJsonParser` и `SingBoxConfigBuilder`.
- **Shadowsocks SIP002 (`?plugin=...`):** исправлен баг сброса нестандартного порта на `8388` при наличии query-параметров (`?plugin=obfs-local...`) или завершающего `/`.
- **Hysteria 2:** добавлена поддержка port hopping (`mport` → `server_ports`), `pinSHA256`, корректная обработка `obfs=none` и валидация `host:port`.
- **TUIC v5:** добавлена поддержка `congestion_control` (`bbr`/`cubic`/`new_reno`), `udp_relay_mode` (`native`/`quic`), `reduce_rtt` (`zero_rtt_handshake`) и `disable_sni`.
- **Xray JSON-массивы и заголовки подписок:** `SubscriptionDecoder` теперь распознаёт JSON-массивы конфигов (`[{"remarks": "...", "outbounds": [...]}]`), сохраняет реальные имена серверов из `remarks` вместо одинакового `"proxy"`, декодирует `profile-title: base64:...` (Marzban / Remnawave / Hiddify / Happ) и поддерживает `# subscription-userinfo:` в теле подписки.

---

## Что нового в v2.0.5

### Автоматические обновления (Android и Windows)
- **Аккуратная верхняя плашка при запуске:** при выходе нового релиза на GitHub сверху появляется ненавязчивая плашка с версией и кнопкой **«Обновить»** (можно свернуть до следующего релиза).
- **Ручная проверка в Настройках:** кнопка **«Проверить обновления»** в `Настройки → О приложении` (Android) и `Настройки → Бэкап и о программе → О Nebula Desktop` (Windows).
- **Умный подбор и безопасность:**
  - На **Android** автоматически скачивается APK строго под архитектуру устройства (`arm64-v8a`, `armeabi-v7a`, `x86_64` или `universal`), проверяется по **SHA-256** (`SHA256SUMS`) и открывается системный установщик.
  - На **Windows** автоматически определяется тип установки (**Установщик Setup `.exe`** или **Портативная версия `.zip`**), проверяется SHA-256 и запускается плавное обновление с автоперезапуском клиента.
  - Загрузка выполняется строго по HTTPS с проверенных доменов GitHub без сторонних серверов.

### Оптимизация батареи и 120Hz дисплеев (Android)
- **Минимальное энергопотребление в фоне:** частота IPC-обновлений постоянного уведомления снижена до 10 с (20 с в режиме энергосбережения), убраны паразитные пробуждения от `< 2 КБ/с` keepalive-трафика, полностью остановлены обновления UI-потока статистики при свёрнутом приложении, а таймер переведён на системный `Chronometer`.
- **Мгновенная пауза рендера:** переключение анимаций строго на `Lifecycle.State.RESUMED` гарантирует 0% нагрузки на GPU/CPU при сворачивании или выключении экрана.
- **Адаптивный фрейм-пейсинг для 120Hz OLED:** плавный расчёт `dt` с адаптивной частотой кадров (30 FPS в покое / 45 FPS при подключении / 60 FPS в фазе коннекта и пульса) снижает нагрузку на GPU в 3–4 раза без потери визуальной плавности.

---

## Что нового в v2.0.4 (и v2.0.1–v2.0.3)

### Android (`v2.0.4`)
- **Живой движок анимаций (Live Motion Engine, 60/120 FPS):**
  - Исправлено принудительное отключение анимаций на смартфонах **Samsung (One UI / Android 16–17)** при активном адаптивном энергосбережении или смене фокуса окна.
  - **9 живых процедурных фонов** с плавным зацикленным движением и реакцией на статус VPN (`Отключено → Подключение → Подключено`): **Потоки** со светящимися частицами, **Шёлк**, **Меш** со звёздной пылью, **Градиент** с восходящими боке-огнями, **Сияние** с расходящимися кольцами, **Космос** с параллаксом и метеорами, **3D-лепестки Сакуры**, **Снег** и **Матрица**.
  - **Живая орбитальная кнопка (`OrbitControl`)**: вращающиеся эллиптические орбиты со светящимися спутниками и шлейфами, мерцающее звёздное поле и двойная световая волна при подключении.
- **Студия «Кнопки и стикеры» (`ButtonStudio`):**
  - Встроенные UI-стили (**Классика**, **Стекло**, **Минимализм**, **Аура**, **Монолит**), **механические/физические кнопки** (**Тумблер**, **Рычаг**, **настоящий 3D-вращающийся Кристалл** с динамическим освещением граней и 3D-орбитой) и персонажи (**Кот**, **Робот**).
  - Импорт собственных кнопок из **PNG / WEBP / GIF / Lottie / TGS** (включая стикеры Telegram и ZIP-паки с 3 слотами под `Выкл`, `Подкл.`, `Вкл`).
- **Хаб «Оформление и темы» (`ThemeHub`) и вкладка «Интерфейс»:**
  - Применение встроенных тем в **1 тап** без потери параметров пресета + отдельная кнопка редактирования в Конструкторе.
  - Интерактивный **split-сравнитель «День / Ночь»** с перетягиванием пальцем, расписание автосмены темы, плотность списка серверов, смена иконки приложения (6 вариантов), аппаратный GIF-декодер (API 28+) и **нулевой дисковый I/O на главном потоке**.
- **Улучшенное раздельное туннелирование (Приложения):**
  - Компактная верхняя панель без лишней высоты; кнопки **Массовый ввод пакетов** и **Копировать список** всегда на виду.
  - Умный парсер `PackageNameParser` понимает форматы из **v2rayNG, Hiddify, FlClash, NekoBox, JSON, YAML**, префиксы `package:`/`app:` и **маски** (`ru.yandex.*`, `ru.yande*`, `ru.tinkoff.`) с автоподбором всех установленных приложений, режимами **Добавить / Заменить** и автопереключением в режим обхода приложений.
- **5 языков с автопроверкой полноты (`StringsParityTest`):** Русский, English, Українська, 简体中文, Deutsch — включая все новые экраны оформления, студии кнопок и импорта приложений.

### Windows Desktop (`v2.0.1` – `v2.0.3`)
- **Полный аудит сетевой безопасности (`WindowsNetworkGuard` + нативный `guard.cpp`):**
  - Надёжная защита от обрыва интернета в Windows при аварийном закрытии клиента или падении `sing-box.exe`: автоматический откат системного прокси WinINET, маршрутов TUN и DNS.
  - Добавлен автономный скрипт экстренного восстановления сети [`packaging/windows/Repair-Internet.bat`](packaging/windows/Repair-Internet.bat).
- **Интерфейс и подписки:**
  - Сворачиваемые **группы подписок** с обновлением, пингом, редактированием и удалением группы; поддержка `happ://`, `v2rayng://`, `clash://`, `sub://`.
  - Исправлен контраст шрифтов в тёмной и AMOLED темах, системный трей Win32 (`TrayTextSanitizer`, без `□□□□`), плавающий **Mini-Mode HUD**, глобальные горячие клавиши (`Ctrl+Shift+V`, `Ctrl+Shift+N`), раздача по LAN и зашифрованные бэкапы `.nebulabackup`.

---

## Основные возможности

### Сетевое ядро и протоколы (`sing-box` v1.14.10)
- **Протоколы:** **VLESS** (XTLS-Reality, XTLS-Vision, uTLS), **VMess**, **Trojan**, **Shadowsocks** (AEAD / 2022), **Hysteria 2** (с обфускацией Salamander и лимитами полосы), **TUIC v5**, **WireGuard** (через `endpoints` sing-box v1.14), **SOCKS5**, **HTTP/HTTPS**, Direct и Block.
- **Транспорты и TLS:** TCP, WebSocket (включая кастомный `Host`), gRPC, HTTPUpgrade, XHTTP, настраиваемая TLS-фрагментация и режимы автовыбора (`Single` / `URL-Test` / `Fallback`).
- **Android:** официальный gomobile `libbox.aar`, `VpnService.Builder`, поддержка Always-On VPN, постоянное уведомление со скоростью, плитка быстрых настроек (`VpnTileService`) и **виджет на рабочий стол** (`NebulaVpnWidgetProvider`).
- **Windows:** встроенный `sing-box.exe` (проверяется по SHA-256 через `SingBoxBinaryVerifier`), драйвер ядра `wintun.dll` для режима TUN, непривилегированный системный прокси WinINET и нативный `WindowsNetworkGuard`.

### Подписки, маршрутизация и приватность
- **Подписки:** Base64, sing-box JSON, Xray/V2Ray JSON, SIP008 Shadowsocks JSON, Clash/Mihomo YAML, диплинки `happ://`, `v2rayng://`, `clash://`, `sub://`, офлайн QR-сканер и фоновое автообновление.
- **Маршрутизация:** приоритетный список правил, `SmartRuleParser`, детектор конфликтов (`RuleConflictDetector`), симулятор трассировки, пресеты `SagerNet/sing-geosite` и `sing-geoip`, раздельное туннелирование по приложениям (Android) и процессам (Windows).
- **Диагностика и безопасность:** Доктор подключения, живой Clash API (`/connections`, `/traffic`), защита от SSRF (`HttpFetchGuard`), шифрование секретов через **Android Keystore (AES-GCM)** и **Windows DPAPI**, `FLAG_SECURE`, биометрическая блокировка, Panic Wipe и **0 телеметрии**.

---

## Архитектура проекта

```
nebula/
 ├── :core                   Общий модуль на чистом Kotlin JVM (Android + Desktop)
 │    ├── model              ProxyProfile, RoutingRule, SubscriptionItem, ThemeConfig (V2)
 │    ├── parser             LinkParser, ClashYamlParser, SingBoxJsonParser, PackageNameParser, HttpFetchGuard
 │    ├── builder            SingBoxConfigBuilder (схема sing-box 1.14.x)
 │    ├── clash              ClashApiClient (Bearer-аутентификация для /connections и /proxies)
 │    ├── proxy              LatencyTester, PingTester, ProxyProfileValidator, NetworkEnvironment
 │    ├── routing            SmartRuleParser, RuleConflictDetector
 │    ├── storage            DesktopStorageRepository, BackupManager, WindowsDpapiCipher
 │    ├── theme              ContrastGuard, ThemeExchange
 │    └── windows            WindowsCoreController, WindowsSystemProxy, WindowsNetworkGuard, WindowsKillSwitch
 │
 ├── :app                    Android-приложение (Jetpack Compose, Material 3, Hilt, Room v3)
 │    ├── core/proxy         LibboxCore (libbox.aar), AndroidNetworkEnvironment
 │    ├── vpn                ProxyVpnService, VpnTileService, NebulaVpnWidgetProvider, TrafficSampling
 │    ├── data               Room сущности/DAO, DatabaseBackupHelper, SecretBox DataStore
 │    └── ui                 Главная (Polaris/Orbit), Серверы, Маршруты, Инструменты, ThemeHub, ButtonStudio
 │
 ├── :desktop                Клиент Windows Desktop (Compose Multiplatform + Skiko + JNA)
 │    ├── native             Нативный сторожевой модуль guard.cpp
 │    ├── state              DesktopAppState, группы подписок и автовыбор
 │    ├── tray               DesktopSystemTray, TrayTextSanitizer
 │    └── ui                 Главная (2 колонки и Mini-Mode), Серверы, Маршруты, Инструменты, Настройки
 │
 └── packaging/windows/      Скрипт установщика Inno Setup и Repair-Internet.bat
```

---

## Сборка из исходников

### Требования
- **JDK 17** (например, Eclipse Temurin 17).
- **Android SDK** (API 35, Build Tools `35.0.1`, NDK `27.0.12077973`) для модуля `:app`.
- **Inno Setup 6** (опционально, для сборки `Nebula-Setup-*.exe` по `packaging/windows/nebula_installer.iss`).

### Запуск всех модульных тестов (`:core`, `:desktop`, `:app`)
```powershell
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-17"
.\gradlew.bat :core:test :desktop:test :app:testDebugUnitTest :app:lintDebug
```

### Сборка Android Release APK
```powershell
.\gradlew.bat :app:assembleRelease
```
Готовые APK сохраняются в `app/build/outputs/apk/release/` (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `universal`).

### Сборка Windows Desktop
```powershell
.\gradlew.bat :desktop:run
.\gradlew.bat :desktop:createReleaseDistributable
```

#### Примечание о Windows SmartScreen и антивирусах
Установщики не имеют платной цифровой подписи Authenticode, поэтому при первом запуске Windows Defender SmartScreen может показать предупреждение *«Неизвестный издатель»* — нажмите **Подробнее → Выполнить в любом случае**. Подлинность всех файлов можно проверить по SHA-256 из `SHA256SUMS-v2.0.4.txt`.

---

## Документация

- [CHANGELOG.md](CHANGELOG.md) — полная история изменений по версиям.
- [RELEASE_NOTES_v2.0.4.md](RELEASE_NOTES_v2.0.4.md) — подробное описание релиза v2.0.4.
- [docs/DESKTOP_AUDIT_AND_FIX_REPORT.md](docs/DESKTOP_AUDIT_AND_FIX_REPORT.md) — отчёт об аудите сетевой безопасности Windows-клиента.
- [SECURITY.md](SECURITY.md) — модель безопасности и меры защиты данных.
- [docs/DESIGN_SYSTEM.md](docs/DESIGN_SYSTEM.md) — дизайн-токены Material 3, контраст WCAG AA, типографика и анимации.

---

## Лицензия

Nebula распространяется под лицензией **GNU General Public License v3.0 (GPL-3.0)** в связи с использованием [sing-box](https://github.com/SagerNet/sing-box) / `libbox`.  
Подробности — в файлах [LICENSE](LICENSE) и [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
