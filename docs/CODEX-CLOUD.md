# Разработка и диагностика в Codex Cloud

Проверено 12.12.2026 на коде `13a2e81`. При новом запуске сначала проверь окружение. Локальные пути и прогретый кэш относятся к этой машине.

## 1. Найти правильный Git-каталог

В этой сессии `/workspace/bs2-minecraft` открылся на `work` с `e9452a5`. В нём не было мода. Каталог `/workspace/.bs2/current` был распакованным снимком без Git, с путями к данным из другой копии. Коммиты выполнялись в отдельном Git worktree. Не принимай ни один из этих путей за гарантию текущей версии.

```bash
cd /workspace/bs2-minecraft
git remote get-url origin
git status -sb
git worktree list
git branch -avv
base=codex/cloud-migration-audit
git fetch origin "refs/heads/$base:refs/remotes/origin/$base"
git ls-remote origin "refs/heads/$base"
git rev-parse "origin/$base"
git log -5 --oneline "origin/$base"
```

При открытии Cloud обычный `git fetch origin` забирал только main. В этой локальной копии после отправки добавлено отслеживание ветки миграции. Явно указывай нужную ветку, как в примере с веткой миграции. Сверь её с задачей и удалённым SHA. Если нужная ветка уже открыта, работай в её каталоге. Для **новой** задачи со своей веткой выбери свободные имя и каталог, например:

```bash
git worktree add -b codex/next-task /workspace/bs2-next "origin/$base"
cd /workspace/bs2-next
git status -sb
git rev-parse HEAD
test -f AGENTS.md && test -x mod/gradlew && test -d gamedata/Data
```

Если владелец выбрал уже существующую ветку для записи, используй её. Не переноси локальные изменения между ветками автоматически. Не редактируй служебный снимок. После отправки проверяй `git ls-remote origin "refs/heads/$(git branch --show-current)"`. Изменения документации на этом ответвлении станут доступны другой ветке только после отдельного решения владельца.

## 2. Проверить инструменты

Дальше команды из корня **выбранной Git-копии**. На проверенной машине уже есть Temurin 25.0.5, Node 24.22.3, npm 11.19.1, Python 3.12.14 и Xvfb с программным OpenGL 4.5 Mesa llvmpipe. Системный GPU и звук этим не проверяются.

```bash
# В подготовленном окружении профиль обычно уже подключён.
if [ -z "$JAVA_HOME" ] && [ -r /workspace/.bs2/env ]; then . /workspace/.bs2/env; fi
export LC_ALL=C.UTF-8
export BS2_RTP_DIR="$PWD/gamedata/RTP"
java -version
javac -version
node -v
npm -v
python3 -V
(cd mod && ./gradlew --version)
xvfb-run -a glxinfo -B
```

На этой машине JDK расположен в `/workspace/.bs2/jdk`, а кэш Gradle в `/workspace/.bs2/gradle`. В другой среде нужен JDK 25 в JAVA_HOME и первым в PATH. Корневой `setup.sh` — старый установщик для Claude в /opt, он не нужен в подготовленном Cloud. Не подменяй системную Java. Сохраняй настройки прокси и доверенных сертификатов среды. Не записывай их значения или токены в репозиторий. При проблемах загрузки фиксируй конкретную задачу, домен и HTTP-код.

Проверь, что переменные `BS2_GAME_DIR` и `BS2_OUT_DIR` не указывают на другую копию. По умолчанию инструменты читают `gamedata/` и пишут в `out/maps/`. В полном Git-каталоге есть Data, часть Graphics, часть RTP и JS-исходники донора. Основной Audio, Graphics/Pictures и листов RTP Graphics/Animations здесь нет.

## 3. Компиляция, тесты, сборка

```bash
(cd mod && ./gradlew compileJava --max-workers=4 --console=plain)
(cd mod && ./gradlew build --max-workers=4 --console=plain)
(cd mod && ./gradlew runGameTestServer --max-workers=4 --console=plain)
```

