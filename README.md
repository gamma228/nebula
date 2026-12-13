# Nebula v2.0.0 — Кроссплатформенный прокси- и VPN-клиент (Android и Windows)

**Nebula** — открытый, быстрый и ориентированный на приватность прокси- и VPN-клиент для **Android** и **Windows**, написанный полностью на **Kotlin** с использованием **Jetpack Compose**, **Compose Multiplatform** и официального ядра [sing-box](https://github.com/SagerNet/sing-box) (`libbox` v1.14.4).

Nebula v2.0.0 создавалась с упором на стабильность, защиту от утечек и полный контроль над интерфейсом и трафиком: масштабный **редизайн Android-приложения на Material 3**, обновлённый **клиент для Windows Desktop v2.0.0** с **группами подписок**, **Theme Engine V2**, продвинутой маршрутизацией и **нулевой телеметрией**.

---

## Скачать (`v2.0.0`)

Готовые установочные пакеты и APK доступны на странице [GitHub Releases (`v2.0.0`)](https://github.com/gamma228/nebula/releases/tag/v2.0.0):

### Android (8.0+ / API 26–35)
| Файл | Архитектура / Назначение | Примечание |
|---|---|---|
| `app-arm64-v8a-release.apk` | 64-bit ARM (`arm64-v8a`) | **Рекомендуется** для большинства современных смартфонов и планшетов |
| `app-armeabi-v7a-release.apk` | 32-bit ARM (`armeabi-v7a`) | Для старых 32-разрядных ARM-устройств |
| `app-x86_64-release.apk` | 64-bit x86 (`x86_64`) | Для эмуляторов Android и устройств x86_64 |
| `app-universal-release.apk` | Универсальный APK | Все архитектуры в одном файле |

### Windows (Windows 10 1809+ / 11 x64)
| Файл | Тип | Примечание |
|---|---|---|
| `Nebula-Setup-2.0.0.exe` | Установщик Inno Setup | **Рекомендуется** для обычной установки (включает JRE, `sing-box.exe` и `wintun.dll`) |
| `Nebula-Portable-2.0.0.zip` | Портативный ZIP-архив | Распакуйте в любую папку и запускайте `Nebula.exe` без установки |
| `Nebula-2.0.0.msi` | Пакет Windows MSI | Стандартный MSI-установщик Windows |
| `Nebula-2.0.0.exe` | Автономный EXE-установщик | Альтернативный одиночный установщик |

### Проверка контрольных сумм (`SHA256SUMS-v2.0.0.txt`)
```powershell
# PowerShell (Windows)
Get-FileHash .\Nebula-Setup-2.0.0.exe -Algorithm SHA256
```
```bash
# Linux / macOS / Git Bash
sha256sum -c SHA256SUMS-v2.0.0.txt
```

---

## Что нового в v2.0.0

- **Полный редизайн Android-приложения (Material 3):** три фирменных визуальных направления (**Aurora Glass**, **Clean Mono**, **Soft Material**), единая 4 dp дизайн-система (`DESIGN_SYSTEM.md`), анимированный SplashScreen (Android 12+), Edge-to-Edge вёрстка, жест Predictive Back и адаптивный двухпанельный интерфейс с `NavigationRail` для планшетов и складных экранов.
- **Theme Engine V2 и пакеты `.nebulatheme`:** палитра HSV/HEX, автогенерация тональных цветов, автоматический **WCAG AA Contrast Guard** (4.5:1 для текста / 3.0:1 для элементов управления), 15+ встроенных пресетов, кастомные обои с адаптивной подложкой и Lite-режимом, встроенные вариативные шрифты (`Inter` и `JetBrains Mono` с полной поддержкой кириллицы) + импорт пользовательских `.ttf`/`.otf`, настройка главной кнопки и модулей Home, выбор порядка вкладок, 10-секундное подтверждение рискованных настроек и защита от циклов сбоя.
- **Полное удаление Tor из Android-клиента:** вся архитектура Android сосредоточена на едином быстром ядре **sing-box v1.14.4** (`libbox.aar`) с неразрушающей миграцией базы Room v2 → v3 (`migration_backups/`) и без лишних зависимостей.
- **Крупное обновление Windows Desktop v2.0.0:**
  - **Темы Dark, AMOLED и Light** с проверкой контраста WCAG AA и обновлёнными 4 вкладками настроек.
  - **Сворачиваемые группы подписок:** серверы распределяются по группам подписок (например, несколько разных провайдеров отдельно), с кнопками **Обновить подписку**, **Пинг группы**, **Редактировать имя/URL**, **Удалить группу**, автоматической миграцией старых серверов и поддержкой ссылок `happ://`, `v2rayng://`, `clash://`, `sub://`.
  - **Исправление системного трея (`TrayTextSanitizer`):** корректное отображение названий серверов в нативном меню Win32 без «квадратиков» (`□□□□`) вместо эмодзи и флагов.
  - **Функции для ПК:** двухколоночный экран «Главная» с проверкой текущего Exit IP и HTTP 204, таймер аптайма, автовыбор самого быстрого узла, **плавающий мини-виджет (Mini-Mode HUD)**, **глобальные горячие клавиши** (`Ctrl+Shift+V` подключить/отключить, `Ctrl+Shift+N` следующий быстрый сервер), **раздача по LAN** с шифрованием пароля через Windows DPAPI и зашифрованные бэкапы `.nebulabackup`.
- **Надёжность туннеля и аудит безопасности:**
  - Сериализованная очередь команд в `ProxyVpnService` и исправление утечки файловых дескрипторов `/dev/tun` (`ZERO_TUN_FDS_LEAKED`).
  - Честный пинг в обход активного VPN через физический сетевой интерфейс (`TCP` и `HTTP GET` с защитой от FakeIP и loopback).
  - Защита от SSRF при загрузке подписок (`HttpFetchGuard`), защита парсера YAML от alias-бомб, шифрование чувствительных ключей/паролей в Android Keystore (AES-GCM) и Windows DPAPI, а также мгновенная горячая перезагрузка туннеля при изменении настроек.

---

## Основные возможности

### Сетевое ядро и протоколы (`sing-box` v1.14.4)
- **Протоколы:** **VLESS** (XTLS-Reality, XTLS-Vision, uTLS), **VMess**, **Trojan**, **Shadowsocks** (AEAD / 2022), **Hysteria 2** (с обфускацией Salamander и лимитами полосы), **TUIC v5**, **WireGuard** (через `endpoints` sing-box v1.14), **SOCKS5**, **HTTP/HTTPS**, Direct и Block.
- **Транспорты и TLS:** TCP, WebSocket (включая кастомный `Host`), gRPC, HTTPUpgrade, XHTTP, настраиваемая TLS-фрагментация и режимы автовыбора (`Single` / `URL-Test` / `Fallback`).
- **Android:** официальный gomobile `libbox.aar`, `VpnService.Builder`, поддержка Always-On VPN, постоянное уведомление со скоростью, плитка быстрых настроек (`VpnTileService`) и **виджет на рабочий стол** (`NebulaVpnWidgetProvider`).
- **Windows:** встроенный `sing-box.exe` (проверяется по SHA-256 через `SingBoxBinaryVerifier`), драйвер ядра `wintun.dll` для режима TUN и непривилегированный режим системного прокси WinINET с восстановлением реестра при сбое (`system_proxy_state.json`).

### Подписки, импорт и группировка
- **Ссылки и диплинки:** `vless://`, `vmess://`, `trojan://`, `ss://`, `hy2://` / `hysteria2://`, `tuic://`, `wireguard://`, `wg://`, `socks5://`, а также форматы подписок `happ://`, `v2rayng://`, `clash://` и `sub://`.
- **Конфигурации:** Base64-подписки, sing-box JSON, Xray/V2Ray JSON, SIP008 Shadowsocks JSON и Clash/Mihomo YAML.
- **Android:** офлайн QR-сканер (CameraX + ZXing), вставка из буфера обмена, импорт `.json`/`.yaml`/`.txt` файлов, фоновое автообновление через `WorkManager` (`SubscriptionSyncWorker`).
- **Windows:** группировка по подпискам со сворачиваемыми заголовками, поиском, цветовой индикацией пинга и действиями над каждой группой.

### Маршрутизация, DNS и раздельное туннелирование
- **Умный движок правил:** приоритетный список правил, `SmartRuleParser` (автораспознавание доменов, суффиксов, IPv4 CIDR и имён процессов), поиск конфликтов (`RuleConflictDetector`) и симулятор трассировки маршрута.
- **GeoSite / GeoIP:** встроенные пресеты `SagerNet/sing-geosite` и `SagerNet/sing-geoip` в один клик, а также правила обхода блокировок (`Россия напрямую`, `AdBlock`, блокировка `QUIC UDP 443`, подсети Telegram DC).
- **Раздельное туннелирование:** по приложениям (Глобально / Обход / Проксировать) на Android; по имени и пути процесса (`process_name` / `process_path`) с выбором запущенных процессов на Windows.
- **Защита от утечек DNS:** перехват DNS на порту 53, удалённый DoH через прокси (`dns-remote`), стратегии `ipv4_only` / `prefer_ipv4` / `prefer_ipv6` / `ipv6_only` и локальный `dns-direct`.

### Диагностика, мониторинг и приватность
- **Доктор подключения:** пошаговая проверка (целостность ядра, валидность конфига, локальный DNS, шлюз, рукопожатие с сервером, TUN-интерфейс, проверка Telegram/YouTube и Cloudflare 204) + экспорт обезличенного диагностического отчёта.
- **Активные подключения и логи:** просмотр и закрытие живых соединений через авторизованный Clash API (`/connections`, `/traffic`) и кольцевой буфер логов.
- **Ноль слежки:** без аналитики, телеметрии, рекламы и зависимостей Google Play Services.
- **Локальное шифрование:** Android Keystore AES-GCM (`SecretBox`), `FLAG_SECURE`, биометрическая блокировка, кнопка экстренной очистки (Panic Wipe), запрет незашифрованного HTTP по умолчанию и минификация R8; на Windows — шифрование через DPAPI (`%APPDATA%\Nebula\`), ограниченные ACL-права временного конфига и зашифрованный бэкап `.nebulabackup`.
- **5 языков:** **Русский** (`ru`), **Английский** (`en`), **Украинский** (`uk`), **Китайский упрощённый** (`zh-CN`) и **Немецкий** (`de`) с автопроверкой полноты переводов.

---

## Архитектура проекта

```
nebula/
 ├── :core                   Общий модуль на чистом Kotlin JVM (Android + Desktop)
 │    ├── model              ProxyProfile, RoutingRule, SubscriptionItem, ConnectionState
 │    ├── parser             LinkParser, ClashYamlParser, SingBoxJsonParser, HttpFetchGuard
 │    ├── builder            SingBoxConfigBuilder (схема sing-box 1.14.x)
 │    ├── clash              ClashApiClient (аутентификация Bearer для /connections и /proxies)
 │    ├── proxy              LatencyTester, PingTester, ProxyProfileValidator, NetworkEnvironment
 │    ├── routing            SmartRuleParser, RuleConflictDetector
 │    ├── storage            DesktopStorageRepository, BackupManager
 │    ├── theme              ThemeConfig (V2), ContrastGuard, ThemePackageEngine
 │    └── windows            WindowsCoreController, WindowsSystemProxy, SingBoxBinaryVerifier
 │
 ├── :app                    Android-приложение (Jetpack Compose, Material 3, Hilt, Room v3)
 │    ├── core/proxy         LibboxCore (libbox.aar), AndroidNetworkEnvironment
 │    ├── vpn                ProxyVpnService, VpnTileService, NebulaVpnWidgetProvider, Workers
 │    ├── data               Room сущности/DAO, DatabaseBackupHelper, SecretBox DataStore
 │    └── ui                 Главная, Серверы, Маршруты, Инструменты/Доктор, Оформление, Настройки
 │
 ├── :desktop                Клиент Windows Desktop (Compose Multiplatform + Skiko + JNA)
 │    ├── state              DesktopAppState, управление группами подписок и автовыбором
 │    ├── tray               DesktopSystemTray, TrayTextSanitizer
 │    ├── hotkey             WindowsGlobalHotkeys (Ctrl+Shift+V / Ctrl+Shift+N)
 │    └── ui                 Главная (2 колонки и мини-режим), Серверы, Маршруты, Инструменты, Настройки
 │
 └── packaging/windows/      Скрипт установщика Inno Setup и графика инсталлятора
```

---

## Сборка из исходников

### Требования
- **JDK 17** (например, Eclipse Temurin 17).
- **Android SDK** (API 35, Build Tools `35.0.0`, NDK `28.0.13004108`) для модуля `:app`.
- **Inno Setup 6** (опционально, для сборки `Nebula-Setup-2.0.0.exe` по `packaging/windows/nebula_installer.iss`).

Для сборки Android создайте `local.properties` в корне проекта:
```properties
sdk.dir=C:/Users/<User>/AppData/Local/Android/Sdk
ndk.dir=C:/Users/<User>/AppData/Local/Android/Sdk/ndk/28.0.13004108
```

### Запуск всех модульных тестов (`:core`, `:desktop`, `:app`)
```powershell
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-17"
.\gradlew.bat :core:test :desktop:test :app:testDebugUnitTest
```

### Сборка Android APK
```powershell
# Debug APK
.\gradlew.bat :app:assembleDebug

# Подписанные Release APK (ключи задаются в local.properties или переменных среды)
.\gradlew.bat :app:assembleRelease
```
Готовые APK сохраняются в `app/build/outputs/apk/release/` (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `universal`).

### Запуск и сборка Windows Desktop
```powershell
# Прямой запуск ПК-версии
.\gradlew.bat :desktop:run

# Сборка EXE / MSI / Portable
.\gradlew.bat :desktop:packageReleaseExe
.\gradlew.bat :desktop:packageReleaseMsi
.\gradlew.bat :desktop:createReleaseDistributable
```

#### Примечание о Windows SmartScreen и антивирусах
Установщики не имеют платной цифровой подписи Authenticode, поэтому при первом запуске Windows Defender SmartScreen может показать предупреждение *«Неизвестный издатель»* — нажмите **Подробнее → Выполнить в любом случае**. Эвристические модули антивирусов также могут проверять `sing-box.exe` и `wintun.dll`; проверить подлинность файлов можно по хэшам из `SHA256SUMS-v2.0.0.txt` и `SingBoxBinaryVerifier.kt`.

---

## Документация и проверка качества

- [CHANGELOG.md](CHANGELOG.md) — история версий и список изменений v2.0.0.
- [PROGRESS.md](PROGRESS.md) — подробный журнал этапов разработки и аудита.
- [VERIFICATION.md](VERIFICATION.md) — реальные результаты тестов, проверок на эмуляторе и подписей APK.
- [SECURITY.md](SECURITY.md) — модель безопасности и меры защиты данных.
- [docs/DESIGN_SYSTEM.md](docs/DESIGN_SYSTEM.md) — дизайн-токены Material 3, контраст WCAG AA, типографика и анимации.

---

## Лицензия

Nebula распространяется под лицензией **GNU General Public License v3.0 (GPL-3.0)** в связи с использованием [sing-box](https://github.com/SagerNet/sing-box) / `libbox`.  
Подробности приведены в файлах [LICENSE](LICENSE) и [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) (включая лицензии SIL OFL-1.1 на встроенные шрифты).
