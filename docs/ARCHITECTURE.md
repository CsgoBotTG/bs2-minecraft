# Архитектура мода bs2mc (карта кода для разработчиков и ИИ-агентов)

Сначала прочитай `AGENTS.md` (правила, команды) и `PROGRESS.md` (текущее состояние). Здесь — как устроен код.
**Держать в актуальном состоянии:** новый класс, payload, SavedData, команда или ключ конфига — строка в таблицу ниже.

## 1. Поток данных в целом

```
Копия игры у игрока / сервера (Data/*.rvdata2 или Game.rgss3a, Graphics/, Audio/) + RTP (gamedata/RTP)
 │
 ├─ tools/ (Node, на машине игрока, один раз):  voxelize-map.mjs  → out/maps/MapNNN.vox + MapNNN.json + tiles/*.png
 │       запускает настоящий код VR-мода (vendor/bs2vr) под Node и режет его 3D-сцену на блоки
 │
 ├─ сервер мода (Java):  data/ читает .rvdata2 напрямую (RubyMarshal)  →  story/ (события, флаги), entity/ (враги),
 │       map/ (строит карты в измерении Wonderland из .vox), rpg/ (герой, души), combat/ (бой)
 │
 └─ клиент мода (Java):  client/ читает ту же копию игры: TilePack (ресурспак тайлов), ClientVox (.vox), BattlerTextures,
         GameAudio (музыка), StoryScreen (окна сообщений), HUD; связь с сервером — net/*Payload
```
В jar мода нет ничего из игры: всё выше читается во время работы из файлов игрока. Пути — `config/bs2mc-common.toml`
(`gameDir`, `rtpDir`, `mapsDir`), см. `Bs2Config`, `GameFiles.open` и `MapBuilder.mapsDir`. Для Node требуется распакованная Data. Клиенту нужны локальные файлы карт той же версии, что на сервере. `MapLayoutPayload` передаёт раскладку, сами `.vox` и картинки остаются на диске.

**Граница сохранения.** Уровень хранит `MapPlacements` и `EnemyRoster`. В хранилище основного мира находятся `StoryState`, `Hero`, `Tune`, `PartyDeath.Rest` и `Stains`. Флаги сюжета и сумка общие, характеристики, души, клятва и надетые вещи принадлежат герою. Личный инвентарь из CLAUDE.md §9.4 реализован лишь частично. Текущий интерпретатор, очередь событий, право ответа и активная битва находятся в памяти процесса. Возобновление сцены при входе не гарантировано. См. [аудит](AUDIT.md).

## 2. Масштаб и координаты
- 1 тайл RPG Maker = 2×2 блока (блок = 0.75 м, тайл VR-мода = 1.5 м). Высоты в `.vox` уже в блоках.
- Все карты стоят в измерении `bs2mc:wonderland` (пустота), каждая в своём месте: `MapWorld` / `MapPlacements`.
  `MapLayout` переводит клетку карты (x, y) ↔ блок мира. Игрок на картах увеличен (×1.6, `MapWorld.proportions`).
- Клетка события `(x, y)` из игры → центр блока 2x+1, 2y+1 от северо-западного угла карты.

## 3. Пакеты и классы

### Корень
| Класс | Что делает |
|---|---|
| `Bs2Mc` | Точка входа: регистрация блоков/предметов/сущностей/payload'ов, подписки на события NeoForge (тики, смерть, вход, старт сервера → `MapBuilder.prebuild`). Начинать чтение отсюда. |
| `Bs2Config` | `config/bs2mc-common.toml`: `gameDir`, `rtpDir`, `mapsDir`, `deathPenalty` (souls/none/hardcore). |

