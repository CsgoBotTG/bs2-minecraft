package dev.bs2mc.client;

import dev.bs2mc.map.MapLayout;
import java.util.List;
import net.minecraft.client.Minecraft;

/** Client side: the maps built in the player's level, as the server last told ({@code MapLayoutPayload}). */
public final class ClientMaps {
    private static volatile List<MapLayout> maps = List.of();

    private ClientMaps() {}

    /**
     * The maps the server told: all of them ({@code all}: chunks already drawn are drawn again with their tiles), or
     * one more built (only its own chunks are drawn again).
     */
    public static void set(List<MapLayout> m, boolean all) {
        Minecraft mc = Minecraft.getInstance();
        if (all) {
            maps = List.copyOf(m);
            mc.execute(() -> {
                if (mc.levelRenderer != null) mc.levelRenderer.allChanged();
            });
            return;
        }
        java.util.ArrayList<MapLayout> now = new java.util.ArrayList<>(maps);
        for (MapLayout add : m) {
            now.removeIf(old -> old.mapId() == add.mapId());
            now.add(add);
        }
        maps = List.copyOf(now);
        mc.execute(() -> {
            if (mc.levelRenderer == null || mc.level == null) return;
            for (MapLayout add : m)
                mc.levelRenderer.setBlocksDirty(add.ox(), mc.level.getMinY(), add.oz(),
                        add.ox() + add.width() * MapLayout.BLOCKS, mc.level.getMaxY(), add.oz() + add.height() * MapLayout.BLOCKS);
        });
    }

    /** The map under block column (x, z), or null. Called from the chunk builder's threads: reads one snapshot. */
    public static MapLayout at(int x, int z) {
        for (MapLayout m : maps) if (m.covers(x, z)) return m;
        return null;
    }

    /** Map {@code mapId} if it is in the player's level, or null. */
    public static MapLayout find(int mapId) {
        for (MapLayout m : maps) if (m.mapId() == mapId) return m;
        return null;
    }
}
