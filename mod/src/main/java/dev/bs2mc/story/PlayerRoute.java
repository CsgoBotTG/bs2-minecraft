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
 * players who can walk safely into the opening. The sewer jump only takes players on its launch strip.
 */
public final class PlayerRoute {
    private PlayerRoute() {}

    private static List<Object> route;
    private static StoryData.Event door;
    private static int ip, waitTicks, speed = 4, blocked, mapId;
    private static boolean repeat, skippable, through, directionFix, sewer;
    /** A step under way: its cells, how far along (0-1), each player's start. */
    private static int dx, dy;
    private static double along = 1, stepLen, jumpH;
    private static final Map<UUID, Vec3> FROM = new HashMap<>();

    /** Starts {@code r} on the party (on map {@code onMap}); the event waiting on it asks the supplier. */
    public static BooleanSupplier start(MinecraftServer server, int onMap, RObject r, int eventId) {
        route = r.list("list");
        door = transferDoor(onMap, eventId, r);
        sewer = onMap == 56 && r == sewerJump();
        repeat = r.b("repeat");
        skippable = r.b("skippable");
        ip = 0;
        waitTicks = 0;
        blocked = 0;
        along = 1;
        if (mapId != onMap) directionFix = false;
        mapId = onMap;
        return () -> !active();
    }

    static boolean active() {
        return route != null || along < 1;
    }

    public static void reset() {
        route = null;
        door = null;
        along = 1;
        speed = 4;
        through = directionFix = sewer = false;
        FROM.clear();
    }

    /** Every server tick: the step goes on, or the route's next command. */
    public static void tick(MinecraftServer server) {
        if (!active()) return;
        ServerLevel level = server.getLevel(MapWorld.WONDERLAND);
        MapLayout m = level == null ? null : layout(level);
        if (m == null) { route = null; along = 1; return; }
        List<ServerPlayer> party = party(level, m);
        if (along < 1) {
            along = Math.min(1, along + 3.0 * Math.pow(2, speed) / 256.0 / Math.max(stepLen, 1e-3));
            for (ServerPlayer p : party) {
                Vec3 from = FROM.get(p.getUUID());
                if (from == null) continue;
                double x = from.x + dx * MapLayout.BLOCKS * along, z = from.z + dy * MapLayout.BLOCKS * along;
                double y;
                if (jumpH > 0) y = jumpY(m, from, dx, dy, along, jumpH);
                else {
                    int top = m.top(m.cellX((int) Math.floor(x)), m.cellY((int) Math.floor(z)));
                    y = top == MapLayout.NO_TOP ? p.getY() : top + 1.0;
                }
                if (door != null && !level.noCollision(p, p.getDimensions(Pose.STANDING).makeBoundingBox(x, y, z))) {
                    FROM.remove(p.getUUID());  // The opening closed during the step.
                    continue;
                }
                p.teleportTo(level, x, y, z, Set.of(), p.getYRot(), p.getXRot(), true);
                p.resetFallDistance();
            }
            return;
        }
        if (waitTicks > 0) { waitTicks--; return; }
        for (int guard = 0; guard < 64 && route != null && along >= 1 && waitTicks == 0; guard++) command(m, party);
    }

    private static void command(MapLayout m, List<ServerPlayer> party) {
        if (ip >= route.size() || !(route.get(ip) instanceof RObject c) || c.i("code") == 0) {
            if (repeat && route.size() > 1) ip = 0;
            else route = null;
            return;
        }
        List<Object> p = c.list("parameters");
        int code = c.i("code");
        int dir = party.isEmpty() ? 2 : dirOf(party.getFirst().getYRot());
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
            case 13 -> { ok = step(m, party, -dxOf(dir), -dyOf(dir), 0, force); }
            case 14 -> {                                    // a jump by (dx, dy): over whatever is between
                int jx = num(p, 0), jy = num(p, 1);
                var jumpers = sewer ? party.stream().filter(player -> sewerTakeoff(m,
                        m.cellX(player.getBlockX()), m.cellY(player.getBlockZ()))).toList() : party;
                if (jumpers.isEmpty()) break;
                double distance = Math.hypot(jx, jy);
                begin(jumpers, jx, jy, Math.max(1.0, distance), 1.2 + 0.4 * distance);
                if (jx != 0 || jy != 0) turn(jumpers, Math.abs(jx) > Math.abs(jy) ? (jx > 0 ? 6 : 4) : (jy > 0 ? 2 : 8));
            }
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
        else { waitTicks = 1; blocked++; }
    }

