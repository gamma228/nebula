# Аудит Windows Desktop клиента Nebula (v2.0.0 -> v2.0.1)

## 1. Почему клиент v2.0.0 «убил» интернет на Windows (подтверждённые первопричины)

В результате полного аудита модулей `:core/windows`, `:core/builder`, `:core/storage` и `:desktop` выявлено **6 критических причин**, способных полностью и перманентно (даже после перезагрузки Windows) отключить интернет на ПК:

### P0-1. Жёсткое убийство `sing-box.exe` вместо корректного завершения (`WindowsCoreController.kt`)
- **Причина:** В Java на Windows метод `Process.destroy()` вызывает Win32 `TerminateProcess()` (мгновенный `SIGKILL`), а **не** мягкий сигнал завершения.
- **Последствия:** В режиме **TUN** (`auto_route: true` / `strict_route: true`) ядро `sing-box.exe` модифицирует системную таблицу **Windows NRPT** (`HKLM\SYSTEM\CurrentControlSet\Services\Dnscache\Parameters\DnsPolicyConfig`), маршруты и DNS-серверы адаптеров. При мгновенном убийстве `sing-box` не выполняет обработчик `Close()` и **оставляет правила NRPT в реестре `HKLM` навсегда** — они переживают закрытие программы, удаление и перезагрузку Windows, направляя весь системный DNS в несуществующий Wintun (`172.19.0.1`).
- **Исправление:** Создан [`WindowsNetworkGuard.kt`](../core/src/main/kotlin/app/nebula/vpn/core/windows/WindowsNetworkGuard.kt) с `gracefulStopProcess()` — сначала отправляется корректное консольное прерывание (`CTRL_BREAK_EVENT` / изолированный `AttachConsole` + `CTRL_C_EVENT`, не затрагивающий JVM Nebula), ожидание чистого завершения до 4 секунд, и только при зависании — принудительное завершение. После остановки дополнительно очищаются зависшие NRPT-правила, маршруты `172.19.0.0` и системный DNS-кэш (`ipconfig /flushdns`).

### P0-2. Ловушка системного прокси WinINET (`WindowsSystemProxy.kt` + `WindowsCoreController.kt`)
- **Причина 1:** Системный прокси `127.0.0.1:2080` включался **до** запуска `sing-box.exe`, а в блоке `catch` при ошибке старта не откатывался.
- **Причина 2:** Если после аварийного завершения `ProxyEnable=1` + `ProxyServer=127.0.0.1:2080` остался в реестре без файла `system_proxy_state.json`, следующий запуск сохранял `127.0.0.1:2080` как «исходные настройки пользователя», и каждое нажатие **Отключить** восстанавливало мёртвый прокси `127.0.0.1:2080` обратно!
- **Исправление:**
  - `WindowsSystemProxy.sanitizeBackup()` **никогда** не сохраняет `127.0.0.1` / `localhost` в качестве исходного прокси.
  - `forceResetAllNebulaProxyState()` сбрасывает любой loopback-прокси (и `AutoConfigURL` на localhost) даже при отсутствии файла бэкапа.
  - `WindowsCoreController.start()` сначала запускает `sing-box.exe`, ждёт реального открытия TCP-порта `127.0.0.1:<port>` и **только потом** включает системный прокси; при любой ошибке или падении процесса прокси сбрасывается гарантированно.

### P0-3. FakeDNS (`198.18.0.0/15`) по умолчанию на Windows и рекурсия DNS в TUN (`SingBoxConfigBuilder.kt`, `DesktopStorageRepository.kt`)
- **Причина:** На Windows `fakeDnsEnabled = true` загрязнял системный кэш `Dnscache` адресами `198.18.0.x` (которые не работают после отключения VPN до `ipconfig /flushdns`), вешал `dns-fakeip` даже на HTTP-прокси `mixed-in`, а `default_domain_resolver = "dns-local"` в режиме Windows TUN мог зацикливаться на Wintun. Кроме того, на Windows попадали Android-правила `package_name` (`exemptWearableQuic = true`).
- **Исправление:**
  - В схеме настроек `schemaVersion = 4` `fakeDnsEnabled` по умолчанию выключен (`false`) с автоматической безопасной миграцией старых настроек v3.
  - `dns-fakeip` привязывается строго к `tun-in` (никогда к `mixed-in`).
  - В Windows TUN `default_domain_resolver` и `domain_resolver` узлов используют прямой `dns-direct-google` поверх физического интерфейса (`auto_detect_interface: true`), а `exemptWearableQuic = false`.

