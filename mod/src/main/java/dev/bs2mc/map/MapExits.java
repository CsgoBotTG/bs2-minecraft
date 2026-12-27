package dev.bs2mc.map;

import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.RObject;
import dev.bs2mc.story.StoryData;
import dev.bs2mc.story.StoryState;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The ways off a map, read from its events in the game ({@code Data/MapNNN.rvdata2}): an event the player triggers by
 * touch (trigger 1 or 2) whose page runs Transfer Player (command 201) to a fixed place. That is where the extractor's
 * exits stop - it knows the target map but not the cell.
 */
public final class MapExits {
    /** Stepping on cell (x, y) takes the party to cell (toX, toY) of map toMap, facing dir (2 down, 4 left, 6 right, 8 up). */
    public record Exit(int x, int y, int toMap, int toX, int toY, int dir) {}

    private static final Map<Integer, List<Exit>> CACHE = new ConcurrentHashMap<>();

    private MapExits() {}

    /** Background building only. Never turn an action door, conditional branch or region
     * into a touch event. Rank each map by the closest active exit to any party member. */
    static void nearby(Map<Integer, Integer> distance, StoryState story, int map, int x, int y) {
        distance.put(map, -1);
        for (var event : StoryData.events(map)) {
            var page = story.page(map, event);
            if (page == null || page.trigger() > 2) continue;
            int steps = Math.abs(event.x() - x) + Math.abs(event.y() - y);
            collect(distance, page.list(), map, steps);
        }
        // Region strips have no corresponding map event. Cache the strip cells once per world.
        for (var exit : REGIONS.computeIfAbsent(map, MapExits::regionExits))
            distance.merge(exit.toMap(), Math.abs(exit.x() - x) + Math.abs(exit.y() - y), Math::min);
    }

    private static void collect(Map<Integer, Integer> distance, List<StoryData.Cmd> commands, int map, int steps) {
        for (var c : commands) if (c.code() == 201 && c.params().size() >= 5 && c.i(0) == 0
                && c.i(1) > 0 && c.i(1) != map) distance.merge(c.i(1), steps, Math::min);
    }

    private static final Map<Integer, List<Exit>> REGIONS = new ConcurrentHashMap<>();
    private static List<Exit> regionExits(int map) {
        var destinations = new LinkedHashMap<Integer, StoryData.Cmd>();
        for (var call : StoryData.regionCalls(map).entrySet()) {
            if (call.getValue()[1] != 0) continue;
            var common = StoryData.common(call.getValue()[0]);
            if (common == null || common.trigger() != 0) continue;
            for (var c : common.list()) if (c.code() == 201 && c.indent() == 0 && c.params().size() >= 5
                    && c.i(0) == 0 && c.i(1) > 0 && c.i(1) != map) destinations.put(call.getKey(), c);
        }
        if (destinations.isEmpty()) return List.of();
        var grid = StoryData.passage(map);
        if (grid == null) return List.of();
        var exits = new ArrayList<Exit>();
        for (int y = 0; y < grid.height(); y++) for (int x = 0; x < grid.width(); x++) {
            var c = destinations.get(StoryData.region(map, x, y));
            if (c != null) exits.add(new Exit(x, y, c.i(1), c.i(2), c.i(3), c.i(4)));
        }
        return List.copyOf(exits);
    }

    public static List<Exit> of(int mapId) {
        return CACHE.computeIfAbsent(mapId, id -> {
            GameFiles files = Bs2Game.files();
            if (files == null) return List.of();
            try {
                return load(files, id);
            } catch (Exception ex) {
                com.mojang.logging.LogUtils.getLogger().warn("BS2: no exits for map {}: {}", id, ex.toString());
                return List.of();
            }
        });
    }

    public static Exit at(int mapId, int x, int y) {
        for (Exit e : of(mapId)) if (e.x == x && e.y == y) return e;
        return null;
    }

    public static void clear() {
        CACHE.clear();
        REGIONS.clear();
    }

    /** The exits of map {@code mapId} in {@code files} (no cache). */
    public static List<Exit> load(GameFiles files, int mapId) throws java.io.IOException {
        List<Exit> out = new ArrayList<>();
        {
            if (!(files.loadData(String.format(Locale.ROOT, "Map%03d", mapId)) instanceof RObject map)) return out;
            for (Object ev : map.map("events").values()) {
                if (!(ev instanceof RObject e)) continue;
                pages:
                for (Object po : e.list("pages")) {
                    if (!(po instanceof RObject page) || (page.i("trigger") != 1 && page.i("trigger") != 2)) continue;
                    for (Object co : page.list("list")) {
                        if (!(co instanceof RObject c) || c.i("code") != 201) continue;
                        List<Object> p = c.list("parameters");
                        if (p.size() >= 5 && num(p.get(0)) == 0) {           // 0: a fixed place (1 would be variables)
                            out.add(new Exit(e.i("x"), e.i("y"), num(p.get(1)), num(p.get(2)), num(p.get(3)), num(p.get(4))));
                            break pages;
                        }
                    }
                }
            }
        }
        return out;
    }

    private static int num(Object o) {
        return o instanceof Number n ? n.intValue() : 0;
    }
}
