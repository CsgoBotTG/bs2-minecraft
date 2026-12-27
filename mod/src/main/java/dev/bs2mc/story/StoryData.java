package dev.bs2mc.story;

import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.RObject;
import dev.bs2mc.data.RTable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * The game's events as the interpreter reads them: each map's events ({@code Data/MapNNN.rvdata2}: where they stand,
 * their pages - when a page is on, how it starts, its list of commands) and the common events
 * ({@code CommonEvents.rvdata2}). Read once from the game's files and kept.
 */
public final class StoryData {
    /** One event command: its code (101 text, 111 if, 121 switches...), how deep it is nested, its parameters. */
    public record Cmd(int code, int indent, List<Object> params) {
        public int i(int k) {
            return k < params.size() && params.get(k) instanceof Number n ? n.intValue() : 0;
        }

        public String s(int k) {
            return k < params.size() && params.get(k) instanceof String s ? s : "";
        }

        public boolean b(int k) {
            return k < params.size() && Boolean.TRUE.equals(params.get(k));
        }

        @SuppressWarnings("unchecked")
        public List<Object> list(int k) {
            return k < params.size() && params.get(k) instanceof List<?> l ? (List<Object>) l : List.of();
        }
    }

    /** When a page is on (RPG::Event::Page::Condition): every part that is valid must hold. */
    public record Cond(boolean switch1, int switch1Id, boolean switch2, int switch2Id, boolean variable, int variableId,
                       int variableValue, boolean selfSwitch, String selfSwitchCh, boolean item, int itemId,
                       boolean actor, int actorId) {}

    /**
     * A page: its condition, its picture (a character sheet, its index, direction 2/4/6/8, pattern; or a tile), how it
     * starts (trigger 0 action button, 1 player touch, 2 event touch, 3 autorun, 4 parallel), its priority (0 below
     * the player, 1 same as the player, 2 above), whether one walks through it, its commands.
     */
    public record Page(Cond cond, String characterName, int characterIndex, int direction, int pattern, int tileId,
                       int trigger, int priority, boolean through, boolean directionFix, int moveSpeed, int moveType, int moveFrequency,
                       RObject moveRoute, List<Cmd> list, boolean walkAnime, boolean stepAnime) {
        public Page(Cond cond, String characterName, int characterIndex, int direction, int pattern, int tileId,
                    int trigger, int priority, boolean through, boolean directionFix, int moveSpeed, int moveType,
                    int moveFrequency, RObject moveRoute, List<Cmd> list) {
            this(cond, characterName, characterIndex, direction, pattern, tileId, trigger, priority, through,
                    directionFix, moveSpeed, moveType, moveFrequency, moveRoute, list, true, false);
        }
    }

    public record Event(int id, String name, int x, int y, List<Page> pages) {}

    /** A common event: trigger 0 none (called), 1 autorun while switch {@code switchId} is on, 2 parallel. */
    public record Common(int id, String name, int trigger, int switchId, List<Cmd> list) {}

    /** A troop member: enemy id, place in the battle picture (x grows to the right), hidden (comes out later). */
    public record Member(int enemyId, int x, int y, boolean hidden) {}

    /** A troop (Troops.rvdata2): its members, and whether its own battle events change the music (a boss's). */
    public record Troop(int id, String name, List<Member> members, boolean ownMusic, RObject music, List<TroopPage> pages) {
        public Troop(int id, String name, List<Member> members, boolean ownMusic, RObject music) {
            this(id, name, members, ownMusic, music, List.of());
        }
    }

    /**
     * A troop's battle event page: when it runs (turn = a "turn" of 6 s here; at a turn's end; enemy {@code enemyIndex}'s
     * HP at or under {@code enemyHp}%; actor's HP at or under {@code actorHp}%; a switch) and how often ({@code span}: 0
     * once a battle, 1 once a turn, 2 whenever it holds).
     */
    public record TroopPage(boolean turnEnding, boolean turnValid, int turnA, int turnB, boolean enemyValid, int enemyIndex,
                            int enemyHp, boolean actorValid, int actorHp, boolean switchValid, int switchId, int span, List<Cmd> list) {}

