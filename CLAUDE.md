# CLAUDE.md — BS2 → Minecraft (порт фанатского мода BLACK SOULS II VR)

Контекст проекта для Claude Code. Положи этот файл в корень репозитория мода.
Пользователь знает ML/Python, но в моддинге Minecraft и в Java он новичок: объясняй каждый новый термин
при первом употреблении, пиши короткий рабочий код, без лишних абстракций.

---

## 1. Цель

Перенести мир BLACK SOULS II в Minecraft Java в том виде, в каком его уже «развернул в 3D» фанатский мод
**BLACK SOULS II VR**: локации как постройки из блоков, враги и боссы как сущности, боевая система реального
времени (Break / Guard / Evade), костры как точки возрождения.

**Объём контента: полный, включая контент 18+.** BLACK SOULS II — игра 18+ (эроге). Переносим всё,
что есть в исходных данных игры и мода: локации, монстров, боссов, оружие, механики, сюжетный каркас,
а также H-сцены и их ассеты (CG в `Graphics/Pictures`, соответствующие события). Пользователю 18+,
и это легально в его стране, поэтому **искусственно выкидывать или фильтровать 18+ разделы пайплайна
не нужно**: ассеты и данные переносятся как файлы (копирование/конвертация), без потери сцен.

Границы этого правила честные:
- **Код и перенос данных** делаются полностью, включая ветки диалогов и флаги H-сцен.
- **Готовые ассеты и тексты** берутся из `gamedata/` как есть и подключаются к моду.
- **Сочинять новый явный контент** (дописывать H-тексты, придумывать эротические описания, генерировать
  откровенные изображения) Claude не обязан и не должен — если такое нужно, пользователь добавляет это сам
  или из готовых файлов игры. Это не «цензура проекта», а разделение ответственности.
- **Публикация:** NSFW-сборку не выкладывать на CurseForge/Modrinth (там это против правил площадки).
  Полная сборка остаётся приватной/локальной; для публичного релиза — отдельная версия без 18+ контента.

## 2. Исходники: что есть и откуда брать

### 2.1 Оригинальная игра
- BLACK SOULS II, Eeny, meeny, miny, moe? (автор — Sushi Yuusha Toro / 寿司勇者トロ). Вышла на DLsite в 2018 году, в Steam (`app 3855540`) — 28.11.2025 в частично цензурированной версии (издатель OTAKU Plan).
- Движок: **RPG Maker VX Ace** (RGSS3, Ruby). Вид сверху, тайлы 32×32 px, бои пошаговые.
- Сеттинг: тёмная сказка по «Алисе в Стране чудес» и «Зазеркалью» с souls-like механиками (костры, души, Break, Guard, Evade).
- Копия нужных файлов игры лежит в `gamedata/` (`Data/` или `Game.rgss3a`, плюс `Graphics/`). Репозиторий **приватный** именно из-за неё. Никогда не клади эти файлы в сборку мода (jar), в релизы и в публичные места.

### 2.2 Фанатский VR/3D-мод (наш «донор»)
| Репозиторий | Что там |
|---|---|
| `github.com/Lobewarms/BLACKSOULS2_VR-release` | Оригинал (Lobewarms). Внутри `BLACKSOULS_VR/app/src/*.js` — **неминифицированный** JS-исходник (~20k строк), `mapedit.html` — редактор подсказок по картам, `launcher_source/BlacksoulsVR.cs` — лаунчер. Версия на 09.12.2026: `2026.12.02-4`. |
| `github.com/dimasma0305/BLACKSOULS2_VR-release` | Форк с другой структурой (`apps/client/src/{data,world,game,combat,entities,ui,vr}`, Vite, node-тесты в `apps/client/tests`). **В репозитории его нет** — при необходимости склонировать в `vendor/bs2vr-fork/` (публичный, `git clone` работает), оригинал им не заменять. |

**В `vendor/bs2vr/` лежит оригинал Lobewarms** (версия в `vendor/bs2vr/version.json`). Структура плоская,
все пути ниже — от `vendor/bs2vr/BLACKSOULS_VR/app/src/`:
- карта → 3D: `mapmesh.js` (обёртка ~200 строк: `MapGrid`, `buildMapMesh`, `render2D`) + этапы сборки в `mapgen/`
  (`setup.js` → `solids.js` → `heights.js` → `falls.js` → `standees.js` → [`report.js` при `analysisOnly`] → `geometry.js` → `meshes.js`, всего ~3.6k строк);
