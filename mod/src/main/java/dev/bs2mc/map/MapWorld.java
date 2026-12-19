package dev.bs2mc.map;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.diagnostics.PerformanceLog;
import dev.bs2mc.net.ScreenPayload;
import dev.bs2mc.story.StoryData;
import dev.bs2mc.story.StoryRunner;
import dev.bs2mc.story.StoryState;
import java.io.IOException;
import java.util.List;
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
import net.minecraft.world.level.block.Block;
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

    private static final Map<UUID, Vec3> PREVIOUS = new java.util.HashMap<>();

    // Only intermediate cells accepted by the same collision and height tests as story events.
    private static final Map<UUID, List<Vec3>> CROSSED = new java.util.HashMap<>();

    public static List<Vec3> crossed(ServerPlayer player) {
        return CROSSED.getOrDefault(player.getUUID(), List.of());
    }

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
        supportOpening(level, start, x, y);
        if (!moveParty(level, start, x, y, 2)) throw new IOException("player transfer refused");
    }

    /** Map 185 has no floor during its fade. Also repair worlds where its empty layout is already cached. */
    public static void supportOpening(ServerLevel level, MapLayout start, int x, int y) {
        if (start.mapId() != 185 || start.top(x, y) != MapLayout.NO_TOP) return;
        // Leave room for party members to push apart while they wait for 185/e1.
        var center = new BlockPos(start.ox() + x * MapLayout.BLOCKS + 1, start.oy() - 1, start.oz() + y * MapLayout.BLOCKS + 1);
        var floor = Bs2Mc.SHUT.get().defaultBlockState();
        for (int dx = -3; dx < 3; dx++) for (int dz = -3; dz < 3; dz++) {
            var pos = center.offset(dx, 0, dz);
            if (level.getBlockState(pos).isAir()) level.setBlock(pos, floor, Block.UPDATE_CLIENTS);
        }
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
        p.resetFallDistance();
        p.setDeltaMovement(Vec3.ZERO);
        // Stop the client's remaining dash impulses too,
        // including for command transfers without a fade and for a move within the same map.
        cancelDash(p);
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

    public static void cancelDash(ServerPlayer p) {
        if (p.connection.hasChannel(ScreenPayload.TYPE))
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new ScreenPayload("arrived", java.util.List.of(), "", false));
    }

    public static void arrived(ServerPlayer p, MapLayout m, int cx, int cy) {
        CROSSED.remove(p.getUUID());
        PREVIOUS.put(p.getUUID(), p.position());
        SAFE.put(p.getUUID(), p.position());
        ARRIVED.put(p.getUUID(), key(m.mapId(), cx, cy));
        dev.bs2mc.story.StoryRunner.arrived(p, m, cx, cy);
        WALKED.put(p.getUUID(), key(m.mapId(), cx, cy));
    }

    public static void leave(ServerPlayer player) {
        SAFE.remove(player.getUUID());
        ARRIVED.remove(player.getUUID());
        discontinuity(player);
        TOLD.remove(player.getUUID());
    }

    public static void reset() {
        SAFE.clear();
        ARRIVED.clear();
        WALKED.clear();
        PREVIOUS.clear();
        CROSSED.clear();
        TOLD.clear();
    }

    /**
     * The hero's 32 px frame is one tile tall. Keep the existing step and travel speed independent of size.
     */
    static final Identifier SIZE = Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "map_scale");
    static final double SIZE_UP = MapLayout.BLOCKS / 1.8 - 1, STEP_UP = 1.5;
    public static final double PACE_UP = 0.6;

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
        if (player.level().dimension() != WONDERLAND || player.isSpectator()) {
            discontinuity(player);
            return;
        }
        if (TOLD.add(player.getUUID()))                     // (once a session: where the controls are)
            player.sendSystemMessage(Component.translatable("message.bs2mc.help_hint").withStyle(net.minecraft.ChatFormatting.GRAY));
        ServerLevel level = (ServerLevel) player.level();
        int bx = player.getBlockX(), bz = player.getBlockZ();
        for (MapLayout m : MapPlacements.get(level).maps()) {
            if (!m.covers(bx, bz) && (m.mapId() != 6 || !crossParkEdge(player, level, m))) continue;
            advance(player, m);
            return;
        }
        discontinuity(player);
        rescue(player);
    }

    /** A command teleport can be shorter than a dash. Never invent footsteps in between. */
    public static void discontinuity(ServerPlayer player) {
        PREVIOUS.remove(player.getUUID());
        CROSSED.remove(player.getUUID());
        WALKED.remove(player.getUUID());
    }

    static void advance(ServerPlayer player, MapLayout m) {
        UUID id = player.getUUID();
        Vec3 to = player.position();
        CROSSED.remove(id);
        Vec3 from = PREVIOUS.put(id, to);
        if (PerformanceLog.active() && dev.bs2mc.combat.PlayerCombat.invincible(player, player.level().getGameTime())) {
            Vec3 d = from == null ? Vec3.ZERO : to.subtract(from);
            PerformanceLog.record("evade_motion", "tick=%d delta=%.2f,%.2f,%.2f ground=%s busy=%s",
                    player.tickCount, d.x, d.y, d.z, player.onGround(), StoryRunner.busy());
        }
        int cx = m.cellX(player.getBlockX()), cy = m.cellY(player.getBlockZ());
        // A diagonal can visit two cells in one tick even at normal speed. Check the path before
        // bumping the door ahead or rescuing a player whose fall arrived in the same packet batch.
        if (from != null && (from.x != to.x || from.z != to.z)
                && CellPath.trace(m, from, to, new CellPath.Visitor() {
                    private Boolean clear;
                    public boolean stop(int x, int y, Vec3 at) {
                        if (clear == null) clear = clearPath(player, from, to);
                        return clear && visit(player, m, x, y, CellPath.surface(from, to, at, m.top(x, y)), true);
                    }
                })) return;
        if (player.onGround() && CellPath.nearFloor(to.y, m.top(cx, cy))) SAFE.put(id, to);
        if (rescue(player) || visit(player, m, cx, cy, to, false)) return;
        if (player.tickCount % 4 == 0 && player.onGround() && StoryRunner.bump(player, m)) cancelDash(player);
    }

    private static boolean rescue(ServerPlayer player) {
        if (!fellOff(player)) return false;
        PerformanceLog.record("off_map_return", "tick=%d", player.tickCount);
        PREVIOUS.put(player.getUUID(), player.position());
        cancelDash(player);
        return true;
    }

    private static boolean clearPath(ServerPlayer player, Vec3 from, Vec3 to) {
        double height = Math.max(from.y, to.y) + 0.5;
        return player.level().clip(new net.minecraft.world.level.ClipContext(
                new Vec3(from.x, height, from.z), new Vec3(to.x, height, to.z),
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE,
                player)).getType() == net.minecraft.world.phys.HitResult.Type.MISS;
    }

    /** A true result consumes the movement. Never play a second event after a scene takes control. */
    private static boolean visit(ServerPlayer player, MapLayout m, int x, int y, Vec3 at, boolean crossed) {
        UUID id = player.getUUID();
        ServerLevel level = (ServerLevel) player.level();
        int top = m.top(x, y);
        boolean pit = top == MapLayout.NO_TOP;
        long here = key(m.mapId(), x, y);
        Vec3 before = player.position();
        boolean threshold = StoryRunner.arenaThreshold(player, m, x, y);
        if (!before.equals(player.position())) {
            PREVIOUS.put(id, player.position());
            cancelDash(player);
            return true;
        }
        Long arrival = ARRIVED.get(id);
        if (arrival != null && arrival == here) return false;
        ARRIVED.remove(id);
        // Descending a staircase can leave the ground for longer than a whole dodge.
        if (!pit && !threshold && (crossed || !player.onGround())
                && (player.getAbilities().flying || !CellPath.nearFloor(at.y, top))) return false;
        if (pit && player.getAbilities().flying) return false;
        boolean fighting = StoryRunner.busy();
        boolean hit = fighting ? StoryRunner.fieldTouch(player, m, x, y)
                : StoryRunner.touch(player, m, x, y);
        boolean moved = !before.equals(player.position());
        if (crossed && !moved && !hit && !pit)
            CROSSED.computeIfAbsent(id, ignored -> new java.util.ArrayList<>(2)).add(at);
        if (!fighting && !pit && !moved) {
            Long prior = WALKED.put(id, here);
            if (prior != null && adjacent(prior, here)) StoryState.get(level.getServer()).step();
        }
        if ((hit || moved || crossed) && PerformanceLog.active())
            PerformanceLog.record("step_contact", "map=%d cell=%d,%d crossed=%s hit=%s corrected=%s pit=%s busy=%s",
                    m.mapId(), x, y, crossed, hit, moved, pit, fighting);
        if (hit || moved) {
            // A closed door has already put us on its approach side. A transfer may even have changed maps.
            if (!moved && (crossed || m.mapId() == 56 && StoryData.region(56, x, y) == 9)) {
                var safe = SAFE.get(id);
                if (pit && safe != null && at.y < safe.y && CellPath.local(m, safe, at)) {
                    at = new Vec3(at.x, safe.y, at.z);
                    player.resetFallDistance();
                }
                stopAt(player, m, x, y, at);
            }
            else if (!moved && dev.bs2mc.combat.PlayerCombat.invincible(player, level.getGameTime()))
                player.connection.teleport(at.x, at.y, at.z, player.getYRot(), player.getXRot());
            PREVIOUS.put(id, player.position());
            cancelDash(player);
            return true;
        }
        if (fighting || StoryRunner.knows(m.mapId())) return false;
        MapExits.Exit e = MapExits.at(m.mapId(), x, y);
        if (e == null) return false;
        try {
            transfer(level.getServer(), e.toMap(), e.toX(), e.toY(), e.dir());
        } catch (IOException ex) {
            player.sendSystemMessage(Component.translatable("command.bs2mc.no_map", e.toMap()));
            ARRIVED.put(id, here);
        }
        return true;
    }

    /** Use the floor on the approach side, never the elevation on the far side of a stair. */
    public static void stopAt(ServerPlayer player, MapLayout m, int x, int y, Vec3 fallback) {
        int top = m.top(x, y);
        Vec3 center = new Vec3(m.ox() + (x + 0.5) * MapLayout.BLOCKS, top + 1.0, m.oz() + (y + 0.5) * MapLayout.BLOCKS);
        Vec3 target = fallback;
        if (top != MapLayout.NO_TOP && Math.abs(center.y - fallback.y) <= MapLayout.BLOCKS + 0.1
                && hasStandingRoom(player, (ServerLevel) player.level(), center)
                && player.level().noCollision(player, player.getDimensions(Pose.STANDING).makeBoundingBox(center))) {
            target = center;
            SAFE.put(player.getUUID(), center);
        } else if (top != MapLayout.NO_TOP && !hasStandingRoom(player, (ServerLevel) player.level(), fallback)) {
            var safe = SAFE.get(player.getUUID());
            if (safe != null && CellPath.local(m, safe, fallback)
                    && hasStandingRoom(player, (ServerLevel) player.level(), safe)) target = safe;
        }
        player.connection.teleport(target.x, target.y, target.z, player.getYRot(), player.getXRot());
        PREVIOUS.put(player.getUUID(), target);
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