- Первая компиляция скачивает и подготавливает Minecraft и NeoForge. Здесь она заняла около 12 минут. Повторный запуск использует кэш. Gradle берётся из Wrapper. Для изолированного JUnit — `(cd mod && ./gradlew test)`. При проверке свежего исполнения отличай `UP-TO-DATE` и `FROM-CACHE` от выполненной задачи.
- JUnit 5.11.4 входит в build. XML — `mod/build/test-results/test/`, отчёт — `mod/build/reports/tests/test/index.html`. JAR — `mod/build/libs/`. После сборки из корня выполни `python3 tools/dev/check-jar.py` (Python 3.10+). По умолчанию проверяются все JAR в `mod/build/libs/`. Для проверки отдельного файла передай путь аргументом. Просмотреть имена файлов можно через `jar tf mod/build/libs/bs2mc-0.1.0.jar`.
- Проверка сравнивает упакованные ресурсы с файлами `mod/src/main/resources/`, проверяет обязательные метаданные, входной класс, совпадение ключей и аргументов переводов EN/RU. Лишние файлы вне ресурсов мода, известные форматы данных игры и каталоги сгенерированных тайлов блокируют загрузку JAR. Новые ресурсы по-прежнему проверяй вручную. По имени и байтам нельзя установить происхождение произвольной картинки. При смене структуры сборки обнови список ожидаемых файлов вместе с ней.
- GameTests запускаются отдельно на сервере. Нужны успешный код Gradle и строка `All … required tests passed`. При сбое сохрани имя, `failed at`, фазу и тик до повтора. В истории встречались `lob_lands_where_player_stood` и `boss_arena_fog`. Один повтор не устанавливает причину.
- CI в `.github/workflows/build.yml` на push, PR и вручную берёт `mod/`, `.github/`, `tools/dev/`, `tools/inspect/` и `tools/lib/` через sparse checkout. Выполняет тесты Node для инвентаризации и `tools/dev/check-shot.sh` на имитации клиента. После build и GameTests проверяет JAR и загружает `bs2mc-jar` только при успехе всех проверок. Без игровых данных пропускается GameDataTest и четыре проверки мода не регистрируются. Не добавлять приватные данные в CI. Проверяй SHA запуска.
- Для запуска из IDE или диагностики доступны задачи `runClient`, `runServer`, `runData`. Генерация данных может менять файлы. Не запускай её для проверки документации.

## 4. Карты и инструменты

```bash
(cd tools && npm ci --no-audit --no-fund)
(cd tools && node --import ./lib/register.mjs voxelize-map.mjs start)
find out/maps -maxdepth 1 -name 'Map???.vox' | wc -l
node tools/inspect/rv.mjs map 52 301 603
node tools/inspect/rv.mjs ce 11
node tools/inspect/rv.mjs switch 28
node tools/inspect/rv.mjs coverage all
```