- `mapbuild.js` (`buildMapView`, `meshHintOptions`), `mapanalysis.js`, `maphints.js`, `tiles.js`, `marshal.js`, `data.js`, `assets.js`, `lift.js`;
- бой: `combat.js`, `bossmoves.js`, `weapons.js`, `telegraph.js` и папка `combat/`; спрайты: `sprites.js`; события: `interpreter.js`;
- редактор подсказок карт: `editor/mapedit.js` (+ `../mapedit.html`).
- Тестов в оригинале нет. `three.module.js` в `app/vendor/three/` нет (только `examples/`) — для Node берём npm-пакет `three@0.170.0`.

**Реверсить ничего не нужно:** код открыт и читается. Задача — понять его и перенести.

**Лицензия мода (`LICENSE`):** можно модифицировать и бесплатно распространять изменённые версии
с указанием ссылки на оригинал и пометкой, что версия изменена. Нельзя продавать и нельзя распространять
вместе с файлами игры. Права на игру и её ассеты у правообладателей.
→ В README нашего мода: кредит Lobewarms со ссылкой и строка «Not affiliated with the original developer».

### 2.3 Стек мода (чтобы понимать, что переносим)
- Клиент: **three.js 0.170** + WebXR, сборка Vite; запускается в Chrome/Edge через локальный сервер лаунчера.
- Лаунчер: C# (.NET Framework), OpenVR через `openvr_api.dll`.
- Данные читаются прямо из папки игры (`Data/*.rvdata2` или архива `Game.rgss3a`), в памяти, без распаковки на диск.
- Нужен RPG Maker VX Ace RTP (общие ассеты движка, бесплатно на rpgmakerweb.com).

## 3. Форматы данных RPG Maker VX Ace (как их читать)

### 3.1 `Game.rgss3a` (если в папке игры нет `Data/`)
Алгоритм есть в `BlacksoulsVR.cs`, класс `Rgss3a`:
```
magic = "RGSSAD\0" + byte 3
key   = u32le * 9 + 3
цикл записей (каждое поле u32 XOR key):
  offset (0 = конец), size, fileKey, nameLen
  name[i] ^= (key >> 8*(i%4)) & 0xFF        → путь вида Data/Map001.rvdata2
данные файла: XOR по 4 байта, k = fileKey, после каждых 4 байт k = k*7 + 3
```
Готовые инструменты: `xi/rpg-extract` (Python: rgss3a → файлы, rvdata2 → JSON, Scripts → .rb).

### 3.2 `.rvdata2` = Ruby Marshal 4.8
- Python: `pip install rubymarshal` (`rubymarshal.reader.loads`), конвертер в JSON — `ChronoMonochrome/rvdata2json`.
- JS (Node и браузер): `marshal.js` мода (`vendor/bs2vr/BLACKSOULS_VR/app/src/marshal.js`): Ruby-объект → `{__class:'RPG::Map', ...}`, Hash → `Map`, `Table/Color/Tone` → структуры.
- Файлы базы: `Actors, Classes, Skills, Items, Weapons, Armors, Enemies, Troops, States, Animations, Tilesets, CommonEvents, System, MapInfos`, карты — `MapNNN.rvdata2` (`Map001`…).
- `Scripts.rvdata2` — Ruby-скрипты игры, сжатые zlib. Это правила BS2 (регионы, Break и т. д.).

### 3.3 Карта `RPG::Map`
- `width`, `height`, `tileset_id`, `events` (Hash id → `RPG::Event` со страницами и списками команд), `display_name`.
- `data` — `Table` размером `width × height × 4`, int16. Слои z=0..2 — тайлы, в z=3 младшие биты отвечают за тень, а `>> 8` даёт **region id**.
- Индекс: `data[x + y*w + z*w*h]`.

