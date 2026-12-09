# PROGRESS — BS2 → Minecraft

Короткий журнал состояния. Новая сессия начинает отсюда (и с CLAUDE.md).

## Сделано
- **Фаза 0 (диагностика):** Java 25 в `/opt/jdk-25` (но `java` в PATH — 21), gamedata и vendor на месте,
  MCP `minecraft-dev` работает, `mcdev` — без callgraph, `mcmodding-docs` убран из `.mcp.json`. Подробности — CLAUDE.md §7.
- **CLAUDE.md** приведён к реальной структуре `vendor/bs2vr/` (оригинал Lobewarms, плоский `app/src/` + `mapgen/`).
- **Фаза 1 — экстрактор карт** `tools/export-map.mjs` (описание — CLAUDE.md §4.1):
  - все **410 карт** выгружаются без ошибок, ~1 мин (`--all --no-2d`);
  - результат совпадает с `buildMapView(..., analysisOnly)` самого мода поклеточно (проверено на картах 5, 33, 44, 45, 161);
  - на выходе JSON по клеткам + теплокарта высот + 2D-рендер карты для сравнения.

## Известные проблемы / нужно от пользователя
- **RTP RPG Maker VX Ace** не входит в игру, а 216 из 410 карт рисуют часть тайлов из него (`Outside_*`, `Inside_*`,
  `Dungeon_*`, `World_*`). Без него экстрактор работает (в JSON поле `missingSheets`), но эти листы не имеют картинки —
  в фазе 2 цвета таких тайлов неизвестны. Нужно: загрузить папку `Graphics/Tilesets` из установленного RTP
  (Windows: `C:\Program Files (x86)\Common Files\Enterbrain\RGSS3\RPGVXAce\Graphics\Tilesets`) в `gamedata/RTP/Graphics/Tilesets/`.
- Сеть окружения: закрыт `cdn.modrinth.com` (может понадобиться для библиотек с Modrinth Maven), закрыты сайты документации.
- `java` в PATH = 21. Обход: `PATH=/opt/jdk-25/bin:$PATH`. Починка (пользователь): в setup-скрипт окружения
  `ln -sf /opt/jdk-25/bin/java /usr/local/bin/java`.

## Дальше
- Фаза 2: `tools/to_schem.py` (JSON → .schem).
- Фаза 3: скелет мода NeoForge 26.1.2.