### P0-4. Отсутствие проверки прав Администратора перед TUN-режимом
- **Причина:** Запуск TUN без прав Администратора приводил к падению `sing-box.exe` с невнятной ошибкой и гонкой состояния.
- **Исправление:** Добавлена проверка `WindowsNetworkGuard.isProcessElevated()` до старта ядра и наглядный бейдж статуса прав в интерфейсе (Home и Settings).

### P0-5. Гонки потоков, «залипающие» профили и фиктивные настройки
- **Исправление:**
  - Добавлен `Mutex` в `WindowsCoreController` и `DesktopAppState.connect()/disconnect()` — быстрые клики больше не порождают два конкурирующих `sing-box.exe`.
  - `WindowsCoreController.clashApiPort` синхронизируется с настройками пользователя (ранее был захардкожен `9090`).
  - В `DesktopStorageRepository` добавлен `replaceAllProfiles()` — очистка ручных серверов и дедупликация теперь реально удаляют записи с диска.
  - Потоки `speedHistoryFlow`, `activeConnectionsFlow` и `logsFlow` переведены на потокобезопасные `StateFlow` (устранена небезопасная мутация `SnapshotStateList` из `Dispatchers.IO`).
  - Удалена неработающая настройка `sniSpoofPreset` в Settings.
  - Проверка Exit IP переведена на HTTPS (`https://ipwho.is/` + `https://api.ipify.org`).

### P0-6. Встроенное аварийное восстановление сети (в UI, трее, меню «Пуск» и деинсталляторе)
- Добавлена кнопка **«Восстановить интернет»** (и запуск от Администратора через UAC) в:
  - **Инструменты → Доктор подключения** (с пошаговым отчётом по WinINET, WinHTTP, NRPT, DNS-кэшу и прямому HTTPS 204);
  - **Настройки → Туннель и Anti-DPI → Защита сети**;
  - **Баннер ошибок на Главной**;
  - **Контекстное меню системного трея**;
  - **Отдельный скрипт `Repair-Internet.bat`** в папке программы и ярлык **«Nebula — Восстановить интернет»** в меню «Пуск»;
  - **Усиленный `[UninstallRun]`** в установщике Inno Setup (сброс прокси + `ipconfig /flushdns`).

---

## 2. Улучшения интерфейса и UX (Desktop v2.0.1)

- **Нативная рамка Windows 11 (DWM):** `WindowsWindowStyling.kt` применяет `DwmSetWindowAttribute` (`DWMWA_USE_IMMERSIVE_DARK_MODE`, `DWMWA_CAPTION_COLOR`, `DWMWA_TEXT_COLOR`, `DWMWA_BORDER_COLOR`) под активную тему (Dark / AMOLED / Light) с сохранением Snap Layouts и теней Windows 11, плюс фирменная иконка щита Nebula вместо стандартной иконки Java.
- **Живой сайдбар (`Sidebar.kt`):** плавный hover-отклик, счётчики серверов / активных правил / живых соединений и компактная скорость `↓ / ↑` в карточке статуса.
- **Плавная анимация и нулевая нагрузка в простое (`HomeScreen.kt`, `DesktopApp.kt`, `TrafficChart.kt`):**
  - Пульсация реактора работает только при активном подключении (`0` фоновых кадров GPU в состоянии «Отключено»).
  - Сглаженные кривые Безье и живая точка на графике трафика `TrafficChart`.
  - Плавный `AnimatedContent` при переключении экранов и hover-эффекты на карточках, чипах, вкладках и переключателях.
  - На карточке активного сервера отображается бейдж группы подписки.
- **Маршрутизация (`RoutingScreen.kt`):** добавлен поиск и фильтр по действию (`Все / Прокси / Напрямую / Блок`), а загрузка списка процессов перенесена на `Dispatchers.IO` без фризов UI.
- **Локализация (5 языков):** полностью локализована `ThemeGalleryDialog` и добавлены все новые строки на RU, EN, UK, ZH, DE с проверкой паритета в `LocalizationCompletenessTest`.
