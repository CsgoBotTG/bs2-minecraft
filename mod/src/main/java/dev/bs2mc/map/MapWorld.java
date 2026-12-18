package dev.bs2mc.map;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.diagnostics.PerformanceLog;
import dev.bs2mc.net.ScreenPayload;
import dev.bs2mc.story.StoryData;
import dev.bs2mc.story.StoryState;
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
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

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
    private static final Map<UUID, Long> WALKED = new ConcurrentHashMap<>();

    private MapWorld() {}

    public static BlockPos corner(int mapId) {
        return new BlockPos((mapId % 32) * SPACING, FLOOR_Y, (mapId / 32) * SPACING);
    }

    /** The map in Wonderland, built now if it is not there yet. */
    public static MapLayout ensure(ServerLevel level, int mapId) throws IOException {
        for (MapLayout m : MapPlacements.get(level).maps()) if (m.mapId() == mapId && MapBuilder.current(m)) return m;
        long started = PerformanceLog.active() ? System.nanoTime() : 0;
        PerformanceLog.record("map_build_begin", "map=%d", mapId);
        boolean built = false;
        try {
            MapLayout layout = MapBuilder.build(level, mapId, corner(mapId));
            built = true;
            return layout;
        } finally {
            if (started != 0) PerformanceLog.record("map_build_end", "map=%d built=%s elapsed_ms=%d",
                    mapId, built, (System.nanoTime() - started) / 1_000_000);
        }
    }

    /** The opening map can be empty space: its autorun fades out and transfers to the real prologue. */
    public static void transferToStart(MinecraftServer server, int mapId, int x, int y) throws IOException {
        ServerLevel level = server.getLevel(WONDERLAND);
        if (level == null) throw new IOException("no Wonderland dimension");
        if (server.getPlayerList().getPlayers().stream().noneMatch(p -> !p.isSpectator()))
            throw new IOException("no active players");
        MapLayout start = ensure(level, mapId);
        if (!start.inside(x, y)) throw new IOException("invalid start cell on map " + mapId);
        StoryData.Cmd next = openingTransfer(mapId);
        if (next != null) {
            MapLayout prologue = ensure(level, next.i(1));
            if (!prologue.inside(next.i(2), next.i(3)) || prologue.top(next.i(2), next.i(3)) == MapLayout.NO_TOP)
                throw new IOException("invalid arrival cell on map " + next.i(1));
        } else if (start.top(x, y) == MapLayout.NO_TOP) {
            throw new IOException("no opening transfer on map " + mapId);
        }
        if (!moveParty(level, start, x, y, 2)) throw new IOException("player transfer refused");
    }

    // Check only a direct, unconditional opening move. The interpreter still plays the original event.
    private static StoryData.Cmd openingTransfer(int mapId) {
        StoryState fresh = new StoryState();
        for (StoryData.Event event : StoryData.events(mapId)) {
            StoryData.Page page = fresh.page(mapId, event);
            if (page == null || page.trigger() != 3 || page.list().size() <= 1) continue;
            for (StoryData.Cmd cmd : page.list()) {
                if (cmd.code() == 221) continue; // fade out
                return cmd.code() == 201 && cmd.i(0) == 0 ? cmd : null;
            }
        }
        return null;
    }

    /** Takes every player of the server (the party) to cell (x, y) of map {@code mapId}, facing {@code dir}. */
    public static void transfer(MinecraftServer server, int mapId, int x, int y, int dir) throws IOException {
        ServerLevel level = server.getLevel(WONDERLAND);
        if (level == null) throw new IOException("no Wonderland dimension");
        if (!moveParty(level, ensure(level, mapId), x, y, dir)) throw new IOException("player transfer refused");
    }

    private static boolean moveParty(ServerLevel level, MapLayout m, int x, int y, int dir) {
        int mapId = m.mapId();
        int cx = Math.clamp(x, 0, m.width() - 1), cy = Math.clamp(y, 0, m.height() - 1);
        float yaw = switch (dir) {               // Minecraft: 0 faces south (+z), 90 west, -90 east, 180 north
            case 4 -> 90.0F;
            case 6 -> -90.0F;
            case 8 -> 180.0F;
            default -> 0.0F;
        };
        com.mojang.logging.LogUtils.getLogger().info("BS2: party to map {} cell {},{}", mapId, cx, cy);
        var players = level.getServer().getPlayerList().getPlayers();
        long started = PerformanceLog.active() ? System.nanoTime() : 0;
        boolean all = !players.isEmpty();
        for (ServerPlayer p : players) {
            if (!moveOne(p, level, m, cx, cy, dir == 0 ? p.getYRot() : yaw, dir == 0 ? p.getXRot() : 0, false)) all = false;
        }
        if (all) PartyPosition.get(level.getServer()).remember(m, cx, cy, dir == 0 ? players.getFirst().getYRot() : yaw);
        if (started != 0) PerformanceLog.record("map_transfer", "map=%d players=%d success=%s elapsed_ms=%d",
                mapId, players.size(), all, (System.nanoTime() - started) / 1_000_000);
        return all;
    }

    static boolean moveOne(ServerPlayer p, ServerLevel level, MapLayout m, int cx, int cy, float yaw, boolean requireLanding) {
        return moveOne(p, level, m, cx, cy, yaw, 0, requireLanding);
    }

    private static boolean moveOne(ServerPlayer p, ServerLevel level, MapLayout m, int cx, int cy, float yaw,
                                   float pitch, boolean requireLanding) {
        int top = m.top(cx, cy);
        if (top == MapLayout.NO_TOP) {
            if (requireLanding) return false;
            top = m.oy() - 1;
        }
        double px = m.ox() + cx * MapLayout.BLOCKS + 1.0, pz = m.oz() + cy * MapLayout.BLOCKS + 1.0;
        Vec3 at = new Vec3(px, top + 1.0, pz);
        if (requireLanding && !hasStandingRoom(p, level, at)) return false;
        if (!p.teleportTo(level, at.x, at.y, at.z, Set.of(), yaw, pitch, true)) return false;
        // The absolute teleport clears velocity. Stop the client's remaining dash impulses too,
        // including for command transfers without a fade and for a move within the same map.
        if (p.connection.hasChannel(ScreenPayload.TYPE))
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new ScreenPayload("arrived", java.util.List.of(), "", false));
        arrived(p, m, cx, cy);
        return true;
    }

    /** Test the feet and the standing body before a flying spectator returns to Adventure. */
    public static boolean hasStandingRoom(ServerPlayer player, ServerLevel level, Vec3 at) {
        BlockPos feet = BlockPos.containing(at);
        if (!level.isInWorldBounds(feet)) return false;
        var body = player.getDimensions(Pose.STANDING).makeBoundingBox(at);
        // Joining may target a camp in an unloaded chunk. Load the columns touched by the body before checking.
        int firstX = (int) Math.floor(body.minX) >> 4, lastX = (int) Math.floor(body.maxX) >> 4;
        int firstZ = (int) Math.floor(body.minZ) >> 4, lastZ = (int) Math.floor(body.maxZ) >> 4;
        for (int x = firstX; x <= lastX; x++) {
            for (int z = firstZ; z <= lastZ; z++) level.getChunk(x, z);
        }
        return !level.getBlockCollisions(player, body).iterator().hasNext()
                && level.getBlockCollisions(player, body.move(0, -0.05, 0)).iterator().hasNext();
    }

    public static void arrived(ServerPlayer p, MapLayout m, int cx, int cy) {
        SAFE.put(p.getUUID(), p.position());
        ARRIVED.put(p.getUUID(), key(m.mapId(), cx, cy));
        dev.bs2mc.story.StoryRunner.arrived(p, m, cx, cy);
        WALKED.put(p.getUUID(), key(m.mapId(), cx, cy));
    }

    public static void leave(ServerPlayer player) {
        SAFE.remove(player.getUUID());
        ARRIVED.remove(player.getUUID());
        WALKED.remove(player.getUUID());
        TOLD.remove(player.getUUID());
    }

    public static void reset() {
        SAFE.clear();
        ARRIVED.clear();
        WALKED.clear();
        TOLD.clear();
    }

    /**
     * The hero's 32 px frame is one tile tall. Keep the existing step and travel speed independent of size.
     */
    static final Identifier SIZE = Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "map_scale");
    static final double SIZE_UP = MapLayout.BLOCKS / 1.8 - 1, STEP_UP = 1.5, PACE_UP = 0.6;

    private static void proportions(ServerPlayer player, boolean on) {
        var scale = player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE);
        if (scale == null || scale.hasModifier(SIZE) == on) return;
        var mult = net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_BASE;
        var add = net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE;
        var step = player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.STEP_HEIGHT);
        var pace = player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        if (on) {
            scale.addOrUpdateTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(SIZE, SIZE_UP, mult));
            if (step != null) step.addOrUpdateTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(SIZE, STEP_UP, add));
            if (pace != null) pace.addOrUpdateTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(SIZE, PACE_UP, mult));
        } else {
            scale.removeModifier(SIZE);
            if (step != null) step.removeModifier(SIZE);
            if (pace != null) pace.removeModifier(SIZE);
        }
    }

    /** Adventure uses BS2 stamina and healing. Vanilla food levels 7..17 allow sprinting without natural healing.
     * Preserve the outside world's food on entry, even across a save or a spell as a spectator. */
    public static void adventureFood(ServerPlayer player, boolean active) {
        var data = player.getPersistentData();
        var food = player.getFoodData();
        String key = "bs2mc_before_food", saturation = "bs2mc_before_saturation";
        if (active) {
            if (!data.contains(key)) {
                data.putInt(key, food.getFoodLevel());
                data.putFloat(saturation, food.getSaturationLevel());
            }
            food.setFoodLevel(17);
            food.setSaturation(0);
        } else if (data.contains(key)) {
            food.setFoodLevel(data.getIntOr(key, 17));
            food.setSaturation(data.getFloatOr(saturation, 0));
            data.remove(key);
            data.remove(saturation);
        }
    }

    public static void tick(ServerPlayer player) {
        if (!player.isSpectator() || player.level().dimension() != WONDERLAND)
            adventureFood(player, player.level().dimension() == WONDERLAND && !player.isCreative());
        proportions(player, player.level().dimension() == WONDERLAND);
        // (every tick: at a run a cell is crossed in a few, and a touch must start on the cell itself)
        if (player.level().dimension() != WONDERLAND || player.isSpectator()) return;
        if (TOLD.add(player.getUUID()))                     // (once a session: where the controls are)
            player.sendSystemMessage(Component.translatable("message.bs2mc.help_hint").withStyle(net.minecraft.ChatFormatting.GRAY));
        ServerLevel level = (ServerLevel) player.level();
        int bx = player.getBlockX(), bz = player.getBlockZ();
        if (fellOff(player)) return;
        for (MapLayout m : MapPlacements.get(level).maps()) {
            if (!m.covers(bx, bz)) {
                if (m.mapId() != 6 || !crossParkEdge(player, level, m)) continue;
                bx = player.getBlockX();
            }
            int cx = m.cellX(bx), cy = m.cellY(bz);
            boolean overPit = m.top(Math.clamp(cx, 0, m.width() - 1), Math.clamp(cy, 0, m.height() - 1)) == MapLayout.NO_TOP;
            if (player.onGround() && !overPit) SAFE.put(player.getUUID(), player.position());
            boolean threshold = dev.bs2mc.story.StoryRunner.arenaThreshold(player, m, cx, cy);
            // walking into a door or someone that starts on touch (they stand in the way: one never steps on their cell)
            if (player.tickCount % 4 == 0 && player.onGround() && dev.bs2mc.story.StoryRunner.bump(player, m)) return;
            Long was = ARRIVED.get(player.getUUID());
            long here = key(m.mapId(), cx, cy);
            if (was != null && was == here) return;
            ARRIVED.remove(player.getUUID());
            // (over a pit one is falling: its touch event - the game's fall - starts on the way down)
            if (!player.onGround() && !overPit && !threshold) return;
            if (dev.bs2mc.story.StoryRunner.busy()) {
                if (player.onGround() && !overPit) dev.bs2mc.story.StoryRunner.fieldTouch(player, m, cx, cy);
                return;
            }
            // the game's events: a touch event here starts (an exit is one: Transfer Player in its page)
            boolean touched = dev.bs2mc.story.StoryRunner.touch(player, m, cx, cy);
            // A closed door can push the player back during touch. Only count completed steps.
            if (!overPit && m.cellX(player.getBlockX()) == cx && m.cellY(player.getBlockZ()) == cy) {
                Long from = WALKED.put(player.getUUID(), here);
                if (from != null && adjacent(from, here)) StoryState.get(level.getServer()).step();
            }
            if (touched || dev.bs2mc.story.StoryRunner.knows(m.mapId())) return;
            // (without the game's events: the exits as the extractor found them)
            MapExits.Exit e = MapExits.at(m.mapId(), cx, cy);
            if (e == null) return;
            try {
                transfer(level.getServer(), e.toMap(), e.toX(), e.toY(), e.dir());
            } catch (IOException ex) {
                player.sendSystemMessage(Component.translatable("command.bs2mc.no_map", e.toMap()));
                ARRIVED.put(player.getUUID(), here);                   // not again every 4 ticks
            }
            return;
        }
    }

    // Map 6 scroll_type=2. The safe path around R7 crosses the west/east seam.
    // Keep normal touch processing at the destination, including CE67. Never move the party.
    private static boolean crossParkEdge(ServerPlayer player, ServerLevel level, MapLayout m) {
        Vec3 last = SAFE.get(player.getUUID());
        if (last == null || player.isPassenger()) return false;
        int offset = parkOffset(m, last, player.position());
        if (offset == 0) return false;
        int row = m.cellY(player.getBlockZ());
        int dest = offset > 0 ? m.width() - 1 : 0;
        int top = m.top(dest, row);
        double x = Math.clamp(player.getX() + offset, m.ox() + 0.5, m.ox() + Math.abs(offset) - 0.5);
        Vec3 at = new Vec3(x, top + 1.0, player.getZ());
        if (top == MapLayout.NO_TOP || !hasStandingRoom(player, level, at)) {
            player.connection.teleport(last.x, last.y, last.z, player.getYRot(), player.getXRot());
            return false;
        }
        player.connection.teleport(at.x, at.y, at.z, player.getYRot(), player.getXRot());
        SAFE.put(player.getUUID(), at);
        return true;
    }

    static int parkOffset(MapLayout m, Vec3 last, Vec3 now) {
        if (m.mapId() != 6 || m.width() != 75 || m.height() != 75 || !m.vox()) return 0;
        int span = m.width() * MapLayout.BLOCKS;
        if (now.z < m.oz() || now.z >= m.oz() + span || last.distanceToSqr(now) > 9
                || !m.covers((int) Math.floor(last.x), (int) Math.floor(last.z))) return 0;
        if (now.x < m.ox()) return span;
        if (now.x >= m.ox() + span) return -span;
        return 0;
    }

    private static final java.util.Set<java.util.UUID> TOLD = new java.util.HashSet<>();

    /** Where each player last stood on a map's floor (not over a pit). */
    private static final java.util.Map<java.util.UUID, net.minecraft.world.phys.Vec3> SAFE = new java.util.HashMap<>();
    /** How far below where one last stood a fall counts as off the map. */
    static final double FALL_OFF = 12.0;

    /**
     * A player fallen off the map (over its edge into the void, or down a pit whose event did not take them anywhere):
     * the game never lets one walk off a map, so they are put back where they last stood, without fall damage.
     */
    private static boolean fellOff(ServerPlayer player) {
        var safe = SAFE.get(player.getUUID());
        if (safe == null || player.getY() > safe.y - FALL_OFF) return false;
        // (a fall event of the story takes them itself; far below the map, though, nothing will)
        if (dev.bs2mc.story.StoryRunner.busy() && player.getY() > safe.y - FALL_OFF * 4) return false;
        if (player.getY() > safe.y - FALL_OFF * 2 && player.getDeltaMovement().y > -0.1) return false;
        player.resetFallDistance();
        player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        player.teleportTo((ServerLevel) player.level(), safe.x, safe.y + 0.1, safe.z, Set.of(), player.getYRot(), player.getXRot(), true);
        player.sendSystemMessage(Component.translatable("message.bs2mc.fell_off"), true);
        return true;
    }

    /** (a new game, a party's transfer: old places are of no use) */
    public static void forgetSafe(ServerPlayer player) {
        SAFE.remove(player.getUUID());
    }

    static boolean adjacent(long from, long to) {
        if (from == to || (from >>> 40) != (to >>> 40)) return false;
        long dx = Math.abs(((from >>> 20) & 0xFFFFF) - ((to >>> 20) & 0xFFFFF));
        long dz = Math.abs((from & 0xFFFFF) - (to & 0xFFFFF));
        return dz <= 1 && (dx <= 1 || ((from >>> 40) == 6 && dx == 74));
    }

    static long key(int mapId, int x, int y) {
        return ((long) mapId << 40) | ((long) x << 20) | y;
    }
}
