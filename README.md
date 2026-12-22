# Nebula v2.0.4 — Кроссплатформенный прокси- и VPN-клиент (Android и Windows)

**Nebula** — открытый, быстрый и ориентированный на приватность прокси- и VPN-клиент для **Android** и **Windows**, написанный полностью на **Kotlin** с использованием **Jetpack Compose**, **Compose Multiplatform** и официального ядра [sing-box](https://github.com/SagerNet/sing-box) (`libbox` v1.14.4).

Nebula v2.0.4 объединяет флагманский **редизайн Android-приложения (Polaris / Material 3)** с живыми 60/120 FPS анимациями, **Студией кнопок и стикеров (включая 3D-кристалл)**, **умным импортом обхода приложений**, а также обновлённый **клиент Windows Desktop (v2.0.3)** с нативной защитой сети (`WindowsNetworkGuard` + `Repair-Internet.bat`), **группами подписок** и **нулевой телеметрией**.

---

## Скачать (`v2.0.4` — актуальный релиз)

Готовые установочные пакеты и подписанные APK доступны на странице [GitHub Releases (`v2.0.4`)](https://github.com/gamma228/nebula/releases/tag/v2.0.4):

### Android (8.0+ / API 26–35, включая Android 15–17 и Samsung One UI)
| Файл | Архитектура / Назначение | Примечание |
|---|---|---|
| `Nebula-2.0.4-arm64-v8a.apk` | 64-bit ARM (`arm64-v8a`) | **Рекомендуется** для современных смартфонов (Samsung S25 Ultra, Pixel, Xiaomi и др.) |
| `Nebula-2.0.4-armeabi-v7a.apk` | 32-bit ARM (`armeabi-v7a`) | Для старых 32-разрядных ARM-устройств |
| `Nebula-2.0.4-x86_64.apk` | 64-bit x86 (`x86_64`) | Для эмуляторов Android и устройств x86_64 |
| `Nebula-2.0.4-universal.apk` | Универсальный APK | Все архитектуры в одном файле |

### Windows (Windows 10 1809+ / 11 x64)
| Файл | Тип | Примечание |
|---|---|---|
| `Nebula-Setup-2.0.3.exe` | Установщик Inno Setup | **Рекомендуется** (включает JRE, `sing-box.exe`, `wintun.dll`, `guard` и `Repair-Internet.bat`) |
| `Nebula-Portable-2.0.3.zip` | Портативный ZIP-архив | Распакуйте в любую папку и запускайте `Nebula.exe` без установки |

### Проверка контрольных сумм (`SHA256SUMS-v2.0.4.txt`)
```powershell
# PowerShell (Windows)
Get-FileHash .\Nebula-2.0.4-arm64-v8a.apk -Algorithm SHA256
Get-FileHash .\Nebula-Setup-2.0.3.exe -Algorithm SHA256
```
```bash
# Linux / macOS / Git Bash
sha256sum -c SHA256SUMS-v2.0.4.txt
```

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

### Сетевое ядро и протоколы (`sing-box` v1.14.4)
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
