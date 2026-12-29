package dev.bs2mc.map;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.diagnostics.PerformanceLog;
import dev.bs2mc.net.ScreenPayload;
import dev.bs2mc.story.EventMotion;
import dev.bs2mc.story.PartyDeath;
import dev.bs2mc.story.RegionJump;
import dev.bs2mc.story.StoryData;
import dev.bs2mc.story.StoryRunner;
import dev.bs2mc.story.StoryState;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * Wonderland: an empty dimension (data/bs2mc/dimension/wonderland.json, void, no terrain) where the game's maps stand,
 * each at its own place on a grid by map id, built the first time someone goes there. The party is always on one map
 * (CLAUDE.md §9.4): whoever steps on an exit takes everyone along.
 */
public final class MapWorld {
    public static final ResourceKey<Level> WONDERLAND = ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "wonderland"));
    /** Blocks between maps' corners (the biggest map of the game is well under 500 tiles = 1000 blocks). */
    public static final int SPACING = 1024, COLUMNS = 32;
    static final int FLOOR_Y = 64;

    /** Where each player last arrived (map, cell): an exit there does not fire until they step off it. */
    private static final Map<UUID, Long> ARRIVED = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> WALKED = new ConcurrentHashMap<>();

    private static final Map<UUID, Vec3> PREVIOUS = new java.util.HashMap<>();

    // A lip can be crossed one packet before gravity moves the feet below it.
    private static final Map<UUID, Vec3> PIT_ENTRY = new java.util.HashMap<>();

    // Only intermediate cells accepted by the same collision and height tests as story events.
    private static final Map<UUID, List<Vec3>> CROSSED = new java.util.HashMap<>();

    public static List<Vec3> crossed(ServerPlayer player) {
        return CROSSED.getOrDefault(player.getUUID(), List.of());
    }

    private MapWorld() {}

    public static BlockPos corner(int mapId) {
        return new BlockPos((mapId % COLUMNS) * SPACING, FLOOR_Y, (mapId / COLUMNS) * SPACING);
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
        if (!moveParty(level, start, x, y, 2, 0)) throw new IOException("player transfer refused");
    }

    /** Map 185 has no floor during its fade. Also repair worlds where its empty layout is already cached. */
    public static void supportOpening(ServerLevel level, MapLayout start, int x, int y) {
        if (start.mapId() != 185 || start.top(x, y) != MapLayout.NO_TOP) return;
        supportCell(level, start, x, y);
    }

    // Both original entrances to 121 are over a blank backdrop. CE212 keeps the party
    // here for several minutes. Only these cells may be used as otherwise empty landings.
    static boolean creditsCell(MapLayout m, int x, int y) {
        return m.mapId() == 121 && x == 14 && (y == 12 || y == 13)
                && m.inside(x, y) && m.top(x, y) == MapLayout.NO_TOP;
    }

    private static void supportCell(ServerLevel level, MapLayout start, int x, int y) {
        // Leave room for party members to push apart.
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
        transfer(server, mapId, x, y, dir, 0);
    }

    public static void transfer(MinecraftServer server, int mapId, int x, int y, int dir, float pitch) throws IOException {
        ServerLevel level = server.getLevel(WONDERLAND);
        if (level == null) throw new IOException("no Wonderland dimension");
        if (!moveParty(level, ensure(level, mapId), x, y, dir, pitch)) throw new IOException("player transfer refused");
    }

    private static boolean moveParty(ServerLevel level, MapLayout m, int x, int y, int dir, float pitch) {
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
        var seats = partySeats(level, m, cx, cy, dir == 0 && all ? players.getFirst().getYRot() : yaw, players);
        for (ServerPlayer p : players) {
            if (!moveOne(p, level, m, cx, cy, dir == 0 ? p.getYRot() : yaw, dir == 0 ? p.getXRot() : pitch,
                    false, seats.get(p))) all = false;
        }
        if (all) PartyPosition.get(level.getServer()).remember(m, cx, cy, dir == 0 ? players.getFirst().getYRot() : yaw);
        if (started != 0) PerformanceLog.record("map_transfer", "map=%d players=%d success=%s elapsed_ms=%d",
                mapId, players.size(), all, (System.nanoTime() - started) / 1_000_000);
        return all;
    }

    // Keep a party on the one destination tile without spawning inside one another.
    // A standard scaled player is 2/3 of a block wide. Even a diagonal seat stays
    // less than half a block from the center used by the client's chunk wait.
    static Map<ServerPlayer, Vec3> partySeats(ServerLevel level, MapLayout m, int x, int y, float yaw,
                                               List<ServerPlayer> players) {
        if (players.size() < 2 || DreamMeadow.isMeadow(m.mapId()) || m.top(x, y) == MapLayout.NO_TOP)
            return Map.of();
        var walkers = players.stream().filter(p -> p.isAlive() && !p.isSpectator()).toList();
        if (walkers.size() < 2 || walkers.size() > 4) return Map.of();
        var center = new Vec3(m.ox() + (x + 0.5) * MapLayout.BLOCKS, m.top(x, y) + 1.0,
                m.oz() + (y + 0.5) * MapLayout.BLOCKS);
        boolean eastWest = net.minecraft.core.Direction.fromYRot(yaw).getAxis() == net.minecraft.core.Direction.Axis.X;
        Map<ServerPlayer, Vec3> seats = new java.util.HashMap<>();
        for (int i = 0; i < walkers.size(); i++) {
            var p = walkers.get(i);
            if (p.getDimensions(Pose.STANDING).width() >= 0.7F) return Map.of();
            double side = (i & 1) == 0 ? -0.35 : 0.35;
            double depth = walkers.size() == 2 ? 0 : i < 2 ? -0.35 : 0.35;
            var at = eastWest ? center.add(depth, 0, side) : center.add(side, 0, depth);
            if (!hasStandingRoom(p, level, at)) return Map.of();
            seats.put(p, at);
        }
        return seats;
    }

    static boolean moveOne(ServerPlayer p, ServerLevel level, MapLayout m, int cx, int cy, float yaw, boolean requireLanding) {
        // Both a late join and a recovered lift passenger can find the landing occupied.
        // Keep those already there in place. Ghost returns still require their original checks.
        Vec3 seat = null;
        if (!p.isSpectator() && p.isAlive() && !PartyDeath.ghost(p) && !PartyDeath.downed(p)
                && !DreamMeadow.isMeadow(m.mapId()) && m.top(cx, cy) != MapLayout.NO_TOP) {
            var center = new Vec3(m.ox() + (cx + 0.5) * MapLayout.BLOCKS, m.top(cx, cy) + 1.0,
                    m.oz() + (cy + 0.5) * MapLayout.BLOCKS);
            if (occupied(p, level, center) || !hasStandingRoom(p, level, center)) {
                boolean eastWest = net.minecraft.core.Direction.fromYRot(yaw).getAxis() == net.minecraft.core.Direction.Axis.X;
                // Try the original sides first. A wall on a quarter of a tile can block
                // its center and both axes, while leaving the other two corners free.
                for (int i = 0; i < 8; i++) {
                    double side = (i % 2 == 0 ? -1 : 1) * (i < 4 ? 0.67 : 0.35);
                    double depth = i < 4 ? 0 : i < 6 ? -0.35 : 0.35;
                    var candidate = i < 4 && eastWest == (i < 2) ? center.add(0, 0, side) : center.add(side, 0, depth);
                    if (!occupied(p, level, candidate) && hasStandingRoom(p, level, candidate)) {
                        seat = candidate;
                        break;
                    }
                }
            }
        }
        return moveOne(p, level, m, cx, cy, yaw, 0, requireLanding, seat);
    }

    private static boolean occupied(ServerPlayer p, ServerLevel level, Vec3 at) {
        var box = p.getDimensions(Pose.STANDING).makeBoundingBox(at);
        for (var other : level.players())
            if (p != other && !other.isSpectator() && other.isAlive() && other.getBoundingBox().intersects(box)) return true;
        return false;
    }

    private static boolean moveOne(ServerPlayer p, ServerLevel level, MapLayout m, int cx, int cy, float yaw,
                                   float pitch, boolean requireLanding, Vec3 seat) {
        if (creditsCell(m, cx, cy)) supportCell(level, m, cx, cy);
        Vec3 center = transferPoint(m, cx, cy, requireLanding, pos -> hasStandingRoom(p, level, pos));
        Vec3 at = seat == null ? center : seat;
        if (at == null) return false;
        if (!p.teleportTo(level, at.x, at.y, at.z, Set.of(), yaw, pitch, true)) return false;
        p.resetFallDistance();
        p.setDeltaMovement(Vec3.ZERO);
        // Stop the client's remaining dash impulses too,
        // including for command transfers without a fade and for a move within the same map.
        cancelDash(p, !p.isSpectator() && (requireLanding || hasStandingRoom(p, level, at)) ? at : null);
        arrived(p, m, cx, cy);
        return true;
    }

    static Vec3 transferPoint(MapLayout m, int x, int y, boolean requireLanding, Predicate<Vec3> room) {
        int top = m.top(x, y);
        double px = m.ox() + x * MapLayout.BLOCKS + 1.0, pz = m.oz() + y * MapLayout.BLOCKS + 1.0;
        if (creditsCell(m, x, y)) top = m.oy() - 1;
        if (top != MapLayout.NO_TOP) {
            Vec3 at = new Vec3(px, top + 1.0, pz);
            return !requireLanding || room.test(at) ? at : null;
        }
        if (requireLanding) return null;
        // CE197 starts both fall routes on the roof above the tea party.
        // The wall has no walkable cell marker. At garden level it is hollow.
        if (m.vox() && m.mapId() == 156 && m.width() == 65 && m.height() == 65 && x == 31 && y == 0) {
            var roof = new Vec3(px, m.oy() + 12, pz);
            if (room.test(roof)) return roof;
        }
        return new Vec3(px, m.oy(), pz);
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
        cancelDash(p, null);
    }

    private static void cancelDash(ServerPlayer p, Vec3 landing) {
        if (p.connection.hasChannel(ScreenPayload.TYPE))
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new ScreenPayload("arrived",
                    landing == null ? List.of() : List.of((int) Math.round(landing.x), (int) landing.y, (int) Math.round(landing.z)), "", false));
    }

    public static void arrived(ServerPlayer p, MapLayout m, int cx, int cy) {
        PIT_ENTRY.remove(p.getUUID());
        CROSSED.remove(p.getUUID());
        PREVIOUS.put(p.getUUID(), p.position());
        SAFE.put(p.getUUID(), p.position());
        ARRIVED.put(p.getUUID(), key(m.mapId(), cx, cy));
        dev.bs2mc.story.StoryRunner.arrived(p, m, cx, cy);
        WALKED.put(p.getUUID(), key(m.mapId(), cx, cy));
    }

    // A returning walker may cross a boundary in the first movement packet. Seed the step
    // counter without suppressing contacts as a transfer to this cell would.
    static void resumeWalking(ServerPlayer player, MapLayout map, int x, int y) {
        if (!player.isSpectator() && !player.getAbilities().flying && CellPath.nearFloor(player.getY(), map.top(x, y)))
            WALKED.put(player.getUUID(), key(map.mapId(), x, y));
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
        PIT_ENTRY.clear();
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

    private static boolean stairLanding(ServerPlayer player, MapLayout map, Vec3 safe, Vec3 at) {
        if (CellPath.stairLanding(map, safe, at)) return true;
        var level = (ServerLevel) player.level();
        return TreadPath.descent(map, safe, at, player.getBbWidth() / 2, (x, y, z) ->
                highStep(level, x, y - 1, z) && hasStandingRoom(player, level, new Vec3(x + .5, y, z + .5)));
    }

    public static void protectStairs(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.level().dimension() != WONDERLAND
                || !event.getSource().is(DamageTypes.FALL)) return;
        var safe = SAFE.get(player.getUUID());
        for (var map : MapPlacements.get((ServerLevel) player.level()).maps()) {
            if (!map.covers(player.getBlockX(), player.getBlockZ())) continue;
            if (stairLanding(player, map, safe, player.position())) event.setCanceled(true);
            return;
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
        var maps = MapPlacements.get(level).maps();
        for (MapLayout m : maps) {
            if (!m.covers(bx, bz)) continue;
            advance(player, m);
            return;
        }
        // A batched dash can end outside the level after crossing an exit on its last row.
        Vec3 from = PREVIOUS.get(player.getUUID());
        if (from != null) for (MapLayout m : maps) {
            if (CellPath.local(m, from, player.position())) {
                advance(player, m);
                return;
            }
        }
        discontinuity(player);
        rescue(player);
    }

    /** A command teleport can be shorter than a dash. Never invent footsteps in between. */
    public static void discontinuity(ServerPlayer player) {
        PIT_ENTRY.remove(player.getUUID());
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
            PerformanceLog.record("evade_motion", "tick=%d delta=%.2f,%.2f,%.2f ground=%s busy=%s segments=%d",
                    player.tickCount, d.x, d.y, d.z, player.onGround(), StoryRunner.busy(), player.finalMovementsThisTick.size());
        }
        int cx = m.cellX(player.getBlockX()), cy = m.cellY(player.getBlockZ());
        // A diagonal can visit two cells in one tick even at normal speed. Check the path before
        // bumping the door ahead or rescuing a player whose fall arrived in the same packet batch.
        Vec3 safe = SAFE.get(id);
        boolean falling = from != null && to.y < from.y && (safe == null || to.y < safe.y)
                && !player.onGround() && !player.getAbilities().flying;
        Vec3 entry = PIT_ENTRY.get(id);
        if (entry != null && (!CellPath.local(m, entry, to) || m.top(cx, cy) != MapLayout.NO_TOP)) {
            PIT_ENTRY.remove(id);
        } else if (entry != null && falling) {
            PIT_ENTRY.remove(id);
            if (visit(player, m, m.cellX((int) Math.floor(entry.x)), m.cellY((int) Math.floor(entry.z)),
                    entry, true, true)) return;
        }
        if (from != null && traceMovement(player, m, from, to, falling)) return;
        if (!m.inside(cx, cy)) {
            // R7 can be on either side of the loop. Check the departure edge before wrapping.
            if (crossLoopEdge(player, (ServerLevel) player.level(), m)) {
                PREVIOUS.put(id, player.position());
                visit(player, m, m.cellX(player.getBlockX()), m.cellY(player.getBlockZ()), player.position(), false, false);
                return;
            }
            discontinuity(player);
            rescue(player);
            return;
        }
        if (player.onGround() && !player.getAbilities().flying
                && (CellPath.nearFloor(to.y, m.top(cx, cy)) && supported(player) || lowerStep(player, m, cx, cy, to))) {
            // A movement packet may already set onGround one tick before
            // vanilla charges the fall. Check the original takeoff before
            // replacing it with a point on the very same landing.
            if (safe != null && safe.y - to.y >= 3 && stairLanding(player, m, safe, to))
                player.resetFallDistance();
            SAFE.put(id, to);
        }
        if (rescue(player) || visit(player, m, cx, cy, to, false, falling)) return;
        if (player.tickCount % 4 == 0 && player.onGround() && StoryRunner.bump(player, m)) cancelDash(player);
    }

    /** Entity has already removed rejected movement and cleared pre-teleport samples.
     * Each subsequent move begins at the server's accepted position for the preceding one. */
    private static boolean traceMovement(ServerPlayer player, MapLayout m, Vec3 from, Vec3 to, boolean falling) {
        var moves = player.finalMovementsThisTick;
        if (moves.size() > 1 && moves.getFirst().from().equals(from)
                && moves.getLast().to().distanceToSqr(to) < 1e-9) {
            for (int i = 1; i < moves.size(); i++) {
                Vec3 next = moves.get(i).from();
                if (traceSegment(player, m, from, next, true, falling)) return true;
                from = next;
            }
        }
        return traceSegment(player, m, from, to, false, falling);
    }

    private static boolean traceSegment(ServerPlayer player, MapLayout m, Vec3 from, Vec3 to, boolean intermediate, boolean falling) {
        if (from.x == to.x && from.z == to.z) return false;
        int x = m.cellX((int) Math.floor(to.x)), y = m.cellY((int) Math.floor(to.z));
        int dx = x - m.cellX((int) Math.floor(from.x)), dy = y - m.cellY((int) Math.floor(from.z));
        if (Math.abs(dx) + Math.abs(dy) < (intermediate ? 1 : 2)) return false;
        if (!CellPath.local(m, from, to) || !clearPath(player, from, to)) return false;
        if (CellPath.trace(m, from, to, (cx, cy, at) ->
                visit(player, m, cx, cy, CellPath.surface(from, to, at, m.top(cx, cy)), true, falling))) return true;
        // A turn or an immediate reversal may have no intermediate cell on either segment.
        return intermediate && m.inside(x, y) && visit(player, m, x, y, to, true, falling);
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
        return unobstructed(player, new Vec3(from.x, height, from.z), new Vec3(to.x, height, to.z));
    }

    private static boolean unobstructed(ServerPlayer player, Vec3 from, Vec3 to) {
        return player.level().clip(new net.minecraft.world.level.ClipContext(from, to,
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE,
                player)).getType() == net.minecraft.world.phys.HitResult.Type.MISS;
    }

    // tops[] stores the higher tread of a 2x2 cell. Require a real lower support,
    // a clear body and a neighbouring high tread in this same cell, not a basement.
    private static boolean lowerStep(ServerPlayer player, MapLayout m, int x, int y, Vec3 at) {
        int top = m.top(x, y);
        if (!m.vox() || top == MapLayout.NO_TOP || Math.abs(at.y - top) > .05) return false;
        ServerLevel level = (ServerLevel) player.level();
        if (!hasStandingRoom(player, level, at)) return false;
        int bx = (int) Math.floor(at.x), bz = (int) Math.floor(at.z);
        int otherX = m.ox() + ((bx - m.ox()) ^ 1);
        int otherZ = m.oz() + ((bz - m.oz()) ^ 1);
        return highStep(level, otherX, top, bz) || highStep(level, bx, top, otherZ);
    }

    private static boolean highStep(ServerLevel level, int x, int top, int z) {
        var pos = new BlockPos(x, top, z);
        var state = level.getBlockState(pos);
        return !state.is(Bs2Mc.SHUT.get()) && state.isCollisionShapeFullBlock(level, pos)
                && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty();
    }

    // Only a live touch transfer spans the riser. Do not project a floor trigger
    // onto the lower half or turn a locked/action page into a walk-through exit.
    private static boolean stepExit(ServerLevel level, MapLayout m, int x, int y) {
        for (var event : StoryData.events(m.mapId())) {
            if (event.x() != x || event.y() != y) continue;
            int[] now = EventMotion.cell(m.mapId(), event.id());
            if (now != null && (now[0] != x || now[1] != y)) continue;
            var page = StoryState.get(level.getServer()).page(m.mapId(), event);
            if (page == null || page.trigger() != 1 && page.trigger() != 2) continue;
            for (var cmd : page.list())
                if (cmd.indent() == 0 && cmd.code() == 201 && cmd.params().size() >= 5 && cmd.i(0) == 0) return true;
        }
        return false;
    }

    private static boolean supported(ServerPlayer player) {
        var box = player.getBoundingBox();
        var feet = new net.minecraft.world.phys.AABB(box.minX, box.minY - 0.001, box.minZ, box.maxX, box.minY, box.maxZ);
        return player.level().getBlockCollisions(player, feet).iterator().hasNext();
    }

    /** A true result consumes the movement. Never play a second event after a scene takes control. */
    private static boolean visit(ServerPlayer player, MapLayout m, int x, int y, Vec3 at, boolean crossed, boolean falling) {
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
        if (pit) {
            if (player.getAbilities().flying) return false;
            if (!falling || supported(player)) {
                PIT_ENTRY.putIfAbsent(id, at);
                return false;
            }
        } else {
            PIT_ENTRY.remove(id);
            if (!threshold && !CellPath.nearFloor(at.y, top)
                    && !(lowerStep(player, m, x, y, at) && stepExit(level, m, x, y))) {
                Vec3 landing = new Vec3(at.x, top + 1.0, at.z);
                if (player.onGround() && !crossed || !CellPath.stairs(m, SAFE.get(id), at)
                        || !hasStandingRoom(player, level, landing)
                        || !unobstructed(player, at, landing)) return false;
                at = landing;
            }
            if (!threshold && player.getAbilities().flying) return false;
        }
        boolean fighting = StoryRunner.busy();
        var touch = fighting ? StoryRunner.Touch.NONE : StoryRunner.touch(player, m, x, y);
        boolean hit = fighting ? StoryRunner.fieldTouch(player, m, x, y) : touch != StoryRunner.Touch.NONE;
        boolean moved = touch == StoryRunner.Touch.BLOCKED || !before.equals(player.position());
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
            if (!moved && (crossed || RegionJump.at(m, x, y) != null)) {
                var safe = SAFE.get(id);
                if (pit && safe != null && CellPath.local(m, safe, at)) {
                    at = new Vec3(at.x, safe.y, at.z);
                    player.resetFallDistance();
                }
                stopAt(player, m, x, y, at);
            }
            else if (!moved && dev.bs2mc.combat.PlayerCombat.invincible(player, level.getGameTime()))
                correctPosition(player, at);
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

    /** PlayerTickEvent.Post runs inside tickPlayer. Keep its final snap on the corrected
     * position even if the client's teleport acknowledgement takes several ticks. */
    public static void correctPosition(ServerPlayer player, Vec3 at) {
        player.connection.teleport(at.x, at.y, at.z, player.getYRot(), player.getXRot());
        player.connection.resetPosition();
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
        correctPosition(player, target);
        PREVIOUS.put(player.getUUID(), target);
    }

    // Map 6 scroll_type=2. The safe path around R7 crosses the west/east seam.
    // Keep normal touch processing at the destination, including CE67. Never move the party.
    private static boolean crossLoopEdge(ServerPlayer player, ServerLevel level, MapLayout m) {
        Vec3 last = SAFE.get(player.getUUID());
        if (last == null || player.isPassenger()) return false;
        boolean park = m.mapId() == 6;
        Vec3 at = park ? parkLanding(m, last, player.position()) : MapLoop.landing(m, last, player.position());
        if (at == null) return false;
        if (!hasStandingRoom(player, level, at) || !park && !level.noCollision(player,
                player.getDimensions(Pose.STANDING).makeBoundingBox(at))) at = last;
        correctPosition(player, at);
        player.resetFallDistance();
        cancelDash(player, park || at.equals(last) ? null : at);
        SAFE.put(player.getUUID(), at);
        return true;
    }

    /** Only the east and west edges loop. A north/south overrun, including a diagonal
     * through a corner, stops at the last support instead of waiting for a void rescue. */
    static Vec3 parkLanding(MapLayout m, Vec3 last, Vec3 now) {
        if (!parkStep(m, last, now)) return null;
        int span = m.width() * MapLayout.BLOCKS;
        int offset = parkOffset(m, last, now);
        if (offset == 0) {
            if (now.z >= m.oz() && now.z < m.oz() + span) return null;
            return new Vec3(Math.clamp(last.x, m.ox() + 0.5, m.ox() + span - 0.5), last.y,
                    Math.clamp(last.z, m.oz() + 0.5, m.oz() + span - 0.5));
        }
        int dest = offset > 0 ? m.width() - 1 : 0;
        int top = m.top(dest, m.cellY((int) Math.floor(now.z)));
        if (top == MapLayout.NO_TOP) return last;
        // A batched dash may overshoot the seam by several blocks.
        int edge = m.ox() + dest * MapLayout.BLOCKS;
        return new Vec3(Math.clamp(now.x + offset, edge + 0.5, edge + MapLayout.BLOCKS - 0.5),
                top + 1.0, Math.clamp(now.z, m.oz() + 0.5, m.oz() + span - 0.5));
    }

    private static boolean parkStep(MapLayout m, Vec3 last, Vec3 now) {
        return m.mapId() == 6 && m.width() == 75 && m.height() == 75 && m.vox()
                && CellPath.local(m, last, now) && Math.abs(last.y - now.y) <= 3;
    }

    static int parkOffset(MapLayout m, Vec3 last, Vec3 now) {
        int span = m.width() * MapLayout.BLOCKS;
        if (!parkStep(m, last, now) || now.z < m.oz() || now.z >= m.oz() + span) return 0;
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
        if (StoryRunner.scriptedFall(player) && player.getY() > safe.y - FALL_OFF * 4) return false;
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
        if (dx <= 1 && dz <= 1) return true;
        int map = (int) (from >>> 40);
        return map == 6 ? dz <= 1 && dx == 74 : MapLoop.adjacent(map, dx, dz);
    }

    static long key(int mapId, int x, int y) {
        return ((long) mapId << 40) | ((long) x << 20) | y;
    }
}
