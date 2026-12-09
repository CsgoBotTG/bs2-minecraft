package dev.bs2mc.client;

import dev.bs2mc.map.MapLayout;
import java.util.List;
import net.minecraft.client.Minecraft;

/** Client side: the maps built in the player's level, as the server last told ({@code MapLayoutPayload}). */
public final class ClientMaps {
    private static volatile List<MapLayout> maps = List.of();

    private ClientMaps() {}

    /** New maps: chunks already drawn are drawn again with their tiles. */
    public static void set(List<MapLayout> m) {
        maps = List.copyOf(m);
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.levelRenderer != null) mc.levelRenderer.allChanged();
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