- Вокселизатор принимает `start` (51 карта), `--all` (410) или номера через пробел. Любой сбой карты или неверный аргумент дают ненулевой код. Остальные корректные номера обрабатываются. Для проверки на отдельном каталоге используй `BS2_OUT_DIR="$(mktemp -d)" node --import ./lib/register.mjs voxelize-map.mjs 52 99999` из tools. Ожидаются карта 52, `Failed map IDs: 99999` и код 1. Сохраняй вывод и проверяй комплектность JSON, `.vox`, `_events.json` и текстур. Для проверки полного набора без изменения текущего каталога карт можно задать отдельный абсолютный `BS2_OUT_DIR` для одного вызова Node. Gradle по умолчанию смотрит в `out/maps`.
- `tools/lib/register.mjs` подключает браузерные объекты и перехват импорта, `assets-node.mjs` читает файлы, `mapstate.mjs` повторяет стадии сборки донора, `atlas-fix.mjs` обеспечивает немедленное копирование пикселей. Подробности — CLAUDE.md §4. Для диагностики склонов добавь `BS2_DEBUG_RAMPS=1` перед командой Node.
- `(cd tools && node --import ./lib/register.mjs export-map.mjs --list)` перечисляет карты. Выгрузка одним export-map годится для диагностики и превью. Для схем нужен Python venv с `python -m pip install -r tools/requirements.txt`, затем `python tools/to_schem.py out/maps/Map045.json --preview`. `gen_block_colors.py` обновляет палитру, `tools/dev/gen_hotbar.py` перезаписывает отслеживаемую графику. Запускай генераторы только по задаче.
- `tools/vr-shot.mjs` — сравнение с VR-сценой. Требует Playwright и совместимый Chromium дополнительно к npm ci. В этом Cloud модуль Playwright уже доступен через Node. Для его браузера с пустым кэшем из tools можно выполнить `node "$(node -p "require.resolve('playwright/package.json').replace('package.json','cli.js')")" install chromium --only-shell`. При отдельном `PLAYWRIGHT_BROWSERS_PATH` устанавливай и запускай с одним и тем же значением. Пример из tools — `node --import ./lib/register.mjs vr-shot.mjs 45 31 1.2 57 180 0`. Этот снимок не проверяет клиент Minecraft.
- `rv.mjs` без аргументов выводит справку по `maps`, `map`, `ce`, `db`, `scripts`, `script`, `switch`, `parallax`, `coverage`. Указывай коды команд после ID карты. Для заголовков страниц запускай `map 51` без списка кодов. Для проверки самой инвентаризации выполни `node --test tools/inspect/coverage.test.mjs`.
- `node tools/inspect/rv.mjs coverage` и `coverage start` берут 51 карту из того же `tools/lib/start-maps.mjs`, что и вокселизатор. Принимаются также `coverage all` и `coverage 51 52`. Повторный ID учитывается один раз. При отсутствии явно запрошенной карты выводится доля прочитанных карт и возвращается ненулевой код. Общие события считаются отдельно.
- В статической сводке `missing` означает отсутствие ветки команды, `empty` — пустой обработчик, `structural` — метки, продолжения и другие служебные коды, `partial` — известные ограничения, `branch` — обнаруженная ветка. Метки вложенных переключателей не учитываются. Полноту реализации этот анализ не доказывает. При изменении интерпретатора проверь списки в `coverage.mjs`.
- Для проверки на черновом состоянии используй операторскую команду `/bs2 eventcheck 51 52` либо `/bs2 eventcheck all`. Проверяются и общие события. При ошибке явного списка команда останавливается до прогона. В чате есть итоги, в `latest.log` ищи `BS2 eventcheck:`. Проба выбирает первый ответ и выигрывает бой сразу. Для страниц за пределом 20 000 тиков разбери ожидания по месту остановки и исходным условиям. В журнале eventcheck номер страницы начинается с 1, у `rv.mjs map` — с 0. Скрипты проверяй дополнительно через `/bs2 rubycheck`.

### Быстрые проверки в одноразовом мире

- `/bs2 story` — текущая команда события. `/bs2 switch 28` и `/bs2 var 31` читают значения. `/bs2 build all` ставит загруженные карты в очередь на постройку.
- `/bs2 skill` — список, `/bs2 skill learn <id>` — выучить, `/bs2 skill <id>` — применить. `/bs2 anim <id> [событие]` — визуальная проверка.
- `/bs2 tune` показывает множители мира. Ключи настройки — `enemyHp`, `enemyDamage`, `enemySpeed`, `windup`, `playerDamage`. До замеров сохраняй исходные значения. В `bs2mc-common.toml` режимы `deathPenalty` — `souls`, `none`, `hardcore`. В `bs2mc-client.toml` уровни `tileDetail` — `auto`, `full`, `half`.

## 5. Автоматический клиент Minecraft

Сначала получи мир через runGameTestServer и подготовь карты. Для карты 0 или положительного номера скрипт ставит новую копию шаблона в `mod/run/saves/bs2shot`. Если такой каталог уже есть, он переносится в `mod/run/saves/bs2shot-backup.*`, путь виден в выводе. Эти копии занимают место. При ошибке подготовки шаблона клиент не запускается. Перед запуском проверь, что это одноразовая тестовая копия. Никогда не используй это имя для своего мира. При первом старте в новом worktree:

```bash
test -f mod/run/gametestserver/gametestworld/level.dat || exit 1
if [ ! -e mod/run/options.txt ]; then
  printf 'onboardAccessibility:false\n' > mod/run/options.txt
fi
export SHOT_LOG="$(mktemp)"
stamp="$(mktemp)"
tools/dev/shot.sh 45 -PshotAt=31,1.2,57 -PshotYaw=180 -PshotHud=1 -PshotSideTick=550 --max-workers=4
grep -E 'devShot:|BUILD SUCCESSFUL|BUILD FAILED' "$SHOT_LOG"
for view in front side; do
  png="mod/run/screenshots/bs2mc_${view}.png"
  test -s "$png" && test "$png" -nt "$stamp" && file "$png" || exit 1
done
```

