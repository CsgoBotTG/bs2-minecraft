package dev.bs2mc.map;

import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.RObject;
import java.util.ArrayList;
import java.util.List;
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