### `data/` — чтение файлов игры (парсеры доступны в JUnit, Bs2Game связан с конфигурацией мода)
| Класс | Что делает |
|---|---|
| `RubyMarshal`, `RObject`, `RTable` | Ruby Marshal 4.8 → `RObject` (класс + поля), `Table` → `RTable`. |
| `Rgss3a` | Архив `Game.rgss3a` (XOR-шифр, алгоритм в CLAUDE.md §3.1). |
| `GameFiles` | Папка игры: файл по пути, с откатом на архив и RTP. |
| `Bs2Game` | Загруженная база (`Actors`, `Enemies`, `Skills`, `States`, `System`…), кеш. |
| `EnemyData`, `SkillData`, `StateData`, `HeroData`, `TilesetData` | Удобные обёртки над записями базы. |
| `Pictures` | Мелкие операции с картинками. |
| `EnemyData.elementsMaxRate` | Стихии: удар/навык героя × сопротивление врага (особенность 11), правило VX Ace; источники особенностей героя — `Skills.sources`. |

### `map/` — карты в мире
| Класс | Что делает |
|---|---|
| `VoxMap` | Формат `.vox` (gzip, big-endian, версия 2): колонны блоков, вид каждой грани, свободные квады. Описание формата — в шапке класса. |
| `MapBuilder` | `BUILD` — версия постройки (у vox-карт в `MapLayout.tilesetId`; старая — карта перестраивается), `shutCells` — непроходимые клетки по `pass` экстрактора. Ставит карту в мир: из `.vox` (основной путь) или по клеткам JSON (старый). Ставит костры на клетки событий 篝火. `prebuild`/`tick`/`near` — карты строятся фоном по одной (чанки карты сначала грузятся асинхронно тикетами `PLAYER_LOADING`, потом постройка): сначала пролог 7 и его соседи, потом соседи (выходы) карты, где пати; карту, в которую идут раньше, строит `MapWorld.ensure` сразу. |
| `MapWorld` | Измерение Wonderland, переход пати на карту (`transfer`), пропорции игрока. `transferToStart` проверяет координаты и готовит также карту из непосредственного автоперехода (185 → 7). Команда 201 остаётся в интерпретаторе. |
| `MapLayout`, `MapPlacements` | Где стоит карта; SavedData `bs2mc:maps` со списком построенных. |
| `MapExits` | Выходы карты (Transfer Player). |
| `TilePieces` | Где на листе тайлсета четверть тайла (автотайлы VX Ace). |
| `PlayerTorch` | Невидимый блок света у головы игрока в Wonderland (как факел VR-мода). |