При существующем options проверь строку `onboardAccessibility:false`, сохрани остальные настройки. Нужны Bash, GNU coreutils, flock, file, Xvfb, xauth, Mesa, JDK 25 и доступ к загрузке ресурсов Minecraft. Быстрая проверка без клиента и файлов игры — `tools/dev/check-shot.sh`. Не запускай параллельные клиенты с одним рабочим каталогом. Скрипт убирает два прежних кадра, сохраняет код ошибки запуска и при успехе проверяет оба новых PNG. Проверяй `rc=0`, итог Gradle, строки `devShot:` и оба кадра. Смотри их локально. В первом прогоне на 200-м тике часть сцены ещё не отрисовалась. На 550-м во втором прогоне боковой кадр показал всю сцену. При необходимости увеличь задержку и повтори. Не включай PNG в Git или артефакты.

Карта 0 показывает тестовый бой. `-PshotAt=cell:X,Y` вызывает шаг в клетку, `-PshotTalk=1` — осмотр, `-PshotAnswers=0,1,t` — ответы, `-PshotSideTick=220` меняет время кадра. Для команд оператора добавь `-PshotCmdTick=45 '-PshotCmd=bs2 eventcheck all;bs2 rubycheck'`. В логах ищи `BS2 eventcheck:` и `BS2 rubycheck:`. Для смерти используй режим adventure. Скриншоты не подтверждают баланс, качество звука и сетевое поведение.

### Начало без отладочного перехода

Режим `new` делает новую тестовую копию шаблона с теми же правилами резервирования. Он отключает постановку карты и перестановку камеры, как `-1`. В свежем мире запусти штатную команду старта

```bash
tools/dev/shot.sh new -PshotSideTick=780 -PshotCmdTick=50 \
  '-PshotCmd=gamemode adventure;bs2 newgame' \
  '-PshotPlay=map 7;shot;reply 0;name Алиса;wait 20;shot;reply 0;name Эдгар;wait 15;shot;reply 1;name Генри;reply 0;wait 235;look 0 5;shot;wait 70;look 180 5;shot' \
  --max-workers=4
```

Ожидается 185 → 7, особый ответ на «Алиса», отказ при «Эдгар» и обращение «Генри» после подтверждения. На этом прогон закрывает игру до появления статуй. Восстановление именно этой страницы после перезапуска поддерживается. Границы см. по `PrologueCheckpoint` в [архитектуре](ARCHITECTURE.md).

### Проверка встречи 51/e13

Нужна копия тестового мира после `--cheshire`. Из (29,60) смотри на север и пройди до (18,52) через (18,60). Для двух вариантов сохрани отдельные копии перед боем. Меняй копию только после остановки клиента.

```bash
tools/dev/shot.sh -1 -PshotSideTick=480 '-PshotPlay=map 51;look 180 4;left 64;wait 14;shot;walk 50;wait 14;shot;look 180 0;wait 15;shot'
# Victory from (18,52)
tools/dev/shot.sh -1 -PshotSideTick=740 -PshotCmdTick=670 '-PshotCmd=bs2 story;bs2 hero;bs2 switch 28;bs2 var 39;bs2 var 31' '-PshotPlay=map 51;look 180 4;walk 27;wait 15;shot;duel 1;wait 50;shot'
# Defeat from a separate copy of (18,52), exit on the death message, then resume
tools/dev/shot.sh -1 -PshotSideTick=1150 -PshotCmdTick=1060 '-PshotCmd=bs2 story;bs2 hero;bs2 switch 28;bs2 var 39;bs2 var 31' '-PshotPlay=map 51;look 180 4;walk 27;wait 36;shot;wait 108;shot;wait 200;shot;wait 320;shot'
tools/dev/shot.sh -1 -PshotSideTick=430 -PshotCmdTick=370 '-PshotCmd=bs2 story;bs2 hero;bs2 item 49 0;bs2 switch 28;bs2 var 39;bs2 var 31;bs2 var 38' '-PshotPlay=map 51;shot;reply 0;map 101;wait 80;shot'
```

`duel N` рассчитан на один бой в закрытом одиночном мире DevShot. Клиент ищет видимого врага с номером N из Enemies, двигается, целится и нажимает клавиши атаки и блока. Лог о завершении шага означает, что цель исчезла после хотя бы одного клика. Подтверждай победу отдельно по флагам и награде. На 51/e13 ожидается D и увеличение душ с 1000 до 1048 у Вора 1-го уровня в проверенном мире. При первом поражении и выходе на сообщении CE11 после загрузки ожидаются один ответ, перенос на 101 (21,32) и V39=1. Если герой ещё сражается, сравни действия, здоровье и `shotSideTick` в журнале.