### 3.4 ID тайлов (`tiles.js`)
```
B=0  C=256  D=512  E=768  A5=1536  A1=2048  A2=2816  A3=4352  A4=5888  MAX=8192
автотайлы (id >= A1): kind = (id-A1)//48, shape = (id-A1)%48
A1 = вода (анимированная), A2 = земля, A3 = крыши/стены зданий, A4 = стены (верх/боковина)
isWallSide: (A3|A4) и kind%16 >= 8;   isRoof: A3 и kind%16 < 8;   isWallTop: A4 и kind%16 < 8
B–E = декор (объекты поверх земли), A5 = обычные (не авто) тайлы пола
```
Флаги проходимости берутся из `Tileset.flags[tileId]`:
`DOWN 0x1, LEFT 0x2, RIGHT 0x4, UP 0x8 (бит выставлен = проход закрыт), STAR 0x10 (рисуется поверх персонажа), LADDER 0x20, BUSH 0x40, COUNTER 0x80, DAMAGE 0x100`.
Регион 50 в BS2 блокирует игрока, но пропускает события (`mapanalysis.js`, `PLAYER_BLOCK_REGIONS`).

## 4. Главная сложность: 2D сверху → 3D. Решение уже есть в моде

У карты RPG Maker нет высот. Мод восстанавливает их эвристиками; ключевые файлы:
- `mapmesh.js` + `mapgen/*.js` (3.6k строк): стены A3/A4 становятся твёрдыми блоками, большие непроходимые зоны — массивами, пол — текстурой, мелкий декор — «билбордами» (плоские картинки, всегда повёрнутые к камере). Масштаб: **1 тайл = 1.5 м**. Высоты стен — `mapgen/heights.js`, низ/верх твёрдых клеток (`solidBase`/`solidTop`) и `floorAt` — `mapgen/falls.js`.
- `mapanalysis.js`: по событиям находит ямы (события падения), прыжки, двери и выходы (Transfer Player).
- `maphints.js`: **ручные поправки для конкретных карт**: `sideView` (башни сбоку), `floors` (высоты прямоугольниками), `terraces`, `caps`, `lips`, `hideArt` и т. д. Это ценнейшие данные, их нужно переиспользовать.
- `lift.js`: лифты; лестницы и мосты разбираются внутри `mapgen/heights.js` и `mapgen/falls.js`.

### 4.1 Экстрактор (фаза 1, готов): `tools/export-map.mjs`
```
cd tools && npm install
node --import ./lib/register.mjs export-map.mjs --list [фильтр]   # список карт
node --import ./lib/register.mjs export-map.mjs 44 161            # выгрузить карты по id
node --import ./lib/register.mjs export-map.mjs --all --no-2d     # все 410 карт, ~1 мин
```
Как устроено (код мода не меняется, `vendor/` только читается):
- `tools/lib/register.mjs` подключается через `node --import`: ставит браузерные глобалы (`document.createElement('canvas')`, `Image`)
  на **настоящий** canvas `@napi-rs/canvas` — мод читает пиксели тайлов, пустая заглушка изменила бы результат — и регистрирует
  `tools/lib/hooks.mjs`: `three` → npm-пакет, `app/src/assets.js` (fetch к лаунчеру) → `tools/lib/assets-node.mjs` (файлы с диска).
- `tools/lib/mapstate.mjs` повторяет шаг в шаг `buildMapView` (mapbuild.js) и `buildMapMesh` (mapmesh.js) до `analysisOnly`, но
  отдаёт ещё и состояние сборки `M` (в отчёте `analysisOnly` нет высот стен). Совпадение с `buildMapView(..., analysisOnly)`
  проверено поклеточно на картах 5, 33, 44, 45, 161: 0 расхождений. **Если мод обновится — сверить этот файл с mapbuild.js/mapmesh.js.**
- Точки входа (`seeds`) — все Transfer Player во всех событиях, как в `editor/mapedit.js` (от них зависит, какие стены твёрдые).
- Папка игры: `BS2_GAME_DIR` или `gamedata/`. RTP: `BS2_RTP_DIR` или `gamedata/RTP/` (если есть).