### `story/` — события игры (интерпретатор)
| Класс | Что делает |
|---|---|
| `Interpreter` | Порт `Game_Interpreter` VX Ace: исполняет список команд события. Каждый код — `case N ->`. Ввод числа (103) идёт клиенту как сообщение с `cancelType = NUMBER_INPUT` и «выборами» [мин, макс, цифр]; диапазон задаёт строка скрипта `set_number_range(a, b)` (прокачка у Нод, CE 35). Выборы (102) подряд — один список (`choices`, скрипт игры 選択肢拡張; `if(...)` прячет пункт), после выбранного 404 — прыжок за последний (`Frame.jumps`). Всё, что трогает мир, идёт через интерфейс `Host` (методы с default-реализацией). Предварительная проверка меток case по всем картам — `node tools/inspect/rv.mjs coverage all`. Пропуски при исполнении проверяй по логу `/bs2 eventcheck all` (A16). |
| `StoryRunner` | Запускает события (касание, кнопка R, автозапуск, параллельные страницы карт, общие события с автозапуском), одно сюжетное событие на сервер (§9.4). Реализации `Host`: `ServerHost` (основное), `ParallelHost`. Анимации (212), игровые данные (122 operand 3). |
| `StoryState` | SavedData `bs2mc:story`: переключатели, переменные, self-switch, сумка пати, мелкие флаги `flag(key)` (меню закрыто, облик актёра, таймер). Switch 20 (скрыть H) всегда false на сервере — скрытие у каждого игрока своё. |
| `StoryData` | События карт и общие события из `.rvdata2`: страницы, условия, списки команд. |
| `MapEvents`, `EventMotion` | Живые события как сущности `MapEventEntity` (`MapEvents.live(map, id)`); их маршруты движения (205/Set Move Route), 203. Огни игры (篝火/Flame/灯…) — блок `minecraft:light` у события (`light`), убирается, когда событие гаснет. |
| `PlayerRoute` | Маршрут 205 на игрока (-1): пати шагает/прыгает/поворачивается вместе по клеткам, со скоростью игры. |
| `StoryBattle` | `bossOn(map)` — идёт бой с боссом (прячет прочие события). Battle Processing (301): отряд врагов в мире, победа/поражение/побег; боевые события отряда (страницы Troop, «ход» = 6 с) и их команды врагам 331–340 (`Interpreter.Troop`). `Bs2Enemy.eventState/transform/recoverAll` — что они меняют. |
| `Symbols` | Бродячие враги-«символы» (скрипт シンボル): замечают игрока и начинают бой. |
| `StoryData.regionCalls` | Регионные события из заметки карты (`RCE:n,m,o`, скрипт リージョンイベント) — `StoryRunner.regionCall` при шаге. |
| `Bonfires` | Список костров для телепорта (скрипт 篝火移動); `is(e)` — событие-костёр (персонаж 4 листа 篝火 с командами), `lit` — зажжён ли (страница с направлением 2). |
| `StoryRunner.touchedBy` | Триггер «касание события»: событие из `EventMotion` шагнуло в клетку игрока (`EventMotion.TOUCHED`, разбирает `MapEvents.tick`). |
| `PartyDeath` | Смерть без ванильного экрана: «при смерти» в коопе (лежит 200 тиков, подъём ПКМ союзника — `use`, событие `EntityInteract`; поза `setForcedPose` + `ScreenPayload` `downed` своему клиенту; враги не берут целью), призрак, пятно душ (SavedData `bs2mc:soul_stains`), общий костёр (`bs2mc:party_rest`) и обработка вайпа. Проигрываемый бой (301 can_lose): `wipePending` держит его результат, пока пати не встала; иначе `StoryBattle.abandonAll` перед CE 11. В CE 11 выключенный switch 28 ведёт на 101, иначе обычно используются переменные 29–31. Для карты 0 предусмотрен `PartyDeath.toRest`. |
| `StoryAudio` | Музыка и фоновые звуки сейчас (чтобы новый игрок услышал то же); `routeSe` — «Play SE» (44) из маршрутов событий и героя. |
| `Ruby` | Исполнитель Ruby-строк событий (подмножество под 68 видов строк игры); незнакомый оператор уходит в `other` (старый путь). Интерфейс `World` — что строки читают/меняют. Подключён в `Interpreter` (355, 122 оп. 4, 111 тип 12). |
| `Scripts`, `GameScripts` | Строки Ruby в событиях (355), которые мод понимает; тексты скриптов игры. |

### `rpg/` — герой игрока
| Класс | Что делает |
|---|---|
| `Hero` | SavedData `bs2mc:heroes`: у каждого игрока свой актёр, уровень, EXP, души (= золото игры), снаряжение (8 слотов: оружие, щит, голова, тело, 4 кольца — `SLOT_ETYPE`), постоянные прибавки `plus` (цветные души), фляги. Параметры = кривые класса + снаряжение (`params`). Опыт по формуле VX Ace. Тик выдаёт меч, синхронизирует HUD, клятва (`partner`, дух → актёр базы, `pledge/forsake/spiritAdded`, `pharmacology`). |
| `Skills` | Навыки героя: список (класс/уровень, особенность 43, 318), меню V (MenuPayload "skills"), MP и перезарядка, приём на клинке (`takeArmed` в `Bs2Enemy.hurtServer`), заклинание по цели (`Bs2Enemy.skillHit`), на себя (`Menus.use`). |
| `Menus` | Магазин (302, покупка за души) и меню героя (B): снаряжение, сумка, предметы. Сервер шлёт `MenuPayload`, клиент отвечает `MenuPickPayload`. |
| `Synthesis` | Улучшение оружия (сцена синтеза игры): рецепты из скрипта игры, включаются Ruby `*_recipe_switch_on` (флаги `StoryState`), экран `MenuPayload "synth"`. |