### Проверка до выхода за первую дверь

```bash
tools/dev/check-opening.sh --max-workers=4
```

Скрипт использует тот же одноразовый мир и шаблон GameTest. Сначала прочитай предупреждение о резервных копиях выше. Нужны игровые данные, выгрузка start и настройки клиента с английским интерфейсом, как в Cloud. Во время серии не запускай другие плейтесты в этой копии. Первый запуск создаёт мир в режиме `new`, ещё три используют `-1`. Первый прогон проверяет выбор Вора у статуи (8,7) и переход через 110 на 1 (20,60) с пропуском пролога. Второй проверяет класс после входа, 1000 душ, три действия с дверью, S27 и V38=100. Третий проверяет отказ от обыска, обыск и повтор, один I68 и V38=101. Четвёртый проверяет один расход ключа, S515 и перенос в (15,43). Ходьба по времени зависит от скорости клиента, смотри фактические клетки в строках `devShot: action`.

Для полного пролога запусти `tools/dev/check-opening.sh --meadow --max-workers=4`. На 110 скрипт выбирает продолжение и первый вариант ответа о цели поисков. Шаг на юг открывает 97. Дважды пройди к западу на (10,13), если повторяешь вручную. На картах 97 и 98 регион 10 вызывает CE71, герой отступает на клетку перед переносом. На карте 99 закрой три окна и дождись 1 (20,60). При проверке журналов также передай `--meadow` перед `--verify`, чтобы проверить оба вызова CE71 и координаты переходов.

У варианта `tools/dev/check-opening.sh --cheshire --max-workers=4` семь запусков. Он включает полный пролог и дверь, затем ведёт по настилам к 1/e85, проверяет оба появления Чеширки через 51/e94 и e96, выбор шестого подарка и повторную беседу после перезапуска. Скрипт ожидает I49 × 1 после обоих разговоров о награде. Для журнала используй `--cheshire --verify КАТАЛОГ`. Нужны все семь файлов одной последовательности.

Для проверки прерываний запусти `tools/dev/check-opening.sh --reload --max-workers=4`. Это отдельная серия из трёх запусков. Первый завершается вскоре после выбора Вора. Второй должен продолжить с 7/e4p0 #17 и показать 1000 душ. Он завершается в момент пропуска пролога. Третий продолжает с 110/e8p0 #20 и проверяет, что на 1 в (20,60) записана точка возврата, I67 остался один, а души не удвоились. Команда `stop` завершает игру штатно, при раннем завершении также запрашивает боковой снимок. Момент остановки зависит от задержки между клиентом и сервером. При расхождении смотри `resuming prologue` и сравни команду.

В первой строке вывода указан каталог журналов. Можно повторить проверку записей без перезапуска игры через `tools/dev/check-opening.sh --verify КАТАЛОГ`. Снимки в mod/run/screenshots могут быть заменены следующим запуском. Прохождение проверяет итоговые флаги и предметы. Попадание падающего e8 в кадр и синхронизацию с гостем проверяй отдельно.

### Сценарий с движением и ответами

Для проверки отказа, повторного подхода и старта боя на 52 в одноразовом мире с подготовленными картами запусти

```bash
tools/dev/shot.sh 52 -PshotAt=cell:18,29 -PshotYaw=180 -PshotHud=1 \
  -PshotSideTick=590 -PshotCmdTick=158 '-PshotCmd=gamemode adventure' \
  '-PshotPlay=map 52;look 180 5;walk 9;reply 1;wait 15;walk 10;reply 0;wait 42;shot;walk 14;wait 90;shot;wait 45;shot' \
  --max-workers=4
```

С тика 170 команды идут по порядку. `map N` ждёт карту, `look yaw pitch` поворачивает взгляд, `walk/back/left/right N` держат клавишу N тиков, `wait N` выдерживает паузу. `talk` отправляет осмотр как R. `reply N` ждёт новое доступное окно, отсчёт вариантов с нуля. Для обычного текста дай 0, для ввода имени используй `name Имя`. Не смешивай сценарий с shotAnswers и shotTalk. `shot` пишет bs2mc_step_N.png с индексом команды от нуля. Последним действием можно указать `stop` для штатного выхода в заданный момент, например во время затемнения. Проверь дату кадра и запись о сохранении, прежние промежуточные файлы скрипт не очищает. См. строки `devShot: action` с картой и клеткой, номера в логе с единицы. Незавершённый сценарий вызывает ошибку клиента при выходе. При медленной загрузке увеличь shotSideTick.