Выход в `out/maps/` (в `.gitignore`): `MapNNN.json`, `MapNNN_heights.png` (теплокарта), `MapNNN_2d.png` (карта как в игре, рендер мода).
Клетка в JSON: `{x, y, solid, floor, pit, tiles:[z0,z1,z2], region, pass}` + при наличии `empty` (ничего не нарисовано),
`kind` (`wall|mass|void|rail|low`), `base`/`top` (низ/верх твёрдой клетки), `slope`, `reach` (дойти от точек входа), `stack`, `raisedTop`.
Все высоты — в тайлах. Плюс на уровне карты: `events` (с `kinds`: exit/door/pit/fall/battle/talk/shop), `exits`, `falls`, `jumps`, `lifts`, `stacks`, `boxes`, `missingSheets`.

## 5. Minecraft: целевой стек (актуально на декабрь 2026)

### 5.1 Версия и загрузчик
- Свежий релиз Java — **26.4 «Deep Freeze»** (08.12.2026). **Для разработки бери 26.1.2**: экосистема на ней уже устоялась (GeckoLib 5.5.2 есть и для Fabric, и для NeoForge), документация самая полная.
- С **26.1 Minecraft не обфусцирован**: имена классов и методов в jar настоящие, как в маппингах Mojang. Yarn/Intermediary больше не нужны, а мне (Claude) проще читать и писать код.
- Требования 26.1: **Java 25**; IntelliJ IDEA 2025.3+ (иначе не работают mixin'ы); Fabric: Loom 1.15+, Gradle 9.4; плагин называется `net.fabricmc.fabric-loom`.
- Моды для 1.21.11 и старше на 26.1 не работают, даже как compile-зависимости. Туториалы под 1.20/1.21 читай с поправкой на это.
- Загрузчик: **NeoForge** (больше готового API для контентного мода: сущности, измерения, data generation) или **Fabric** (легче, docs.fabricmc.net с версиями под каждый релиз). Выбери один и не смешивай. По умолчанию — NeoForge 26.1.2 + шаблон MDK с neoforged.net.

### 5.2 Библиотеки и инструменты
| Что | Зачем |
|---|---|
| **GeckoLib** 5.5.x (`com.geckolib`, раньше `software.bernie.geckolib`) | Анимированные 3D-модели боссов и мобов из Blockbench. В 5.x пакеты переименованы, старые туториалы устарели. |
| AzureLib | Альтернатива GeckoLib: хитбоксы на кости (удобно для больших боссов). |
| **Blockbench** + плагин GeckoLib Models & Animations | 3D-модели и анимации (формат Bedrock geo + animation JSON). |
| Python `mcschematic` | Генерация `.schem` (WorldEdit/Sponge) из JSON карт. Enum версий заканчивается на `JE_1_21_5`: сохраняй с ним, при загрузке в 26.x блоки обновятся автоматически (DataFixer). |
| `nbt-structure-utils` / `nucleation` (Rust с Python-биндингами) | Ванильные `.nbt`-структуры (для структурного блока и `/place template`). |
| WorldEdit / Litematica | Вставка и просмотр схематиков в мире. |

### 5.3 Как превращать карту в блоки (MVP → полная версия)
**Масштаб:** 1 тайл = **2×2 блока** (коридор в 1 тайл становится шириной 2 блока, игрок 0.6×1.8 проходит).
Высоты `floorAt` в тайлах × 2. Масштаб вынеси в параметр.

1. **MVP (палитра ванильных блоков).** У каждого уникального тайла считаем средний цвет 32×32 → ближайший ванильный блок (камень, тёмный дуб, глубинный сланец, мох…). Стены (`isWallSide`) — столбы до высоты стены; пол — слой на `floorAt`; ямы — пустота; вода A1 — вода. Пишем `.schem` через `mcschematic`.
2. **Текстуры 1:1 (позже).** Генерируем ресурспак: тайлы 32×32 как текстуры 32×32 (Minecraft это поддерживает). Набор блоков известен заранее, поэтому регистрируем ограниченную палитру (≈ сотни блоков на тайлсет), без отдельного блока на каждый тайл.
3. **Декор B–E** (деревья, бочки, мебель) — как в моде: билборд-сущность или блок с плоской моделью «cross» (как цветы).

### 5.4 Персонажи и враги
- **Быстро и похоже на мод:** билборды. Свой `EntityRenderer` рисует квад с кадром из спрайт-листа (листы персонажей VX Ace: 3 кадра × 4 направления) или с картинкой врага (`Graphics/Battlers`). Логику выбора ряда по углу взгляда смотри в `sprites.js`.
- **Красиво:** 3D-модели в Blockbench + GeckoLib. Делать вручную, «по мотивам» (не трассировать чужой арт).

### 5.5 Боёвка
Мод уже превратил пошаговые бои в бои реального времени. Читать в таком порядке:
`combat.js` (общая схема: Battle Processing 301 → враги в 3D, Break = удар во время замаха → враг беззащитен, Guard = урон ×0.5, Evade = i-frames), затем `bossmoves.js` (паттерны боссов), `weapons.js`, `telegraph.js` (предупреждения об атаке), детали — в папке `combat/` (`enemies.js`, `attacks.js`, `bossacts.js`, `damage.js`...).
В Minecraft: босс — `Monster` с `Goal`'ами (или своим state machine), телеграфы — частицы, Break — флаг «уязвим» на N тиков, полоса HP — `ServerBossEvent`.
**Статы** из `Enemies.rvdata2` масштабируй: у игрока в MC 20 HP, у героя BS2 сотни и тысячи.

### 5.6 События (диалоги, переходы, костры)
- Интерпретатор событий в моде (`interpreter.js`) — порт `Game_Interpreter` VX Ace. Полный перенос в MC — огромная работа, в MVP его не делаем.
- MVP: Transfer Player → блок-портал/табличка; костёр → кастомный блок (точка возрождения + телепорт между кострами); NPC → сущность с простым экраном диалога (текст из события, включая контент 18+).

## 6. Порядок работы (фазы)
1. **Экстрактор** — ✅ готов, см. п. 4.1 (`tools/export-map.mjs`): папка игры → `out/maps/MapNNN.json` + теплокарта высот + 2D-рендер. Проверка: сравнить теплокарту с 2D и со скриншотами VR-мода.
2. **Конвертер в `.schem`** (Python): одна стартовая локация (Nameless Forest / Hanover из скриншотов мода). Проверка: вставить через WorldEdit, пройти ногами.
3. **Мод-скелет** (NeoForge 26.1.2): блок «костёр», предмет-оружие, один моб-билборд.
4. **Один босс** с Break/Guard/Evade по `bossmoves.js`.
5. Масштабирование: остальные карты, переходы, измерение «Wonderland» (data-driven dimension JSON).

## 7. Правила для Claude в этом репозитории
- `gamedata/` — только для чтения, ничего в ней не меняй. В репозитории лежит: `Data/` (все `MapNNN.rvdata2`, базы, `Scripts.rvdata2`), `Graphics/` без `Pictures` (Tilesets, Battlers, Characters, Parallaxes, Battlebacks1, Animations, System, Faces) и `Data_v2.3.zip` (патч данных DLC). Это русский фанатский перевод BS2 v2.3 + DLC, поэтому часть текстов в событиях на русском — это нормально, ничего не переводи обратно. `vendor/bs2vr/` — исходники VR-мода, тоже только для чтения. `gamedata/` и `vendor/` **не** удалять и не добавлять в `.gitignore` (кроме явно перечисленного ниже): репозиторий приватный, и облачной сессии нужны эти файлы. RTP RPG Maker VX Ace (тайлсеты `Outside_*`, `Inside_*`, `Dungeon_*`, `World_*`, их рисуют 216 из 410 карт) в игру не входит: если пользователь его загрузит, место — `gamedata/RTP/` (та же структура `Graphics/Tilesets/...`).
- **`gamedata/Graphics/Pictures/` намеренно не в git** (332 МБ CG, включая 18+, плюс лицензия мода запрещает распространять файлы игры). Она лежит только на компьютере пользователя. Если облачной сессии понадобится конкретная картинка оттуда, попроси пользователя загрузить именно этот файл — не пытайся её восстановить из git, там её нет.
- Вывод экстрактора (`out/`, `extracted/`, `*.schem`, `schematics/`) — в `.gitignore`. Если репозиторий когда-нибудь станет публичным, `gamedata/` должна исчезнуть из всей истории: проще создать новый публичный репозиторий только с кодом.
- Среда: облачная сессия Claude Code (Linux). Java 25 лежит в `/opt/jdk-25` (её ставит setup-скрипт окружения, `JAVA_HOME` уже выставлен). **`java` в `PATH` — системная 21**: для инструментов, которые зовут просто `java`, ставь `PATH=/opt/jdk-25/bin:$PATH`. Сеть: закрыты `cdn.modrinth.com`, `docs.neoforged.net`, `docs.fabricmc.net` (allowlist окружения меняет только пользователь). Игру тут запустить нельзя: проверяй сборкой, GameTest'ами и `runServer`, а клиент проверяет пользователь на своём Windows-ПК.
- Работай веткой и PR. После каждой фазы: `./gradlew build` проходит, в PR есть описание «что проверить в игре».
- Состояние работы между сессиями — в `PROGRESS.md` (что сделано, что сломано, что дальше). Начинай сессию с него.
- Сборку `.jar` для пользователя делает GitHub Actions (`.github/workflows/build.yml`) и выкладывает её как artifact.
- В сборку мода (jar) не класть ничего, что извлечено из игры. Есть два чистых варианта: (а) мод при первом запуске сам читает папку игры пользователя и генерирует структуры и ресурспак локально, как VR-мод; (б) только свои ассеты «по мотивам».
- Перед любым API Minecraft смотри исходник нужной версии (MCP-сервер `minecraft-dev`/`mcdev`, см. `.mcp.json`), а не память: API между 1.20, 1.21 и 26.x сильно отличается.
- MCP-серверы из `.mcp.json`: `minecraft-dev` (декомпиляция, поиск по исходникам MC, проверка mixin'ов; первая декомпиляция версии ~1.5 мин, вызов может упасть по тайм-ауту 60 с — повторить), `mcdev` (исходники + callgraph; один раз выполнить `PATH=/opt/jdk-25/bin:$PATH npx -y mcdev-mcp init -v 26.1.2`). **Callgraph у `mcdev` не собирается** (баг `java-callgraph2` 4.2.0: в коммите нет нужных классов) → `mc_find_refs` недоступен, поиск через `mc_search`/`minecraft-dev`. `mcmodding-docs` убран: его база качается с GitHub Releases, а GitHub-прокси облачной сессии пускает только в этот репозиторий. Кеши серверов (`~/.cache`, `~/.config`) живут только в текущем контейнере.
- Сборка и тесты: `./gradlew build`, `./gradlew runClient`, `./gradlew runData` (генерация моделей и рецептов), GameTest — для проверок логики босса.
- Контент 18+: перенос из `gamedata/` (данные, CG, тексты, ветки диалогов) делается полностью, без искусственного выкидывания сцен; ассеты копируются как файлы. Создание нового явного контента (дописывание H-текстов, генерация откровенных изображений) не входит в задачи Claude — такое пользователь пишет сам или берёт из файлов игры.
- Публикация: NSFW-сборку не выкладывать на CurseForge/Modrinth (там это против правил). Для публичного релиза делается отдельная версия без 18+ контента, а полная сборка остаётся приватной/локальной. Уточняй у пользователя, какую версию собирать, если это не задано в задаче.
- При публикации на Modrinth включить disclosure «Contains AI-generated content» (правило с 13.08.2026), если код писал ИИ.
- Пользователь ведёт проект на Windows: пути и команды давай под PowerShell/`gradlew.bat`, если не сказано иное.

## 8. Ссылки
- Мод: https://github.com/Lobewarms/BLACKSOULS2_VR-release · форк: https://github.com/dimasma0305/BLACKSOULS2_VR-release · видео: https://www.youtube.com/watch?v=J8WaV70g5cc
- Fabric 26.1: https://fabricmc.net/2026/03/14/261.html · https://docs.fabricmc.net/develop/porting/
- NeoForge: https://docs.neoforged.net · миграция 1.21.11→26.1 (primer ChampionAsh5357)
- GeckoLib: https://modrinth.com/mod/geckolib · вики GeckoLib на GitHub
- RPG Maker: https://github.com/xi/rpg-extract · https://pypi.org/project/rubymarshal/
- Схематики: https://pypi.org/project/mcschematic/ · https://github.com/FredAdiv/nbt-structure-utils
- Лор и локации BS2: https://fgguides.com/blacksouls/all-areas-in-blacksouls-ii/ (список зон и костров)