### `combat/` — боёвка реального времени (порт VR-мода)
| Класс | Что делает |
|---|---|
| `PlayerCombat` | Сторона игрока на сервере: выносливость, блок (Guard ×0.5, идеальный блок), Evade (i-frames), Break. |
| `Tune` | Множители баланса для плейтеста (`/bs2 tune`), SavedData `bs2mc:tune`; читаются в `Bs2Enemy.applyHp/moveSpeed/hurtServer`, `EnemyCombatGoal` (замах), `PlayerCombat.hurt`. |
| `Moves` | Навык врага из базы → удар в реальном времени (форма зоны, замах, урон). |
| `BossMoves` | Свои приёмы боссов VR-мода (`skilljudge.js` bossFamily по номерам навыков `bs2ids.js`, `bossacts.js`/`bossmoves.js`): рывок, прыжок, землетрясение, дыхание, крест/пентаграмма, дождь, решётка, полосы, звезда лучей, сфера издалека, цепь телепортов, шахматы… — набор зон с задержками (`Part.at`), движение босса (`Motion`). В `EnemyCombatGoal.beginMove/moveTick/strikePart`; между приёмами 2.5–5 с (`Bs2Enemy.nextMove`). |
| `AttackZone`, `TelegraphData` | Зона удара на полу и её данные для клиента; `TelegraphData.LIST_SERIALIZER` — зоны приёма босса (`Bs2Enemy.parts()`, у каждой свой тик удара). |
| `Groggy` | Шкала оглушения (VR `combat/damage.js`). |
| `Formula` | Формулы урона игры (`a.atk * 4 - b.def * 2`). |
| `PlayerStates` | Состояния на игроке (яд, кровотечение…). |

### `entity/`
| Класс | Что делает |
|---|---|
| `Bs2Enemy` | Любой из 601 врага игры: статы из базы, HP-полоса, Break, фазы босса, арена с туманом, награда из базы при смерти (EXP у врагов BS2 равен 0, души меняются на опыт у Нод). |
| `EnemyCombatGoal` | ИИ врага (VR `combat/enemies.js`): подойти, выбрать действие, замах, удар. |
| `Bs2Enemy.selfBuff` | Навык врага на себя (стиль BUFF): состояния на время (`buffs`), их ставки параметров в `params()`; 33/135 — без Break (`unbreakableNow`). |
| `EnemyRoster` | SavedData `bs2mc:enemies`: где чей «дом»; возрождение после отдыха у костра. |
| `MapEventEntity` | Событие игры на карте (человек, дверь, сундук) — билборд со спрайтом. |
| `AnimEntity` | Анимация игры (Show Animation 212) в мире: id и размер; сервер убирает её по окончании, клиент рисует (`AnimRenderer`). Не сохраняется. |

### `block/`, `item/`, `command/`, `dev/`, `test/`
| Класс | Что делает |
|---|---|
| `TileBlock` | Блок карты; вид рисует `client/TileModel`. |
| `StandeeBlock` | Стоячая картинка (деревья, столбы); твёрдая (`SOLID`) только над клетками, куда в игре не пройти. |
| `ShutBlock` | Невидимая стена `bs2mc:shut` над непроходимыми клетками (`MapBuilder.SHUT` блоков): коллизия есть, обводки и попадания нет. |
| `BonfireBlock` | Костёр: отдых (лечение, состояния, точка возрождения, враги назад, костёр пати) + событие костра игры. |
| `KnightSwordItem` | Меч: удар ЛКМ, блок ПКМ. |
| `Bs2Commands` | `/bs2` и `/bs2 help` (управление для всех), `/bs2 story` (где стоит идущее событие), `/bs2 build all` (все карты в очередь), `/bs2 game, enemies, enemy <id> [boss], build, enter, reload, newgame, hero, menu, souls, item, use, skill, tune, anim, effect, rubycheck, eventcheck, switch, var`. |
| `/bs2 newgame [confirm]` | Операторская команда. При занятом StoryRunner отказ. `StoryState.beginNewGame` проверяет старые данные, включая сумку. Только после успешного переноса очищается общее состояние, добавляется `flag("started")` в существующем поле names, сбрасываются StoryRunner и MapEvents. Герои сохраняются. |
| `story/EventCheck` | Для `/bs2 eventcheck`: страницы карт вхолостую (черновой `StoryState`), исключения/зависания/пропуски по видам (`Interpreter.skippedKinds`). |
| `story/RubyCheck` | Для `/bs2 rubycheck`: все Ruby-строки игры вхолостую через `Ruby`, список того, что не исполняется. |
| `DevShot`, `DevShotClient` | Только при `-Dbs2mc.devShot=true` (`runClientShot`, `tools/dev/shot.sh`): скриншоты без игрока. |
| `Bs2McGameTests` | GameTest'ы (`runGameTestServer`), регистрация через `RegisterGameTestsEvent`. `new_game_safe_restart` проверяет отказ, подтверждение, повтор и сохранение признака старта через NBT на отдельном StoryState без игровых ресурсов. |

