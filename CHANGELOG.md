# Nebula Changelog

All notable changes to the Nebula Android & Windows Proxy / VPN client are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

---

## [2.0.0] - 2026-12-13

### Добавлено
- **Полный редизайн Android-приложения (Material 3) и Theme Engine V2**:
  - Три фирменных визуальных направления: **Aurora Glass** (по умолчанию), **Clean Mono** и **Soft Material**, плюс 15+ встроенных пресетов.
  - Версионируемая модель `ThemeConfig` v2 (`kotlinx.serialization`) с экспортом и импортом `.nebulatheme` (опциональное встраивание сжатых обоев, проверка схемы и размера, предпросмотр перед применением).
  - Выбор цвета через HSV/HEX, генерация тональных палитр, избранные/недавние цвета, пипетка по обоям и автоматический **WCAG AA Contrast Guard** (4.5:1 для текста / 3.0:1 для элементов управления).
  - Настройка кнопки подключения, порядка/размера/видимости модулей главного экрана и вкладок навигации, встроенные вариативные шрифты (`Inter`, `JetBrains Mono` SIL OFL-1.1) + импорт локальных `.ttf`/`.otf`, управление анимациями, Lite-режим, 10-секундный откат рискованных настроек и сброс при цикле сбоев запуска.
  - Анимированный SplashScreen (Android 12+), Edge-to-Edge, Predictive Back, `NavigationRail` и двухпанельный режим для планшетов, **виджет на рабочий стол** (`NebulaVpnWidgetProvider`) и обновлённая **плитка быстрых настроек** (`VpnTileService`).
- **Редизайн Windows Desktop v2.0.0 и группы подписок**:
  - Актуализирована версия установщиков до `2.0.0` (`Nebula-Setup-2.0.0.exe`, `Nebula-Portable-2.0.0.zip`, `Nebula-2.0.0.msi`, `Nebula-2.0.0.exe`).
  - Обновлены **Dark**, **AMOLED** и **Light** темы с проверкой контраста WCAG AA, 4-вкладочным разделом настроек и исправлением скроллбаров.
  - Добавлены сворачиваемые **группы подписок** (группировка по подпискам, обновление подписки, пинг группы, редактирование названия/URL, удаление группы, миграция старых серверов и парсинг ссылок `happ://` / `v2rayng://` / `clash://` / `sub://`).
  - Добавлен двухколоночный главный экран с проверкой Exit IP и HTTP 204, таймер сессии, автовыбор быстрейшего узла, **плавающий Mini-Mode HUD**, **глобальные горячие клавиши** (`Ctrl+Shift+V`, `Ctrl+Shift+N`), **раздача по LAN** с DPAPI-шифрованием пароля и зашифрованные бэкапы `.nebulabackup`.
- **Ядро (`sing-box` v1.14.4) и протоколы**:
  - Добавлены **WireGuard** (`endpoints` sing-box v1.14), **SOCKS5**, **HTTP/HTTPS**, обфускация **Hysteria 2 Salamander** и лимиты скорости во всех модулях (`:core`, `:app`, `:desktop`).
  - Добавлены **Auto-Select** (`Single`, `URL-Test`, `Fallback`), TLS-фрагментация, пресеты **GeoSite/GeoIP** (`SagerNet/sing-geosite` / `sing-geoip`) и инспектор **активных подключений** через защищённый Bearer-токеном `ClashApiClient`.
  - Неразрушающая миграция базы Room v2 → v3 (`DatabaseBackupHelper`, резервные копии в `migration_backups/`).
  - Горячая перезагрузка туннеля при изменении DNS, MTU, IPv6, блокировки QUIC, TLS-фрагментации, Auto-Select, LAN и правил маршрутизации.

### Изменено и исправлено
- **Полное удаление Tor из Android-клиента**: удалены движок, экраны и зависимости Tor в `:app` и `:core` в пользу единого оптимизированного ядра `sing-box` v1.14.4.
- **Исправление регрессий VPN и пинга**:
  - Команды `ProxyVpnService` переведены на последовательный `Channel<ServiceCommand>`, устранена утечка файловых дескрипторов `/dev/tun` (`ZERO_TUN_FDS_LEAKED`).
  - Переработан `LatencyTester` / `PingTester`: резолв и сокеты в обход VPN, защита от FakeIP/loopback (`NetworkEnvironment`), точные `TCP` и `HTTP GET` проверки.
- **Исправление системного трея Windows**: добавлен `TrayTextSanitizer`, убирающий неподдерживаемые эмодзи и флаги из нативного Win32 меню вместо `□□□□`.
- **Аудит безопасности и приватности**:
  - Действия виджета изолированы в неэкспортируемом `WidgetActionReceiver`; отладочные диплинки `nebula://set?...` ограничены `BuildConfig.DEBUG`.
  - Release-конфигурация `network_security_config.xml` доверяет только системным сертификатам; сужены пути `file_paths.xml`.
  - Внедрена защита от SSRF и gzip/payload-бомб (`HttpFetchGuard`) при загрузке подписок и лимиты YAML-алиасов в `ClashYamlParser`.
  - Чувствительные поля (`wireGuard`, `obfsPassword`, `realityPublicKey`, `lanSharingPassword`) зашифрованы через Android Keystore (AES-GCM) и Windows DPAPI; усилено редактирование логов диагностики и приватность уведомлений.

### Проверка
- Все модульные тесты (`:core`, `:desktop`, `:app`) пройдены без ошибок, Android Lint (`0` Fatal / `0` Error), собраны подписанные v2 release APK с `baseline.prof` и пройдена E2E-проверка VPN-туннеля на эмуляторе.

---

## [1.2.1] & Earlier Architecture Milestones
- Initial multi-platform release introducing `:core`, `:app` (`libbox.aar` v1.14.4), `:desktop` Windows client, D1–D8 reliability/latency/benchmarking sweeps, Material 3 Routing (`SmartRuleParser`, `RuleConflictDetector`), 5-language parity (`en`, `ru`, `uk`, `zh-CN`, `de`), and baseline soak testing.