    // The builder asks for events before the party enters. Keep the other map data
    // from that same decode, so arriving needs no more archive reads or Marshal trees.
    private record MapData(List<Event> events, Passage passage, Map<Integer, int[]> regions, RObject[] audio,
                           boolean throughEvents) {}

    private static final Map<Integer, MapData> MAPS = new ConcurrentHashMap<>();
    private static final Pattern REGION = Pattern.compile("RCE:(\\d+),(\\d+),(\\d+)", Pattern.CASE_INSENSITIVE);

    /**
     * Where a character can step on a map, as the game's Game_Map#passable?: the tiles of its three layers (top first)
     * with the tileset's passage flags - a "star" tile (drawn over characters) says nothing, the first other one decides.
     */
    public record Passage(int width, int height, RTable data, dev.bs2mc.data.TilesetData tileset,
                          int scrollType) {
        public Passage(int width, int height, RTable data, dev.bs2mc.data.TilesetData tileset) {
            this(width, height, data, tileset, 0);
        }

        int wrapX(int x) { return (scrollType & 2) == 0 ? x : Math.floorMod(x, width); }
        int wrapY(int y) { return (scrollType & 1) == 0 ? y : Math.floorMod(y, height); }


        /** Whether one can leave/enter cell (x, y) by its side {@code dir} (2 down, 4 left, 6 right, 8 up). */
        public boolean passable(int x, int y, int dir) {
            if (x < 0 || y < 0 || x >= width || y >= height) return false;
            int bit = (1 << (dir / 2 - 1)) & 0x0F;
            for (int z = 2; z >= 0; z--) {
                int flag = tileset.flag(data.get(x, y, z));
                if ((flag & 0x10) != 0) continue;
                if ((flag & bit) == 0) return true;
                if ((flag & bit) == bit) return false;
            }
            return false;
        }

        public boolean inside(int x, int y) {
            return x >= 0 && y >= 0 && x < width && y < height;
        }
    }

    /** Map {@code mapId}'s passage (null without the game, the map or its tileset). */
    public static Passage passage(int mapId) {
        return mapData(mapId).passage();
    }

    private static MapData mapData(int mapId) {
        return MAPS.computeIfAbsent(mapId, StoryData::loadMap);
    }

    private static MapData loadMap(int id) {
        GameFiles files = Bs2Game.files();
        try {
            if (files != null && files.loadData(String.format(Locale.ROOT, "Map%03d", id)) instanceof RObject map) {
                List<Event> events = new ArrayList<>();
                for (Object o : map.map("events").values()) if (o instanceof RObject e) events.add(event(e));
                events.sort((a, b) -> Integer.compare(a.id(), b.id()));
                RTable data = map.table("data");
                var tiles = data == null ? null : Bs2Game.tileset(map.i("tileset_id"));
                Passage passage = tiles == null ? null
                        : new Passage(map.i("width"), map.i("height"), data, tiles, map.i("scroll_type"));
                RObject[] audio = {map.b("autoplay_bgm") ? map.o("bgm") : null,
                        map.b("autoplay_bgs") ? map.o("bgs") : null};
                String note = map.s("note");
                return new MapData(List.copyOf(events), passage, parseRegions(note), audio, note.contains("<イベント通過>"));
            }
        } catch (Exception ex) {
            com.mojang.logging.LogUtils.getLogger().warn("BS2: no data for map {}: {}", id, ex.toString());
        }
        return new MapData(List.of(), null, Map.of(), new RObject[2], false);
    }

    private static volatile List<Common> commons;
    private static volatile List<String> actorNames;
    private static volatile List<Troop> troops;
    private static volatile String battleBgm;

    private StoryData() {}

    public static void clear() {
        MAPS.clear();
        Symbols.clear();
        dev.bs2mc.entity.SpriteScale.clear();
        GameScripts.clear();
        speakers = null;
        dev.bs2mc.rpg.Synthesis.clear();
        Bonfires.clear();
        commons = null;
        actorNames = null;
        troops = null;
        battleBgm = null;
        SYSTEM_AUDIO.clear();
    }