### `net/` — сеть (payload = пакет сервер↔клиент)
| Payload | Направление | Зачем |
|---|---|---|
| `StoryPayload` | S→C | окно сообщения / выборы |
| `StoryInputPayload` | C→S | кнопка R, ответ на выбор |
| `StoryHintPayload` | S→C | подсказка «[R] осмотреть» |
| `ScreenPayload` | S→C | затемнение, тон, вспышка, тряска, картинки |
| `AudioPayload` | S→C | музыка и звуки игры |
| `MapLayoutPayload` | S→C | какие карты построены где |
| `TravelPayload` / `TravelPickPayload` | S→C / C→S | телепорт между кострами |
| `MenuPayload` / `MenuPickPayload` | S→C / C→S | магазин, меню героя |
| `HeroPayload` | S→C | HUD героя (уровень, HP, души, фляги) |
| `UseItemPayload` | C→S | фляга (G) |
| `EvadePayload` | C→S | уворот |
| `StaminaPayload`, `StatesPayload` | S→C | выносливость, состояния |

Регистрация всех — в `EvadePayload.register`.

### `client/`
| Класс | Что делает |
|---|---|
| `Bs2McClient` | Клиентская точка входа: рендереры, клавиши, слои HUD. |
| `TilePack`, `TileModel`, `ClientVox`, `ClientMaps` | Ресурспак из тайлов игры; модель блока по `.vox`; кеш квадов. |
| `StoryScreen` | Окно сообщения внизу экрана (лицо, текст, `\C[n]`, выборы). |
| `MenuScreen`, `TravelScreen` | Меню списком; список костров. |
| `ScreenFx` | Эффекты экрана (затемнение, тряска камеры, CG). |
| `TilePack` (детализация) | `tileDetail` (`Bs2ClientConfig`): при большой игре картинки карт уменьшаются вдвое при копировании в пак (`copyHalf`), метка `detail.txt`. |
| `Atmosphere` | Пыль и пепел в воздухе Wonderland вокруг игрока (клиентские частицы). |
| `AnimRenderer` | Анимации игры (Data/Animations) на сущности `AnimEntity`: ячейки кадров лицом к камере, обычное/аддитивное смешивание. |
| `GameAudio` | Музыка/звуки из файлов игры (глушит музыку MC: `SelectMusicEvent` в Wonderland, сброс громкости категории MUSIC после её затухания); `.ogg` — через MC, `.wav` — свой `WavStream` (Java Sound → PCM16). |
| `StatesHud` | Состояния + панель героя (слева снизу). |
| `Bs2EnemyRenderer`, `BattlerTextures`, `MapEventRenderer` | Враги и события как билборды. `BattlerTextures.CharInfo` — по пикселям листа: пустые строки под рисунком (стоять на нижнем пикселе) и «4 ряда = один персонаж»; `MapEventRenderer.layMode` — стоять/лежать по текущей странице (`MapEventEntity.look`: биты priority/through/moving/posed/corpse/note); `corpse` — откинут на пол, `note` (надпись на полу с текстом) светится. |
| `Telegraph`, `FogWall` | Зоны ударов на полу, туман арены. |
| `TalkKey` (R), `EvadeKey` (Alt), `FlaskKey` (G) | Клавиши. |
| `ThreatHud` | Слой HUD: стрелка у края экрана на замах врага, задевающий игрока, вне взгляда (телеграф и `parts`). |
| `QuickSkillHud` | Быстрый навык (как «настроенное заклинание» souls): Z — применить, X — следующий (Shift — предыдущий); панель справа от хотбара. Сервер: `Skills.quick/cycle/castQuick/sendQuick` (`ScreenPayload` `quickskill`, `MenuPickPayload` `skillcast`/`skillnext`), выбор хранится в persistent data `bs2mc_quick_skill`. |
| `Bs2ClientConfig` | `config/bs2mc-client.toml`: `hideAdultScenes` и т. п. |

