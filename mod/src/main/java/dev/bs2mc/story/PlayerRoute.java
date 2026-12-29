package dev.bs2mc.story;

import dev.bs2mc.data.RObject;
import dev.bs2mc.map.MapLayout;
import dev.bs2mc.map.MapPlacements;
import dev.bs2mc.map.MapWorld;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A scene moving the hero (Set Move Route on the player, 205 with -1): a step forward to a door, a leap back from a
 * monster, a turn to someone talking. The party moves together - every player on the map by the same cells, each from
 * where they stand - at the game's speed; a step blocked by the map waits (unless the route may skip it), and after
 * {@link EventMotion#BLOCKED_TICKS} goes through, as an event's does. A door's step before transfer only moves
 * players who can walk safely into the opening. Region jumps only take players on a launch strip.
 */
public final class PlayerRoute {
    private PlayerRoute() {}

    private static List<Object> route;
    private static StoryData.Event door;
    private static LiftRide lift;
    private static int ip, waitTicks, speed = 4, blocked, mapId;
    private static boolean repeat, skippable, through, directionFix;
    private static RegionJump regionJump;
    private static PendingCommons.Entry recoil;
    private static boolean cathedral, walkingScene;
    private static Set<UUID> sliding;
    /** A step under way: its cells, how far along (0-1), each player's start. */
    private static int dx, dy;
    private static double along = 1, stepLen, jumpH;
    private static final Map<UUID, Vec3> FROM = new HashMap<>();

    /** Starts {@code r} on the party (on map {@code onMap}); the event waiting on it asks the supplier. */
    public static BooleanSupplier start(MinecraftServer server, int onMap, RObject r, int eventId) {
        return start(server, onMap, r, eventId, null);
    }

    static BooleanSupplier start(MinecraftServer server, int onMap, RObject r, int eventId, PendingCommons.Entry entry) {
        recoil = eventId == 0 && entry != null && entry.recoilRoute() == r ? entry : null;
        route = r.list("list");
        door = transferDoor(onMap, eventId, r);
        cathedral = onMap == 34 && eventId >= 85 && eventId <= 88;
        var strip = RegionJump.forMap(onMap);
        regionJump = strip != null && strip.route() == r ? strip : null;
        repeat = r.b("repeat");
        skippable = r.b("skippable");
        walkingScene = door == null && recoil == null && lift == null && ordinaryWalk(onMap, r);
        ip = 0;
        waitTicks = 0;
        blocked = 0;
        along = 1;
        if (mapId != onMap) directionFix = false;
        mapId = onMap;
        sliding = null;
        if (onMap == 37 && eventId == 29) {
            var level = server.getLevel(MapWorld.WONDERLAND);
            var pond = level == null ? null : layout(level);
            sliding = new java.util.HashSet<>();
            if (pond != null) for (var p : party(level, pond))
                if (pondApproach(pond, p.position())) sliding.add(p.getUUID());
        }
        var approach = dinahApproach(onMap, eventId, r);
        if (approach != null) {
            var level = server.getLevel(MapWorld.WONDERLAND);
            var arena = level == null ? null : layout(level);
            if (arena != null) for (var player : party(level, arena)) {
                MapWorld.stopAt(player, arena, approach.x(), approach.y(), player.position());
                MapWorld.arrived(player, arena, arena.cellX(player.getBlockX()), arena.cellY(player.getBlockZ()));
            }
        }
        return () -> !active();
    }

    // Cabin rides, falls (walk animation disabled), jumps and through-routes have their own staging.
    static boolean ordinaryWalk(int map, RObject route) {
        if (map == 1 || map == 110 || !route.b("wait")) return false;
        for (Object o : route.list("list")) if (o instanceof RObject c) {
            int code = c.i("code");
            if (code == 14 || code == 32 || code == 37) return false;
        }
        return true;
    }

    // VX returns from T309 on the trigger (10,7). In a real-time fight the player can end up in
    // row 1, where the three forced steps towards Alice would otherwise leave the map entirely.
    static StoryData.Event dinahApproach(int map, int event, RObject move) {
        if (map != 175 || event != 6 || !move.b("wait")) return null;
        var steps = move.list("list");
        if (steps.size() != 4) return null;
        for (int i = 0; i < 3; i++)
            if (!(steps.get(i) instanceof RObject step) || step.i("code") != 4) return null;
        return StoryData.event(map, event);
    }

    static boolean active() {
        return route != null || along < 1;
    }

    public static void reset() {
        route = null;
        door = null;
        lift = null;
        along = 1;
        speed = 4;
        through = directionFix = cathedral = walkingScene = false;
        sliding = null;
        regionJump = null;
        recoil = null;
        FROM.clear();
    }

    static void board(int map, StoryData.Event event) {
        var ride = LiftRide.board(map, event);
        if (ride != null) {
            mapId = map;
            lift = ride;
        }
    }

    static boolean riding() {
        return lift != null;
    }

    static boolean ridingOn(int map) {
        return lift != null && lift.map() == map;
    }

    public static int liftLanding(int map, int x, int row, StoryState story) {
        if (ridingOn(map)) return -1; // hold() will seat the returning passenger
        return LiftRide.landing(map, x, row, story);
    }

    static void idleLift(int map, StoryState story) {
        if (!LiftRide.interrupted(map, story)) lift = null;
        else if (lift == null) {
            mapId = map;
            lift = LiftRide.midpoint(story);
        }
    }

    // Keep the party aboard during the switch sound, pauses and the ticks between steps.
    private static void hold(MapLayout m, List<ServerPlayer> party) {
        for (int i = 0; i < party.size(); i++) {
            var player = party.get(i);
            Vec3 seat = lift.seat(m, i, party.size());
            if (seat == null || player.position().distanceToSqr(seat) < 1e-8) continue;
            MapWorld.correctPosition(player, seat);
            player.resetFallDistance();
            // The old safe point can be on the opposite floor when a guest boards.
            MapWorld.arrived(player, m, lift.x(), lift.row());
        }
    }

    /** Every server tick: the step goes on, or the route's next command. */
    public static void tick(MinecraftServer server) {
        if (!active() && lift == null) return;
        ServerLevel level = server.getLevel(MapWorld.WONDERLAND);
        MapLayout m = level == null ? null : layout(level);
        if (m == null) { reset(); return; }
        tick(level, m, party(level, m));
    }

    // Take the riders at launch only. A distant companion must not move five cells
    // south through whatever wall or pit happens to be in front of them.
    static boolean pondApproach(MapLayout m, Vec3 pos) {
        if (m == null || m.mapId() != 37 || m.cellX((int) Math.floor(pos.x)) != 46) return false;
        int y = m.cellY((int) Math.floor(pos.z));
        return (y == 33 || y == 34) && m.top(46, y + 5) != MapLayout.NO_TOP
                && Math.abs(pos.y - m.top(46, y) - 1.0) <= 2.1;
    }

    static void tick(ServerLevel level, MapLayout m, List<ServerPlayer> party) {
        if (lift != null && party.isEmpty()) return;
        if (lift != null && along >= 1) hold(m, party);
        if (!active()) return;
        if (sliding != null) party = party.stream().filter(p -> sliding.contains(p.getUUID())).toList();
        if (along < 1) {
            along = Math.min(1, along + 3.0 * Math.pow(2, speed) / 256.0 / Math.max(stepLen, 1e-3));
            for (ServerPlayer p : party) {
                Vec3 from = FROM.get(p.getUUID());
                if (from == null) continue;
                double x = from.x + dx * MapLayout.BLOCKS * along, z = from.z + dy * MapLayout.BLOCKS * along;
                double y;
                if (jumpH > 0) y = jumpY(m, from, dx, dy, along, jumpH);
                else {
                    int cx = m.cellX((int) Math.floor(x));
                    int top = m.top(cx, m.cellY((int) Math.floor(z)));
                    // The rear riders' feet can still overlap the previous stair on the way down.
                    if ((lift != null || sliding != null) && dy > 0)
                        top = Math.max(top, m.top(cx, m.cellY((int) Math.floor(z - p.getBbWidth() / 2))));
                    y = top == MapLayout.NO_TOP ? p.getY() : top + 1.0;
                }
                if (door != null && !level.noCollision(p, p.getDimensions(Pose.STANDING).makeBoundingBox(x, y, z))) {
                    FROM.remove(p.getUUID());  // The opening closed during the step.
                    continue;
                }
                if (!p.teleportTo(level, x, y, z, Set.of(), p.getYRot(), p.getXRot(), true)) continue;
                p.resetFallDistance();
                // Track the new support during steep descents. Only re-entering a landing may start the return.
                if (along == 1 && (lift != null || cathedral || sliding != null))
                    MapWorld.arrived(p, m, m.cellX(p.getBlockX()), m.cellY(p.getBlockZ()));
            }
            if (along < 1 || lift == null) return;
            lift = lift.step(dy);
            // 330/e3 #200 does not wait. Start the next step on arrival, like e2,
            // or the speed reset at #276 cuts the fall short.
            if (lift.map() != 330 || dy != 1) return;
            hold(m, party);
        }
        if (waitTicks > 0) { waitTicks--; return; }
        for (int guard = 0; guard < 64 && route != null && along >= 1 && waitTicks == 0; guard++) {
            command(m, party);
            if (blocked > 0) break;
        }
    }

    private static void command(MapLayout m, List<ServerPlayer> party) {
        if (ip >= route.size() || !(route.get(ip) instanceof RObject c) || c.i("code") == 0) {
            if (repeat && route.size() > 1) ip = 0;
            else route = null;
            return;
        }
        List<Object> p = c.list("parameters");
        int code = c.i("code");
        int dir = party.isEmpty() ? 2 : dirOf(lead(party).getYRot());
        boolean ok = true;
        boolean force = blocked >= EventMotion.BLOCKED_TICKS;
        switch (code) {
            case 1 -> ok = step(m, party, 0, 1, 2, force);
            case 2 -> ok = step(m, party, -1, 0, 4, force);
            case 3 -> ok = step(m, party, 1, 0, 6, force);
            case 4 -> ok = step(m, party, 0, -1, 8, force);
            case 5 -> ok = step(m, party, -1, 1, 0, force);
            case 6 -> ok = step(m, party, 1, 1, 0, force);
            case 7 -> ok = step(m, party, -1, -1, 0, force);
            case 8 -> ok = step(m, party, 1, -1, 0, force);
            case 12 -> {
                if (door != null) doorStep(m, party);
                else ok = step(m, party, dxOf(dir), dyOf(dir), dir, force);
            }
            case 13 -> {
                if (recoil == null) ok = step(m, party, -dxOf(dir), -dyOf(dir), 0, force);
                else for (var player : party) {
                    var back = returnStep(recoil, m, player.getUUID(), m.cellX(player.getBlockX()), m.cellY(player.getBlockZ()));
                    if (back == null) continue;
                    begin(List.of(player), back.dx, back.dy, Math.hypot(back.dx, back.dy), 0);
                    break;
                }
            }
            case 14 -> jump(m, party, num(p, 0), num(p, 1));
            case 15 -> waitTicks = Math.max(1, (num(p, 0) + 2) / 3);
            case 16 -> turn(party, 2);
            case 17 -> turn(party, 4);
            case 18 -> turn(party, 6);
            case 19 -> turn(party, 8);
            case 20 -> turn(party, switch (dir) { case 2 -> 4; case 4 -> 8; case 8 -> 6; default -> 2; });
            case 21 -> turn(party, switch (dir) { case 2 -> 6; case 6 -> 8; case 8 -> 4; default -> 2; });
            case 22 -> turn(party, 10 - dir);
            case 29 -> speed = Math.clamp(num(p, 0), 1, 6);
            case 35 -> directionFix = true;
            case 36 -> directionFix = false;
            case 37 -> through = true;
            case 38 -> through = false;
            case 44 -> StoryAudio.routeSe(p);               // play SE
            default -> { }                                  // animations, opacity, graphics: not of a player here
        }
        if (ok || skippable) { ip++; blocked = 0; }
        else {
            // One retry per tick gives ordinary scenes the same timeout as NPCs.
            if (!walkingScene) waitTicks = 1;
            blocked++;
        }
    }

    record ReturnStep(int dx, int dy) {}

    // Only the entrant can return to the adjacent tile they just left. A delayed CE
    // must not move their replacement, or force a step into a wall based on camera yaw.
    static ReturnStep returnStep(PendingCommons.Entry entry, MapLayout m, UUID who, int x, int y) {
        if (entry.map() != m.mapId() || !who.equals(entry.who()) || x != entry.x() || y != entry.y()) return null;
        int dx = entry.fromX() - x, dy = entry.fromY() - y;
        if (Math.max(Math.abs(dx), Math.abs(dy)) != 1 || m.top(entry.fromX(), entry.fromY()) == MapLayout.NO_TOP)
            return null;
        return new ReturnStep(dx, dy);
    }

    private static void jump(MapLayout m, List<ServerPlayer> party, int sx, int sy) {
        var jumpers = party;
        if (regionJump != null || cathedral) {
            jumpers = party.stream().filter(player -> {
                int x = m.cellX(player.getBlockX()), y = m.cellY(player.getBlockZ());
                return cathedral ? cathedralLaunch(m, x, y, sx, sy) : regionJump.takeoff(m, x, y);
            }).toList();
        }
        if (jumpers.isEmpty()) return;
        double distance = Math.hypot(sx, sy);
        begin(jumpers, sx, sy, Math.max(1.0, distance), 1.2 + 0.4 * distance);
        if (cathedral) for (var player : jumpers) {
            int x = m.cellX(player.getBlockX()), y = m.cellY(player.getBlockZ());
            FROM.put(player.getUUID(), new Vec3(m.ox() + (x + 0.5) * MapLayout.BLOCKS, m.top(x, y) + 1.0,
                    m.oz() + (y + 0.5) * MapLayout.BLOCKS));
        }
        if (sx != 0 || sy != 0) turn(jumpers, Math.abs(sx) > Math.abs(sy) ? (sx > 0 ? 6 : 4) : (sy > 0 ? 2 : 8));
    }

    static boolean cathedralLaunch(MapLayout m, int x, int y, int sx, int sy) {
        return m.mapId() == 34 && (x == 38 || x == 39) && sx == 0
                && (y == 21 && sy == 5 || y == 26 && sy == 3)
                && m.top(x, y) != MapLayout.NO_TOP && m.top(x, y + sy) != MapLayout.NO_TOP;
    }

    // Sample the arc from the takeoff, never from the last tick's already elevated feet or a stair below.
    static double jumpY(MapLayout m, Vec3 from, int sx, int sy, double progress, double height) {
        int x = m.cellX((int) Math.floor(from.x)), y = m.cellY((int) Math.floor(from.z));
        int top = m.top(x + sx, y + sy);
        double landing = top == MapLayout.NO_TOP ? from.y : top + 1.0;
        if (progress >= 1) return landing;
        double slope = progress;
        // Clear the one-block lip on takeoff. On the second jump the first half is
        // still over the roof, with the nineteen-block drop beyond its south edge.
        if (cathedralLaunch(m, x, y, sx, sy))
            slope = sy == 5 ? Math.min(1, progress * sy * MapLayout.BLOCKS) : Math.max(0, 2 * progress - 1);
        return from.y + (landing - from.y) * slope + Math.sin(Math.PI * progress) * height;
    }

    /** A forward step followed by 201 in the same branch (1/e6, e31, e85, 51/e33). Match the actual route
     * object: after a transfer the old event ID can refer to an unrelated door on the new map. */
    static StoryData.Event transferDoor(int map, int eventId, RObject r) {
        if (eventId <= 0 || !r.b("wait") || r.list("list").stream().noneMatch(o -> o instanceof RObject c && c.i("code") == 12))
            return null;
        var e = StoryData.event(map, eventId);
        if (e == null) return null;
        for (var page : e.pages()) {
            int depth = -1;
            for (var cmd : page.list()) {
                if (cmd.code() == 205 && cmd.i(0) == -1) {
                    depth = cmd.params().size() > 1 && cmd.params().get(1) == r ? cmd.indent() : -1;
                } else if (depth >= 0) {
                    if (cmd.indent() < depth) break;
                    if (cmd.indent() == depth && cmd.code() == 201) return e;
                }
            }
        }
        return null;
    }

    private static void doorStep(MapLayout m, List<ServerPlayer> party) {
        if (party.isEmpty()) return;
        ServerPlayer actor = StoryRunner.heroPlayer(party.getFirst().level().getServer());
        if (actor == null || !party.contains(actor)) return;
        int dir = dirOf(actor.getYRot());
        StoryData.Passage pass = through ? null : StoryData.passage(mapId);
        begin(party, dxOf(dir), dyOf(dir), 1, 0);
        for (ServerPlayer p : party) {
            AABB body = p.getDimensions(Pose.STANDING).makeBoundingBox(p.position());
            if (!clearDoorStep(m, door, dir, pass, body, box -> p.level().noCollision(p, box)))
                FROM.remove(p.getUUID());
        }
        // The script still plays the sound/fade and transfers everybody, including distant companions.
        if (FROM.isEmpty()) along = 1;
    }

    /** Check the swept standing body, including a player's offset from the tile centre. */
    static boolean clearDoorStep(MapLayout m, StoryData.Event door, int dir, StoryData.Passage pass,
                                 AABB body, Predicate<AABB> empty) {
        Vec3 centre = body.getCenter();
        int x = m.cellX((int) Math.floor(centre.x)), y = m.cellY((int) Math.floor(centre.z));
        int sx = dxOf(dir), sy = dyOf(dir);
        if (x + sx != door.x() || y + sy != door.y()) return false;
        return companionStep(m, pass, sx, sy, body, empty);
    }

    private static ServerPlayer lead(List<ServerPlayer> party) {
        if (walkingScene && party.size() > 1) {
            var owner = StoryRunner.heroPlayer(party.getFirst().level().getServer());
            if (owner != null && party.contains(owner)) return owner;
        }
        return party.getFirst();
    }

    // The speaker's route cannot make the floor under somebody else's next step safe.
    // Check companions at their actual offsets and leave anyone blocked in place.
    static boolean companionStep(MapLayout m, StoryData.Passage pass, int sx, int sy, AABB body,
                                 Predicate<AABB> empty) {
        var centre = body.getCenter();
        int x = m.cellX((int) Math.floor(centre.x)), y = m.cellY((int) Math.floor(centre.z));
        int top = m.top(x, y);
        if (top == MapLayout.NO_TOP || m.top(x + sx, y + sy) != top || Math.abs(body.minY - top - 1) > 1e-5)
            return false;
        if (pass != null && (sx == 0 || sy == 0)) {
            int d = sy > 0 ? 2 : sy < 0 ? 8 : sx < 0 ? 4 : 6;
            if (!pass.passable(x, y, d) || !pass.passable(x + sx, y + sy, 10 - d)) return false;
        }
        double bx = sx * MapLayout.BLOCKS, bz = sy * MapLayout.BLOCKS;
        return empty.test(body.expandTowards(bx, 0, bz)) && !empty.test(body.move(bx, -0.05, bz));
    }

    /** One step of (sx, sy) cells, turning to {@code face} (0: as they are); false when the map blocks it. */
    private static boolean step(MapLayout m, List<ServerPlayer> party, int sx, int sy, int face, boolean force) {
        if (face != 0) turn(party, face);
        if (party.isEmpty()) return true;
        ServerPlayer lead = lead(party);
        int cx = m.cellX(lead.getBlockX()), cy = m.cellY(lead.getBlockZ());
        if (walkingScene && !through && !m.inside(cx + sx, cy + sy)) return true;
        if (!through && !force) {
            StoryData.Passage pass = StoryData.passage(mapId);
            int d = sy > 0 ? 2 : sy < 0 ? 8 : sx < 0 ? 4 : 6;
            if (pass != null && (sx == 0 || sy == 0) && (!pass.passable(cx, cy, d) || !pass.passable(cx + sx, cy + sy, 10 - d))) return false;
            if (!m.inside(cx + sx, cy + sy) || m.top(cx + sx, cy + sy) == MapLayout.NO_TOP) return false;
        }
        if (walkingScene && !through && m.top(cx + sx, cy + sy) == MapLayout.NO_TOP) return true;
        begin(party, sx, sy, Math.max(1.0, Math.hypot(sx, sy)), 0);
        if (walkingScene && !through && party.size() > 1) {
            var pass = StoryData.passage(mapId);
            for (var p : party) if (p != lead && !companionStep(m, pass, sx, sy,
                    p.getDimensions(Pose.STANDING).makeBoundingBox(p.position()), box -> p.level().noCollision(p, box)))
                FROM.remove(p.getUUID());
        }
        return true;
    }

    private static void begin(List<ServerPlayer> party, int sx, int sy, double len, double jump) {
        dx = sx;
        dy = sy;
        stepLen = len;
        jumpH = jump;
        along = sx == 0 && sy == 0 && jump == 0 ? 1 : 0;
        FROM.clear();
        for (ServerPlayer p : party) FROM.put(p.getUUID(), p.position());
    }

    private static void turn(List<ServerPlayer> party, int dir) {
        if (directionFix) return; // e.g. 2/e58p0: step backwards while still facing the mirror
        float yaw = switch (dir) { case 4 -> 90F; case 6 -> -90F; case 8 -> 180F; default -> 0F; };
        for (ServerPlayer p : party) {
            p.teleportTo((ServerLevel) p.level(), p.getX(), p.getY(), p.getZ(), Set.of(), yaw, p.getXRot(), true);
            p.setYHeadRot(yaw);
        }
    }

    /** The game's direction (2/4/6/8) a player looks in by their yaw. */
    static int dirOf(float yaw) {
        float a = ((yaw % 360) + 360) % 360;
        if (a < 45 || a >= 315) return 2;
        if (a < 135) return 4;
        if (a < 225) return 8;
        return 6;
    }

    private static int dxOf(int dir) { return dir == 4 ? -1 : dir == 6 ? 1 : 0; }
    private static int dyOf(int dir) { return dir == 2 ? 1 : dir == 8 ? -1 : 0; }

    private static int num(List<Object> p, int i) {
        return p.size() > i && p.get(i) instanceof Number n ? n.intValue() : 0;
    }

    private static MapLayout layout(ServerLevel level) {
        for (MapLayout m : MapPlacements.get(level).maps()) if (m.mapId() == mapId) return m;
        return null;
    }

    private static List<ServerPlayer> party(ServerLevel level, MapLayout m) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : level.players()) if (!p.isSpectator() && m.covers(p.getBlockX(), p.getBlockZ())) out.add(p);
        return out;
    }
}
