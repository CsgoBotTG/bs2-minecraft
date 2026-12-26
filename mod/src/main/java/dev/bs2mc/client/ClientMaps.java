package dev.bs2mc.client;

import dev.bs2mc.map.MapLayout;
import static dev.bs2mc.map.MapWorld.COLUMNS;
import static dev.bs2mc.map.MapWorld.SPACING;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.SectionPos;

/** Client side: the maps built in the player's level, as the server last told ({@code MapLayoutPayload}). */
public final class ClientMaps {
    private static volatile Index maps = new Index(List.of());

    private ClientMaps() {}

    /** Drop the disconnected server's placements without scheduling any more chunk work. */
    static void clear() {
        maps = new Index(List.of());
    }

    /**
     * The maps the server told: all of them ({@code all}: chunks already drawn are drawn again with their tiles), or
     * one more built (only its own chunks are drawn again).
     */
    public static void set(List<MapLayout> m, boolean all) {
        Minecraft mc = Minecraft.getInstance();
        if (all) {
            maps = new Index(m);
            mc.execute(() -> {
                if (mc.levelRenderer != null) mc.levelRenderer.allChanged();
            });
            return;
        }
        java.util.ArrayList<MapLayout> now = new java.util.ArrayList<>(maps.all);
        for (MapLayout add : m) {
            now.removeIf(old -> old.mapId() == add.mapId());
            now.add(add);
        }
        maps = new Index(now);
        mc.execute(() -> {
            if (mc.levelRenderer == null || mc.level == null) return;
            for (MapLayout add : m)
                invalidate(add, mc.level.getMinY(), mc.level.getMaxY(), mc.levelRenderer::setSectionDirty);
        });
    }

    interface Dirty {
        void mark(int x, int y, int z);
    }

    // LevelRenderer.setBlocksDirty expands by one block, then repeats the same
    // setSectionDirty call up to 4096 times per section. Keep its exact border.
    static void invalidate(MapLayout map, int minY, int maxY, Dirty mark) {
        int x0 = SectionPos.blockToSectionCoord(map.ox() - 1);
        int x1 = SectionPos.blockToSectionCoord(map.ox() + map.width() * MapLayout.BLOCKS + 1);
        int z0 = SectionPos.blockToSectionCoord(map.oz() - 1);
        int z1 = SectionPos.blockToSectionCoord(map.oz() + map.height() * MapLayout.BLOCKS + 1);
        int y0 = SectionPos.blockToSectionCoord(minY - 1);
        int y1 = SectionPos.blockToSectionCoord(maxY + 1);
        for (int z = z0; z <= z1; z++)
            for (int x = x0; x <= x1; x++)
                for (int y = y0; y <= y1; y++) mark.mark(x, y, z);
    }

    /** One immutable lookup snapshot for the render thread and concurrent chunk builders. */
    static final class Index {
        private final List<MapLayout> all;
        private final MapLayout[] slots;

        Index(List<MapLayout> layouts) {
            all = List.copyOf(layouts);
            int last = -1;
            for (var m : all) {
                int id = m.mapId();
                // Respect the coordinates supplied by the server, including old and
                // custom placements that don't use MapWorld.corner's regular grid.
                if (id < 0 || id >= 4096 || m.ox() != (id % COLUMNS)*SPACING || m.oz() != (id / COLUMNS)*SPACING
                        || m.width() > SPACING/MapLayout.BLOCKS || m.height() > SPACING/MapLayout.BLOCKS) {
                    slots = null;
                    return;
                }
                last = Math.max(last,id);
            }
            slots = new MapLayout[last+1];
            for (var m : all) if (slots[m.mapId()] == null) slots[m.mapId()] = m;
        }

        MapLayout at(int x, int z) {
            if (slots != null) {
                if (x < 0 || z < 0 || x >= COLUMNS*SPACING) return null;
                var m = find(x/SPACING + z/SPACING*COLUMNS);
                return m != null && m.covers(x,z) ? m : null;
            }
            for (var m : all) if (m.covers(x,z)) return m;
            return null;
        }

        MapLayout find(int id) {
            if (slots != null) return id >= 0 && id < slots.length ? slots[id] : null;
            for (var m : all) if (m.mapId()==id) return m;
            return null;
        }
    }

    /** The map under block column (x, z), or null. */
    public static MapLayout at(int x, int z) { return maps.at(x,z); }

    /** Map {@code mapId} if it is in the player's level, or null. */
    public static MapLayout find(int mapId) { return maps.find(mapId); }
}