## 4. Приёмы, принятые в коде
- **Payload только если у клиента есть канал:** `player.connection.hasChannel(TYPE)` — у тестовых игроков GameTest его
  нет, без проверки сервер тестов падает («may not be sent to the client»).
- **SavedData** (данные, сохраняемые с миром): `SavedDataType` + `Codec`, достаётся из `getDataStorage()` соответствующего уровня;
  после изменения `setDirty()`. Пример — `rpg/Hero`.
- **Новые команды интерпретатора:** `case N ->` в `Interpreter`, мировые действия — новый default-метод в `Host`,
  реализация в `StoryRunner.ServerHost` (и `ParallelHost`, если нужно в параллельных событиях).
- **Тексты игроку** — `Component.translatable("message.bs2mc.x")` + ключ в `ru_ru.json` и `en_us.json`.
- **Тексты игры** (диалоги, названия) берутся из базы как есть (русский фанатский перевод) — не переводить.
- Комментарии в коде по-английски, объясняют «почему»; ссылки на исходник VR-мода/игры (`combat/enemies.js`, CE 11).

## 5. Исходники Minecraft / NeoForge (не гадать по памяти)
[Пути, поиск и чтение исходников](CODEX-CLOUD.md). Для 26.1.2 используй `Identifier`, `CompoundTag.getIntOr`, состояния рендеринга сущностей. GeckoLib в сборку не подключена.

## 6. Грабли
- Списки в пакетах (`ByteBufCodecs.list(n)`) — с запасом на всю игру: на 257-й карте `MapLayoutPayload` (лимит был 256) выкидывал игрока.
  Карты клиенту: при входе все (`MapLayoutPayload.all`), потом по одной; у vox-карт без тайлов, высоты — малыми числами.
- Синхронный `level.getChunk` сотен чанков за один тик — OutOfMemory (чанки не выгружаются); строить по одной карте, бюджет работы внутри тика ещё нужен.
- Маршрут события «ждать завершения» в сцене блокировал игрок на пути — сюжет «занят» навсегда, символы-враги стоят.
  `EventMotion.BLOCKED_TICKS`: через 3 с шаг делается насквозь. В логе — «stuck for a minute at …», в игре — `/bs2 story`.
- Два квада в одной плоскости (лицо и «изнанка») у `entityCutout` (он без отсечения граней) мерцают — рисовать одну грань.
- Биом чанка сохраняется в мире: смена биома Wonderland (чёрное небо) видна только в новых чанках/мирах.
- В облачном `mod/run/options.txt` должно быть `onboardAccessibility:false`, иначе `runClientShot` ждёт экран доступности.
- Проверки видимости (`level.clip`) — `ClipContext.Block.OUTLINE`: невидимые стены `bs2mc:shut` не закрывают обзор.
- Проверяй `java`, `javac` и JVM Gradle. В Codex Cloud путь задаёт окружение, требуется JDK 25.
- Русский текст в выводе Node/Java без `LC_ALL=C.UTF-8` превращается в `?`.
- Атласы VR-мода под Node — только через `tools/lib/atlas-fix.mjs` (баг ленивого `drawImage` в `@napi-rs/canvas`).
- Если VR-мод обновится — сверить `tools/lib/mapstate.mjs` с `mapbuild.js`/`mapmesh.js`.
- Тестовый мир (`runClientShot`) — творческий режим: смерть там ванильная, перед проверкой смерти `gamemode adventure`.
- GameTest'ы `lob_lands_where_player_stood`, `boss_arena_fog` нестабильны по времени.
- В атлас попадают все установленные .vox. Порог auto в `TilePack.voxPictures` — 40 млн исходных пикселей. Для слабой видеокарты используй `setup-maps.bat start` в чистом каталоге карт.
- Стартовый уровень героя — 1 (как в игре); числа боёвки подбирались под 10-й — возможен дисбаланс.