    /** The events of map {@code mapId} (empty without the game or the map). */
    public static List<Event> events(int mapId) {
        return mapData(mapId).events();
    }

    public static Event event(int mapId, int eventId) {
        var events = events(mapId);
        int lo = 0, hi = events.size() - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            Event e = events.get(mid);
            if (e.id() == eventId) return e;
            if (e.id() < eventId) lo = mid + 1;
            else hi = mid - 1;
        }
        return null;
    }

    /** All common events, index = id (index 0 and gaps null). */
    public static List<Common> commons() {
        List<Common> c = commons;
        if (c != null) return c;
        List<Common> out = new ArrayList<>();
        GameFiles files = Bs2Game.files();
        if (files != null) {
            try {
                if (files.loadData("CommonEvents") instanceof List<?> raw)
                    for (Object o : raw) out.add(o instanceof RObject ce
                            ? new Common(ce.i("id"), ce.s("name"), ce.i("trigger"), ce.i("switch_id"), cmds(ce.list("list"))) : null);
            } catch (Exception ex) {
                com.mojang.logging.LogUtils.getLogger().warn("BS2: no common events: {}", ex.toString());
            }
        }
        commons = c = java.util.Collections.unmodifiableList(out);
        return c;
    }

    public static Common common(int id) {
        List<Common> all = commons();
        return id > 0 && id < all.size() ? all.get(id) : null;
    }

    public static Troop troop(int id) {
        List<Troop> all = troops;
        if (all == null) {
            all = new ArrayList<>();
            GameFiles files = Bs2Game.files();
            if (files != null) {
                try {
                    if (files.loadData("Troops") instanceof List<?> raw)
                        for (Object o : raw) {
                            if (!(o instanceof RObject t)) { all.add(null); continue; }
                            List<Member> members = new ArrayList<>();
                            for (Object mo : t.list("members"))
                                if (mo instanceof RObject m) members.add(new Member(m.i("enemy_id"), m.i("x"), m.i("y"), m.b("hidden")));
                            boolean music = false;
                            RObject bgm = null;                     // (the first music its battle events play: a boss's)
                            for (Object po : t.list("pages"))
                                if (po instanceof RObject pg) for (Object co : pg.list("list"))
                                    if (co instanceof RObject c && (c.i("code") == 241 || c.i("code") == 132)) {
                                        music = true;
                                        if (bgm == null && c.list("parameters").size() > 0 && c.list("parameters").get(0) instanceof RObject b) bgm = b;
                                    }
                            List<TroopPage> pages = new ArrayList<>();
                            for (Object po : t.list("pages"))
                                if (po instanceof RObject pg && pg.get("condition") instanceof RObject k)
                                    pages.add(new TroopPage(k.b("turn_ending"), k.b("turn_valid"), k.i("turn_a"), k.i("turn_b"),
                                            k.b("enemy_valid"), k.i("enemy_index"), k.i("enemy_hp"), k.b("actor_valid"), k.i("actor_hp"),
                                            k.b("switch_valid"), k.i("switch_id"), pg.i("span"), cmds(pg.list("list"))));
                            all.add(new Troop(t.i("id"), t.s("name"), List.copyOf(members), music, bgm, List.copyOf(pages)));
                        }
                } catch (Exception ex) {
                    com.mojang.logging.LogUtils.getLogger().warn("BS2: no troops: {}", ex.toString());
                }
            }
            troops = all = java.util.Collections.unmodifiableList(all);
        }
        return id > 0 && id < all.size() ? all.get(id) : null;
    }

    /** The game's usual battle music (System.rvdata2): an event choosing another just before a fight makes it a boss's. */
    public static String battleBgm() {
        String b = battleBgm;
        if (b == null) {
            b = "";
            GameFiles files = Bs2Game.files();
            try {
                if (files != null && files.loadData("System") instanceof RObject sys && sys.o("battle_bgm") != null)
                    b = sys.o("battle_bgm").s("name");
            } catch (Exception ignored) {
                // no system data: every chosen music counts
            }
            battleBgm = b;
        }
        return b;
    }

    private static final Map<String, java.util.Optional<RObject>> SYSTEM_AUDIO = new ConcurrentHashMap<>();

    /** Where a new game begins (System.rvdata2): {map, x, y}, or null without the game. */
    public static int[] start() {
        GameFiles files = Bs2Game.files();
        try {
            if (files != null && files.loadData("System") instanceof RObject sys)
                return new int[] {sys.i("start_map_id"), sys.i("start_x"), sys.i("start_y")};
        } catch (Exception ignored) {
            // no system data
        }
        return null;
    }

    /** A sound of System.rvdata2 ("battle_bgm", "battle_end_me"...): an RPG::AudioFile, or null. */
    public static RObject systemAudio(String key) {
        return SYSTEM_AUDIO.computeIfAbsent(key, k -> {
            GameFiles files = Bs2Game.files();
            try {
                if (files != null && files.loadData("System") instanceof RObject sys) return java.util.Optional.ofNullable(sys.o(k));
            } catch (Exception ignored) {
                // no system data: no such sound
            }
            return java.util.Optional.empty();
        }).orElse(null);
    }

    private static Map<Integer, int[]> parseRegions(String note) {
        Map<Integer, int[]> out = new java.util.HashMap<>();
        var m = REGION.matcher(note);
        while (m.find()) {
            try {
                out.put(Integer.parseInt(m.group(1)), new int[] {Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3))});
            } catch (NumberFormatException ignored) {
                // A malformed region must not discard the other calls or the rest of the map.
            }
        }
        return out;
    }

    /**
     * The game's script リージョンイベント: lines "RCE:region,common event,type" in the map's note - stepping into that
     * region (type 0) or standing in it (type 1) runs the common event (the prologue's floor falling in, map 97/98).
     * Region -> {common event, type}.
     */
    public static Map<Integer, int[]> regionCalls(int mapId) {
        return mapData(mapId).regions();
    }

    /** A1_EventPath: only normal-priority events block another event on tagged maps. */
    static boolean throughEvents(int mapId) {
        return mapData(mapId).throughEvents();
    }

    /** The region id of cell (x, y) of map {@code mapId} (0 without the map). */
    public static int region(int mapId, int x, int y) {
        Passage p = passage(mapId);
        return p == null ? 0 : (p.data().get(x, y, 3) >> 8) & 0xFF;
    }

    /** The music and background sound map {@code mapId} plays when the party comes ({bgm, bgs}, null where it does not). */
    public static RObject[] mapAudio(int mapId) {
        return mapData(mapId).audio();
    }

    // A1's portrait table is independent of the localized comment aliases in
    // show_name_window. Read both from the current game, including masked names.
    private record Speakers(Map<String, String> faces, Map<String, String> aliases) {
        static Speakers load() {
            var faces = new java.util.HashMap<String, String>();
            var aliases = new java.util.HashMap<String, String>();
            var table = Pattern.compile("NAME_LIST\\s*=\\s*\\{([^}]*)}");
            var pair = Pattern.compile("\"([^\"]+)\"\\s*=>\\s*\"([^\"]*)\"");
            var clause = Pattern.compile("(?:if|elsif)\\s+(name\\s*==[^\\r\\n]+)\\R\\s*name\\s*=\\s*\"([^\"]*)\"");
            var key = Pattern.compile("name\\s*==\\s*\"([^\"]+)\"");
            for (String script : GameScripts.sources()) {
                if (!script.contains("NAME_LIST")) continue;
                String src = GameScripts.withoutComments(script);
                var block = table.matcher(src);
                if (!block.find()) continue;
                var pairs = pair.matcher(block.group(1));
                while (pairs.find()) faces.put(pairs.group(1), pairs.group(2).strip());
                var clauses = clause.matcher(src);
                while (clauses.find()) {
                    var keys = key.matcher(clauses.group(1));
                    while (keys.find()) aliases.putIfAbsent(keys.group(1), clauses.group(2));
                }
            }
            return new Speakers(Map.copyOf(faces), Map.copyOf(aliases));
        }
    }

    private static volatile Speakers speakers;
    private static final Pattern ACTOR = Pattern.compile("Actor\\[(\\d{1,9})]");

    /** Resolve the label at 101 without consuming it. A restored question opens
     * at the same command and must not borrow the previous message's name. */
    static String speaker(StoryState state, List<Cmd> list, int index) {
        if (index < 0 || index >= list.size() || list.get(index).code() != 101) return "";
        var message = list.get(index);
        int end = index - 1;
        if (end >= 0 && list.get(end).code() == 213) end--; // 310/e14 shows a balloon first
        int start = end;
        while (start >= 0 && list.get(start).code() == 408) start--;
        String direct = null;
        if (start >= 0 && list.get(start).code() == 108 && list.get(start).indent() == message.indent()) {
            String command = list.get(start).s(0);
            if (command.strip().equalsIgnoreCase("ネームウィンドウ off")) return "";
            if (command.startsWith("NW名前指定")) {
                // A1 joins 408 continuations without separators (T197).
                for (int i = start + 1; i <= end; i++) command += list.get(i).s(0);
                direct = command.substring("NW名前指定".length()).strip();
                if (direct.isEmpty()) return "";
            }
        }
        String face = message.s(0);
        if (direct == null && face.isBlank()) return "";
        var names = speakers;
        if (names == null) speakers = names = Speakers.load();
        if (direct != null) return names.aliases.getOrDefault(direct, names.faces.getOrDefault(direct, direct));
        String name = names.faces.getOrDefault(face + "_" + message.i(1), names.faces.getOrDefault(face, ""));
        var actor = ACTOR.matcher(name);
        if (actor.matches()) {
            int id = Integer.parseInt(actor.group(1));
            String given = state.name(id);
            return given == null ? actorName(id) : given;
        }
        return name;
    }

    /** The name of actor {@code id} (for \N[n] in messages); "" when unknown. */
    public static String actorName(int id) {
        List<String> names = actorNames;
        if (names == null) {
            List<String> out = new ArrayList<>();
            GameFiles files = Bs2Game.files();
            if (files != null) {
                try {
                    if (files.loadData("Actors") instanceof List<?> raw)
                        for (Object o : raw) out.add(o instanceof RObject a ? a.s("name") : "");
                } catch (Exception ignored) {
                    // no names: \N[n] shows nothing
                }
            }
            actorNames = names = out;
        }
        return id > 0 && id < names.size() ? names.get(id) : "";
    }

    private static Event event(RObject e) {
        List<Page> pages = new ArrayList<>();
        for (Object po : e.list("pages")) {
            if (!(po instanceof RObject p)) continue;
            RObject c = p.o("condition"), g = p.o("graphic");
            Cond cond = c == null ? new Cond(false, 0, false, 0, false, 0, 0, false, "A", false, 0, false, 0)
                    : new Cond(c.b("switch1_valid"), c.i("switch1_id"), c.b("switch2_valid"), c.i("switch2_id"),
                    c.b("variable_valid"), c.i("variable_id"), c.i("variable_value"),
                    c.b("self_switch_valid"), c.s("self_switch_ch"), c.b("item_valid"), c.i("item_id"),
                    c.b("actor_valid"), c.i("actor_id"));
            pages.add(new Page(cond, g == null ? "" : g.s("character_name"), g == null ? 0 : g.i("character_index"),
                    g == null ? 2 : g.i("direction"), g == null ? 0 : g.i("pattern"), g == null ? 0 : g.i("tile_id"),
                    p.i("trigger"), p.i("priority_type"), p.b("through"), p.b("direction_fix"), p.get("move_speed") == null ? 3 : p.i("move_speed"), p.i("move_type"),
                    p.get("move_frequency") == null ? 3 : p.i("move_frequency"), p.o("move_route"), cmds(p.list("list")),
                    p.get("walk_anime") == null || p.b("walk_anime"), p.b("step_anime")));
        }
        return new Event(e.i("id"), e.s("name"), e.i("x"), e.i("y"), List.copyOf(pages));
    }

    static List<Cmd> cmds(List<Object> raw) {
        List<Cmd> out = new ArrayList<>(raw.size());
        for (Object o : raw)
            if (o instanceof RObject c) out.add(new Cmd(c.i("code"), c.i("indent"), c.list("parameters")));
        return List.copyOf(out);
    }
}
