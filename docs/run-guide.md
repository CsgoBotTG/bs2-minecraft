# Как запустить BS2 Minecraft на Windows

Для плейтеста нужен отдельный новый мир. Сохранения предыдущих тестов оставь отдельно. Команды ниже рассчитаны на PowerShell в корне репозитория. Установи Git, если его ещё нет.

## 1. Проверить версию

```powershell
git status -sb
git fetch origin
git branch -avv
```

Для этой миграции ветка с инструкциями — `codex/cloud-migration-audit`, её игровой код взят из `claude/amazing-ptolemy-1u3qyy` на `13a2e81`. Для следующего плейтеста бери ветку из отчёта Codex. Переключайся с чистой рабочей копией. При своих изменениях сначала сохрани их отдельно.

```powershell
git switch codex/cloud-migration-audit
git pull --ff-only
git log -1 --oneline
```

## 2. Сделать карты для обоих вариантов запуска

Установи Node.js LTS и JDK 25, если их нет. После установки открой новое окно PowerShell и снова перейди в корень проекта.

```powershell
winget install OpenJS.NodeJS.LTS
winget install EclipseAdoptium.Temurin.25.JDK
```

```powershell
node -v
java -version
javac -version
.\tools\setup-maps.bat start
(Get-ChildItem .\out\maps\Map???.vox).Count
Test-Path .\out\maps\Map185.vox
```

Проверяли на Node 24. Скрипт сам вызывает npm и `voxelize-map.mjs`. На чистой папке `start` создаёт 51 карту, включая начало игры. Без `start` команда `.\tools\setup-maps.bat` готовит все 410 карт и требует больше памяти. Проверь, что в выводе нет `FAILED`, даже если в конце есть `Done`. Для карты нужны совместимые `.vox`, JSON, файлы событий и текстуры из одной выгрузки. Отдельный `export-map.mjs` даёт старое представление по клеткам.

После обновления вокселизатора, донора или данных повтори выгрузку и перезапусти клиент. При переходе с полного набора на `start` сначала закрой клиент и переименуй старую `out\maps` в свободное резервное имя. Скрипт не удаляет старые карты, клиент включает в атлас все найденные `.vox`. Серверу и каждому клиенту нужны свои согласованные файлы.

## 3А. Запуск из репозитория

```powershell
cd mod
.\gradlew.bat --version
.\gradlew.bat runClient
```

Проверь JVM 25. В первый запуск Gradle скачивает зависимости. Из `mod\build.gradle` подставляются `gamedata` и `out\maps`. Настройки и логи — в `mod\run\config` и `mod\run\logs`. Путь карт в этом режиме задаёт Gradle, он приоритетнее `mapsDir`. Пустой `gameDir` оставляет путь из Gradle.

## 3Б. Обычный лаунчер

1. Запусти чистую Minecraft Java 26.1.2 до главного меню, закрой. Скачай [установщик NeoForge 26.1.2.130](https://maven.neoforged.net/releases/net/neoforged/neoforge/26.1.2.130/neoforge-26.1.2.130-installer.jar). В PowerShell выполни `java -jar "$env:USERPROFILE\Downloads\neoforge-26.1.2.130-installer.jar"`, выбери Install client.
2. GitHub → Actions → Build → успешный запуск **нужной ветки и коммита** → Artifacts → `bs2mc-jar`. Распакуй zip, положи один `bs2mc-*.jar` в `mods` папки профиля. Обычно это `%APPDATA%\.minecraft\mods`. Локальная альтернатива — `.\gradlew.bat build` в `mod` и JAR из `mod\build\libs`.
3. Один раз открой профиль NeoForge и закрой. В его `config\bs2mc-common.toml` задай абсолютные пути с прямыми слэшами и снова запусти профиль.

```toml
gameDir = "C:/Games/bs2-minecraft/gamedata"
mapsDir = "C:/Games/bs2-minecraft/out/maps"
```

Можно направить `gameDir` на свою совместимую копию игры со звуком и локальными изображениями, `rtpDir` — на установленный RPG Maker VX Ace RTP. Java читает и архив `Game.rgss3a`. Для **генерации** Node требует доступную папку `Data`, даже если bat распознал архив. Для внешней папки с распакованной игрой `.\tools\setup-maps.bat "D:\Games\BS2" start` пишет в `D:\Games\BS2\bs2mc-maps`. В лаунчере укажи этот каталог как `mapsDir`. Не добавляй ресурсы в Git.

## 4. В игре

Создай **новый мир с разрешёнными командами**. Проверь `/bs2 game` и `/bs2 help`. Переключись в `/gamemode adventure`, затем один раз выполни `/bs2 newgame`. Продолжай по [плейтесту](playtest.md). Для возврата к сохранению просто загрузи мир.

**Важно.** Повторный `/bs2 newgame` сбрасывает общие флаги и сумку до попытки переноса и оставляет часть прогресса героя. Не применяй его для выхода из зависания. Команды `/bs2 enter 44` (лес), `/bs2 enter 101` (хаб) — диагностические переходы всей группы в тестовом мире, они обходят сюжетные условия.

| Симптом | Что проверить |
|---|---|
| Не найдена игра или карта | `/bs2 game`, папку `Data`, путь карт и номера файлов. При ошибке сборки смотри первую строку с причиной. |
| Серый камень, пропали двери или текстуры | У клиента есть такой же набор карт, `tiles`, `MapNNN_events.json` и RTP. После исправления перезапусти клиент. |
| Долго грузится или не хватает памяти | Чистый набор `start`, в `bs2mc-client.toml` попробуй `tileDetail = "half"`. По умолчанию `auto` уменьшает картинки при сумме свыше 40 млн пикселей. |
| Нет музыки или анимаций | Проверь пути к собственной игре с Audio и полному RTP. В логе ищи `BS2 audio:`. В репозитории нет основной Audio и листов RTP Animations. |
| Застревание или вылет | Напиши SHA, карту, шаг и результат `/bs2 story`. Приложи релевантные строки `logs\latest.log` или `crash-reports` из папки запуска, убрав личные данные. |