    // Sample the arc from the takeoff, never from the last tick's already elevated feet or a stair below.
    static double jumpY(MapLayout m, Vec3 from, int sx, int sy, double progress, double height) {
        int top = m.top(m.cellX((int) Math.floor(from.x)) + sx, m.cellY((int) Math.floor(from.z)) + sy);
        double landing = top == MapLayout.NO_TOP ? from.y : top + 1.0;
        if (progress >= 1) return landing;
        return from.y + (landing - from.y) * progress + Math.sin(Math.PI * progress) * height;
    }

    static boolean sewerTakeoff(MapLayout m, int x, int y) {
        return m.mapId() == 56 && StoryData.region(56, x, y) == 9 && m.top(x, y + 4) != MapLayout.NO_TOP;
    }

    /** Only this sound and jump can run alongside a pursuit without the foreground interpreter. */
    static RObject sewerJump() {
        var ce = StoryData.common(211);
        return ce == null || ce.trigger() != 0 ? null : sewerJump(ce.list());
    }

    static RObject sewerJump(List<StoryData.Cmd> list) {
        if (list.size() != 6 || list.stream().anyMatch(c -> c.indent() != 0)
                || list.get(0).code() != 250 || list.get(0).params().size() != 1
                || !(list.get(0).params().getFirst() instanceof RObject se) || !se.s("name").equals("Bow2")
                || se.i("volume") != 80 || se.i("pitch") != 100 || list.get(5).code() != 0) return null;
        var move = list.get(1);
        if (move.code() != 205 || move.i(0) != -1 || move.params().size() != 2
                || !(move.params().get(1) instanceof RObject r) || !r.b("wait") || r.b("repeat") || r.b("skippable"))
            return null;
        var steps = r.list("list");
        int[] codes = {37, 14, 38, 0};
        if (steps.size() != codes.length) return null;
        for (int i = 0; i < codes.length; i++) {
            var params = i == 1 ? List.of(0, 4) : List.of();
            if (!(steps.get(i) instanceof RObject cmd) || cmd.i("code") != codes[i]
                    || !cmd.list("parameters").equals(params)) return null;
            if (i == 3) break;
            var line = list.get(2 + i);
            if (line.code() != 505 || line.params().size() != 1 || !(line.params().getFirst() instanceof RObject copy)
                    || copy.i("code") != codes[i] || !copy.list("parameters").equals(params)) return null;
        }
        return r;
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
        if (pass != null && (!pass.passable(x, y, dir) || !pass.passable(door.x(), door.y(), 10 - dir))) return false;
        int top = m.top(x, y);
        if (top == MapLayout.NO_TOP || m.top(door.x(), door.y()) != top || Math.abs(body.minY - (top + 1.0)) > 1e-5) return false;
        double bx = sx * MapLayout.BLOCKS, bz = sy * MapLayout.BLOCKS;
        return empty.test(body.expandTowards(bx, 0, bz)) && !empty.test(body.move(bx, -0.05, bz));
    }

    /** One step of (sx, sy) cells, turning to {@code face} (0: as they are); false when the map blocks it. */
    private static boolean step(MapLayout m, List<ServerPlayer> party, int sx, int sy, int face, boolean force) {
        if (face != 0) turn(party, face);
        if (party.isEmpty()) return true;
        ServerPlayer lead = party.getFirst();
        int cx = m.cellX(lead.getBlockX()), cy = m.cellY(lead.getBlockZ());
        if (!through && !force) {
            StoryData.Passage pass = StoryData.passage(mapId);
            int d = sy > 0 ? 2 : sy < 0 ? 8 : sx < 0 ? 4 : 6;
            if (pass != null && (sx == 0 || sy == 0) && (!pass.passable(cx, cy, d) || !pass.passable(cx + sx, cy + sy, 10 - d))) return false;
            if (!m.inside(cx + sx, cy + sy) || m.top(cx + sx, cy + sy) == MapLayout.NO_TOP) return false;
        }
        begin(party, sx, sy, Math.max(1.0, Math.hypot(sx, sy)), 0);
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