Для меню `hero` открывает B. `menu hero` ждёт список героя, `pick N` выбирает активную строку с нуля с учётом заголовков, `close` закрывает текущее окно. После выбора следующая команда меню ждёт обновлённый список. Пример для героя со стартовым щитом и пустой сумкой в чистом мире

```bash
tools/dev/shot.sh 101 -PshotAt=cell:21,32 -PshotHud=1 -PshotSideTick=410 \
  -PshotCmdTick=330 '-PshotCmd=bs2 hero' \
  '-PshotPlay=hero;menu hero;wait 10;shot;pick 2;menu hero;wait 8;shot;pick 10;menu hero;wait 15;shot;close' \
  --max-workers=4
```

### Повторная загрузка боя в том же тестовом мире

Сначала подготовь одноразовый `bs2shot` описанным выше способом, подставив для карты 52 параметры `52 -PshotAt=cell:18,27 -PshotYaw=180 -PshotHud=1 -PshotSideTick=440 -PshotCmdTick=410 '-PshotCmd=bs2 story'`. Дождись записи `in a battle` и остановки сервера. Для повторного входа укажи `-1` первым аргументом. Клиент снова сохранит изменения и заменит тестовые кадры.

```bash
tools/dev/shot.sh -1 -PshotCmdTick=64 \
  '-PshotCmd=bs2 story;execute as @e[type=bs2mc:enemy] run data get entity @s EnemyId;bs2 switch 56' \
  --max-workers=4
```

Режим `-1` пропускает подготовку сцены и перестановку камеры. Для первой встречи ожидаются `resuming troop 174`, событие 23 на команде 34, один враг 185 и выключенный 56. Сверь [сценарий](playtest.md) и сохранение `dimensions/minecraft/overworld/data/bs2mc/story.dat` внутри тестового мира.

### Два клиента на одном компьютере

После подготовки одиночного клиента см. [условия и запуск pair.py](../tools/dev/PAIR.md). Команда `python3 tools/dev/pair.py` запускает два процесса игры под разными тестовыми именами в отдельных временных копиях. Сценарий проверяет передачу выбора при выходе гостя на 51/e10 и его возвращение на 52. Для постановки используются прямые переносы. Этот прогон не проходит двери 51 и туман 52. Для оценки обзора сравни `bs2mc_reader.png`, `bs2mc_owner.png`, `bs2mc_host52.png` и `bs2mc_guest52.png` в каталогах снимков соответствующих клиентов. Совпадение координат допустимо, перекрытие мира моделью союзника на весь экран — дефект.

## 6. Исходники точной версии

После compileJava доступны преобразованный Minecraft и отдельный архив исходников NeoForge. Пример из корня:

```bash
mc=mod/build/moddev/artifacts/minecraft-patched-26.1.2.130-sources.jar
nf=$(find "${GRADLE_USER_HOME:-$HOME/.gradle}/caches/modules-2/files-2.1/net.neoforged/neoforge/26.1.2.130" -name '*-sources.jar' -print -quit)
unzip -p "$mc" net/minecraft/server/level/ServerPlayer.java | grep 'boolean teleportTo'
unzip -p "$nf" net/neoforged/neoforge/event/entity/player/PlayerEvent.java | grep 'class PlayerLoggedInEvent'
```

Для другой версии сверяй имена архивов с Gradle. Сначала ищи нужный файл через `jar tf`. Подключения из `.mcp.json` необязательны, их наличие в файле не подтверждает доступность MCP в сессии. Раньше для поиска применялись `minecraft-dev` и `mcdev` с инициализацией `npx -y mcdev-mcp init -v 26.1.2`. По прежнему журналу граф вызовов mcdev не строился из-за java-callgraph2 4.2.0, поэтому `mc_find_refs` был недоступен. В этой сессии использовались напрямую архивы исходников, состояние этих дополнительных сервисов не проверяли. Исходники, зависимости и декомпилированные файлы оставлять локально.
