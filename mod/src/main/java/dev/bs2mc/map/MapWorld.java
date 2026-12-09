package dev.bs2mc.map;

import dev.bs2mc.Bs2Mc;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/**
 * Wonderland: an empty dimension (data/bs2mc/dimension/wonderland.json, void, no terrain) where the game's maps stand,
 * each at its own place on a grid by map id, built the first time someone goes there. The party is always on one map
 * (CLAUDE.md §9.4): whoever steps on an exit takes everyone along.
 */
public final class MapWorld {
    public static final ResourceKey<Level> WONDERLAND = ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "wonderland"));
    /** Blocks between maps' corners (the biggest map of the game is well under 500 tiles = 1000 blocks). */
    static final int SPACING = 1024;
    static final int FLOOR_Y = 64;

    /** Where each player last arrived (map, cell): an exit there does not fire until they step off it. */
    private static final Map<UUID, Long> ARRIVED = new ConcurrentHashMap<>();

    private MapWorld() {}

    public static BlockPos corner(int mapId) {
        return new BlockPos((mapId % 32) * SPACING, FLOOR_Y, (mapId / 32) * SPACING);
    }

    /** The map in Wonderland, built now if it is not there yet. */
    public static MapLayout ensure(ServerLevel level, int mapId) throws IOException {
        for (MapLayout m : MapPlacements.get(level).maps()) if (m.mapId() == mapId) return m;
        return MapBuilder.build(level, mapId, corner(mapId));
    }

    /** Takes every player of the server (the party) to cell (x, y) of map {@code mapId}, facing {@code dir}. */
    public static void transfer(MinecraftServer server, int mapId, int x, int y, int dir) throws IOException {
        ServerLevel level = server.getLevel(WONDERLAND);
        if (level == null) throw new IOException("no Wonderland dimension");
        MapLayout m = ensure(level, mapId);
        int cx = Math.clamp(x, 0, m.width() - 1), cy = Math.clamp(y, 0, m.height() - 1);
        int top = m.top(cx, cy);
        if (top == MapLayout.NO_TOP) top = m.oy() - 1;
        double px = m.ox() + cx * MapLayout.BLOCKS + 1.0, pz = m.oz() + cy * MapLayout.BLOCKS + 1.0;
        float yaw = switch (dir) {               // Minecraft: 0 faces south (+z), 90 west, -90 east, 180 north
            case 4 -> 90.0F;
            case 6 -> -90.0F;
            case 8 -> 180.0F;
            default -> 0.0F;
        };
        com.mojang.logging.LogUtils.getLogger().info("BS2: party to map {} cell {},{}", mapId, cx, cy);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            p.teleportTo(level, px, top + 1.0, pz, Set.of(), yaw, 0.0F, true);
            ARRIVED.put(p.getUUID(), key(mapId, cx, cy));
        }
    }

    /** A player's tick (every 4th): on an exit cell they did not just arrive on, the party goes where it leads. */
    public static void tick(ServerPlayer player) {
        if (player.tickCount % 4 != 0 || player.level().dimension() != WONDERLAND || player.isSpectator()) return;
        ServerLevel level = (ServerLevel) player.level();
        int bx = player.getBlockX(), bz = player.getBlockZ();
        for (MapLayout m : MapPlacements.get(level).maps()) {
            if (!m.covers(bx, bz)) continue;
            int cx = m.cellX(bx), cy = m.cellY(bz);
            Long was = ARRIVED.get(player.getUUID());
            long here = key(m.mapId(), cx, cy);
            if (was != null && was == here) return;
            ARRIVED.remove(player.getUUID());
            MapExits.Exit e = MapExits.at(m.mapId(), cx, cy);
            if (e == null || !player.onGround()) return;
            try {
                transfer(level.getServer(), e.toMap(), e.toX(), e.toY(), e.dir());
            } catch (IOException ex) {
                player.sendSystemMessage(Component.translatable("command.bs2mc.no_map", e.toMap()));
                ARRIVED.put(player.getUUID(), here);                   // not again every 4 ticks
            }
            return;
        }
    }

    private static long key(int mapId, int x, int y) {
        return ((long) mapId << 40) | ((long) x << 20) | y;
    }
}
