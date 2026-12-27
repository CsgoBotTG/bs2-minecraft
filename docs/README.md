# BS2 Minecraft

[Другой ПК и Legacy Launcher](play/run-guide.md#установка-через-legacy-launcher) · [Запустить на Windows](play/run-guide.md) · [Пройти плейтест](play/playtest.md) · [Посмотреть очередь задач](plan/ROADMAP.md#возврат-к-задачам) · [Как открыть макет](#макет-интерфейса)

[Откуда продолжать](../PROGRESS.md) · [Съёмка карт и параллельная работа](dev/PARALLEL.md) · [Старт сессии и выборка по ID](dev/CODEX-CLOUD.md#выборка-для-сессии) · [Обход карт](design/ART-DIRECTION.md#обход-локации-с-камерой) · [Сравнение кадров и галерея](dev/CODEX-CLOUD.md#сравнение-ракурсов)

| Раздел | Что внутри |
|---|---|
| [Игра](play/) | [Установка и управление](play/run-guide.md) · [Проверка от пролога до Лютвиджа](play/playtest.md) |
| [Планы](plan/) | [Ближайшие задачи](plan/ROADMAP.md#ближайшие-приоритеты) · [Весь проект](plan/PROJECT-SCOPE.md) · [Улучшения разработки](plan/IMPROVEMENTS.md) |
| [Геймдизайн](design/) | [Мир и карты](design/WORLD-DESIGN.md) · [Графика](design/ART-DIRECTION.md) · [Бой](design/combat-design.md) · [Интерфейс](design/INTERFACE.md) · [Мир-гайд](design/GUIDE-WORLD.md) · [Макет HTML](design/interface.html) · [Решения владельца](../CLAUDE.md#9-решения-по-дизайну-пользователь-09122026) |
| [Разработка](dev/) | [Как вести сессию](dev/DEVELOPMENT.md) · [Сборка и проверки](dev/CODEX-CLOUD.md) · [Устройство мода](dev/ARCHITECTURE.md) · [Производительность](dev/PERFORMANCE.md) |
| [Шесть веток от 27c834b](reports/INTEGRATION-27c834b.md) | Семь отчётов, сюжет и кооп, боссы, гайд, 313 карт, проверка старых миров и общая сборка |
| [Интеграция · 68d9b89](reports/DEV-68d9b89.md) | Четыре ветки, графика глав 10–14 и части DLC1, технический проход D, границы проверок |
| [Технические проверки Codex · 91be4ec](reports/DEV-91be4ec.md) | Башня, свет, экипировка, Дайна, титры и незавершённые проверки |
| [Технические проверки Codex · П6](reports/PLAYTEST-2026-12-20.md) | Спуск вдвоём и после перезапуска, Оксвард, боевые состояния и сравнение ракурсов |
| [Плейтест владельца · П5](reports/PLAYTEST-2026-12-19.md) | Рывки, патрули, канализация. [Разбор повторного плейтеста владельца от пролога до основной концовки](reports/PLAYTEST-2026-12-19.md#повторный-плейтест) |
| [Отчёты](reports/) | [Плейтест 4 от 17 декабря · 34 кадра](reports/PLAYTEST-2026-12-17.md) · Плейтесты [13 декабря](reports/PLAYTEST-2026-12-13.md), [14 декабря](reports/PLAYTEST-2026-12-14.md) и [до Лютвиджа](reports/PLAYTEST-2026-12-14-LUTWIDGE.md) · [Разбор сессии 15 декабря](reports/REVIEW-2026-12-15.md) · [Аудит](reports/AUDIT.md) · [Отличия от оригинала](reports/ORIGINAL_FIDELITY_AUDIT.md) |
| [Оригинал](reference/) | [Справочник](reference/00_INDEX.md) · [Сцены](reference/20_Scene_Reference_Index.md) · [Карты](reference/bs2-atlas/maps.md) · [Атлас](../tools/atlas/README.md). Есть спойлеры |
| [Архив](archive/) | История проверок и прежние передачи. [Текущее состояние](../PROGRESS.md) |

## Макет интерфейса

В PowerShell из корня проекта выполни

```powershell
Start-Process .\docs\design\interface.html
```

В браузере Esc открывает меню героя. В текущей сборке мода для этого используется B. [Все клавиши в игре](play/run-guide.md#управление-в-бою-и-вне-боя).
