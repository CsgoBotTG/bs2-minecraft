# Работа по теме

[Текущая очередь](../../PROGRESS.md) · [Карта кода](../../docs/dev/ARCHITECTURE.md) · [Параллельная работа и съёмка](../../docs/dev/PARALLEL.md) · [Команды Cloud](../../docs/dev/CODEX-CLOUD.md)

Из корня `bash tools/dev/start-session.sh --fetch --focus dlc3 304 310` проверит базу и наличие файлов карт. Локально достаточно `python3 tools/dev/context.py --focus dlc3`. Без `--focus` увидишь все темы. Примеры ниже для Bash. Пакеты Java указаны относительно [dev/bs2mc](../../mod/src/main/java/dev/bs2mc), тесты — [здесь](../../mod/src/test/java/dev/bs2mc).

## balance

[Контрольная кампания](../../docs/reports/27c834b/tide.md) · `tools/dev/campaign_{run,paths}.py`, `combat/` и `rpg/`.
Проверка сценария без запуска клиента — `python3 tools/dev/campaign_run.py rabbit-hole out/trial --check`. Для прогона убери `--check`, выбери новый каталог. Это начало маршрута. Отделяй автоматический блок от ручного. Запиши класс, уровень, длительность, фляги, входящий урон, очередность атак и доступные ответы. Сравни одиночный бой и группу.

## coop

[Сценарий на троих](../../docs/play/playtest.md#7-кооп-на-копии-мира) · [Сохранения](../../docs/reports/27c834b/core.md) · `map/`, `story/`.
Начни с `(cd mod && ./gradlew test --tests '*PartyStepsTest' --tests '*VictoryRewardCheckpointTest')`. [Pair](PAIR.md) обслуживает только двух клиентов. Для троих нужны три отдельных входа. На копиях проверь падение одного, двух, всех. После переподключения сверь личные души, общие вещи, инициатора и единственную выдачу.

## story

[Контрольные точки](../../docs/reports/27c834b/core.md) · [Финалы A–H](../../docs/reference/15_Endings_and_NG_Plus.md) · `story/`.
`node tools/inspect/scene.mjs map 391 2`. Сверь исполнение команды 354 и возврат в игру. После поражения на 374/e74 проверь пропуск меню подготовки 351 на #389. [Прогон H](../../docs/reports/27c834b/dlc3.md). Для сохранений начни с `ProgressCheckpointTest` и `DoubleEncounterCheckpointTest`. Следующие развилки — E/T310, 152/e3 и возврат 199/e2 → 112 при V45=1,3,5.

## dlc3

[Погоня и город](../../docs/reports/27c834b/dlc3.md) · `tools/lib/regions/{hero,crown}/`. События — `node tools/inspect/scene.mjs map 304 3`, выходы — `node tools/inspect/scene.mjs out 313`.
202/e10 → S653 → 107/e22 после G (S524) → 304/e3. Затем 310 → 312 → 313, укрытие 314, выход 316, оба возврата и S866. При задержке у лестницы 312/e39 сверь V881=4, V885=10, S884 и клетки (23,10), (24,10). Далее 345/e3,e4 после S931. `node --test tools/inspect/{hero,crown}-extra-*.test.mjs`.

## boss

[Арены и атаки](../../docs/reports/27c834b/combat.md) · `combat/`.
`(cd mod && ./gradlew test --tests '*Boss*Test' --tests '*PressureResponseTest')`. Вход на 271 (14,18). Проверь предупреждение, уклонение, возможность контратаки и смену фаз. Запиши состояние до боя и после победы. Принудительный исход проверяет только переход.

## guide

[19 занятий](../../docs/reports/27c834b/guide.md) · `guide/{world,yard,lessons,practice}`, `client/GuideScreen`, `net/GuidePayload`.
`(cd mod && ./gradlew test --tests 'dev.bs2mc.guide.*')`. Два игрока в новом мире «Гайд · Да». Один повторяет занятие через H, второй тренируется свободно. Сверь отметки после смерти и перезапуска, запрет запуска сюжета и отдельное сохранение кампании.

## world

[Свет и базовые карты](../../docs/reports/27c834b/world-art.md) · [Кошмар и DLC1](../../docs/reports/27c834b/tide.md) · [Реестр](../lib/regions/index.mjs).
`node tools/inspect/scene.mjs map 254 22`. Проверь воду (13,12) с прыжком и без. Для следующей области возьми цепочку вход → ориентир → бой → выход по [прохождению](../../docs/reference/bs2-playthrough.md). `python3 tools/dev/context.py --locations` даёт команды пакетной съёмки. Сравни одинаковые ракурсы и пройди ногами.

## chaos

[Хаос](../../docs/reports/27c834b/chaos.md) · `tools/lib/regions/battle/`.
С готовыми картами `BS2_CHAOS_MAPS="$PWD/out/maps" node --test tools/inspect/battle-extra-run.test.mjs`. Проверь число пропусков. Для Хаоса нужна полная выгрузка. Сначала пройди в группе изменённые ступени 227 (9,15), 282 (9,21) и опору 292 у центра. На переходах CE286 сверь место появления каждого игрока.

## windows

[Обновление на копии](../../docs/play/run-guide.md#обновление) · [Плейтест](../../docs/play/playtest.md) · [Опыт миграции](../../docs/reports/INTEGRATION-27c834b.md).
Запиши версию JAR по коммиту, путь из `BS2: voxel maps`, время до управления, звук BGM и SE с RTP. Проверь изменённую и прежнюю карты после повторного входа. Сохрани исходный мир. Логи и личные пути остаются локально.
