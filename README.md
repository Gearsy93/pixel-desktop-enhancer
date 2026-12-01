# Pixel Desktop Enhancer 0.1.0

Диагностический LSPosed-модуль для Pixel Launcher 17 (907). Не изменяет аргументы, результаты, флаги, настройки или состояние блокировки. Не содержит сетевого кода, разрешений или Activity. Область действия: только com.google.android.apps.nexuslauncher; дополнительно проверяется имя процесса.

## Сборка

Выложить содержимое каталога в пустой GitHub-репозиторий (ветка main), включая .github. В Actions запустить Build diagnostic APK, скачать artifact, распаковать app-debug.apk. Локально: JDK 17, Gradle 8.9, Android SDK 35, `gradle :app:assembleDebug`. Gradle wrapper не включён. Сборка требует доступа к Google Maven и репозиторию Xposed API. APK подписывается debug-ключом runner; для следующих сборок с другим ключом потребуется удалить предыдущую версию диагностического модуля или настроить постоянный ключ.

## Тестирование

1. Установить APK. В менеджере совместимого LSPosed включить модуль, scope только Pixel Launcher. Перезапустить устройство или Launcher (это может завершить текущую desktop-сессию).
2. Создать рабочую сессию scrcpy с --keep-active. Изменить размер окна, если док не появился.
3. В PowerShell: `adb -s 192.168.0.172:5555 logcat -v time -s PDE:I '*:S'`.
4. Заблокировать телефон, разблокировать, снова заблокировать. Остановить logcat Ctrl+C. Сохранить строки PDE. Не очищать общий logcat.
5. Откат: отключить модуль в LSPosed и перезапустить Launcher/телефон; при необходимости удалить APK через `adb -s 192.168.0.172:5555 uninstall io.github.pixeldesktopenhancer`.

Hook: TaskbarActivityContext.updateSysuiStateFlags(long, boolean); display ID берётся через getDisplayId(). Повторяющиеся значения для одного экземпляра не логируются. В логах только ID, битовая маска и параметр анимации.

Сигнатуры проверены по DEX предоставленного NexusLauncherRelease.apk. APK проекта не собран и не проверен на устройстве; наличие совместимого с Android 17 Xposed runtime необходимо проверить. На этапе 0.1.0 исправления поведения дока нет.
