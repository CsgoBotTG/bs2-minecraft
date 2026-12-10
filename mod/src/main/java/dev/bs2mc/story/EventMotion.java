package dev.bs2mc.story;

import dev.bs2mc.data.RObject;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Where the events of a map are and which way they look while the party is on it, as their move routes (Set Move
 * Route, 205) change it - a port of the game's Game_Character move commands: steps (straight, diagonal, forward,
 * back, at random, toward and away from the player), jumps, waits, turns, switches, speed, walking through, turning
 * invisible, another picture. In cells (fractions while a step is under way) and the game's directions (2/4/6/8).
 * Forgotten when the party leaves the map: there, as in the game, they stand where the map puts them again.
 */
public final class EventMotion {
    /** One event's state on the map. */
    public static final class State {
        public double x, y;                       // cells (where it is drawn, between two cells during a step)
        int tx, ty;                               // the cell it goes to / stands on
        public int dir;
        int speed;
        public boolean through, transparent;
        public String graphic;                    // null: the page's own picture
        public int graphicIndex;
        StoryData.Page page;
        List<Object> route;
        int ip, waitTicks;
        boolean repeat;
        double jumpLeft;                          // (a jump: how far up it is drawn, in cells - fades to 0)

        /** The cell it stands on (or is stepping onto). */
        public int cellX() { return tx; }
        public int cellY() { return ty; }

        boolean moving() {
            return Math.abs(x - tx) > 1e-6 || Math.abs(y - ty) > 1e-6;
        }
    }

    private static final Map<Long, State> STATES = new HashMap<>();
    private static final Random RANDOM = new Random();

    private EventMotion() {}

    private static long key(int mapId, int eventId) {
        return ((long) mapId << 32) | eventId;
    }

    /** Event {@code e}'s state on map {@code mapId}, made where the map puts it; its page (picture, speed) brought up to date. */
    public static State of(int mapId, StoryData.Event e, StoryData.Page page) {
        State s = STATES.computeIfAbsent(key(mapId, e.id()), k -> {
            State n = new State();
            n.x = n.tx = e.x();
            n.y = n.ty = e.y();
            n.dir = page == null ? 2 : page.direction();
            n.speed = page == null ? 3 : page.moveSpeed();
            return n;
        });
        if (s.page != page) {                     // another page: its own picture, direction and speed (the game: refresh)
            s.page = page;
            s.graphic = null;
            s.transparent = false;
            s.through = page != null && page.through();
            if (page != null) { s.dir = page.direction(); s.speed = page.moveSpeed(); }
        }
        return s;
    }

    /** The cell event {@code eventId} of map {@code mapId} is on now: {x, y}, or null when it has not moved. */
    public static int[] cell(int mapId, int eventId) {
        State s = STATES.get(key(mapId, eventId));
        return s == null ? null : new int[] {s.tx, s.ty};
    }

    /** The map the party left: its events go back to their places. */
    public static void forget(int mapId) {
        STATES.keySet().removeIf(k -> (int) (k >> 32) == mapId);
    }

    public static void reset() {
        STATES.clear();
    }

    /** A move route for event {@code e}: returns whether it is done (a repeating one never is). */
    public static java.util.function.BooleanSupplier start(int mapId, StoryData.Event e, StoryData.Page page, RObject route) {
        State s = of(mapId, e, page);
        s.route = route.list("list");
        s.repeat = route.b("repeat");
        s.ip = 0;
        s.waitTicks = 0;
        return () -> s.route == null;
    }

    /**
     * Every tick: steps go on, routes run their next command. {@code player}: the cell of the nearest player, for
     * "toward / away from the player" ({x, y}, or null).
     */
    public static void tick(int mapId, StoryState story, int[] player) {
        for (Map.Entry<Long, State> en : STATES.entrySet()) {
            if ((int) (en.getKey() >> 32) != mapId) continue;
            State s = en.getValue();
            if (s.moving()) {
                double step = 3.0 * Math.pow(2, s.speed) / 256.0;     // the game: 2^speed / 256 cells a frame, 3 frames a tick
                s.x = approach(s.x, s.tx, step);
                s.y = approach(s.y, s.ty, step);
                s.jumpLeft = Math.max(0, s.jumpLeft - step);
                continue;
            }
            if (s.waitTicks > 0) { s.waitTicks--; continue; }
            if (s.route == null) continue;
            for (int guard = 0; guard < 64 && s.route != null && !s.moving() && s.waitTicks == 0; guard++) command(mapId, (int) (en.getKey() & 0xFFFFFFFFL), s, story, player);
        }
    }

    private static double approach(double v, double to, double d) {
        return v < to ? Math.min(to, v + d) : Math.max(to, v - d);
    }

    private static void command(int mapId, int eventId, State s, StoryState story, int[] player) {
        if (s.ip >= s.route.size()) {
            if (s.repeat && !s.route.isEmpty()) s.ip = 0; else { s.route = null; return; }
        }
        if (!(s.route.get(s.ip++) instanceof RObject c)) return;
        List<Object> p = c.list("parameters");
        int code = c.i("code");
        switch (code) {
            case 0 -> { if (s.repeat) s.ip = 0; else s.route = null; }
            case 1 -> step(s, 0, 1, 2);
            case 2 -> step(s, -1, 0, 4);
            case 3 -> step(s, 1, 0, 6);
            case 4 -> step(s, 0, -1, 8);
            case 5 -> step(s, -1, 1, s.dir);
            case 6 -> step(s, 1, 1, s.dir);
            case 7 -> step(s, -1, -1, s.dir);
            case 8 -> step(s, 1, -1, s.dir);
            case 9 -> { int d = 2 * (1 + RANDOM.nextInt(4)); stepDir(s, d); }
            case 10, 11, 25, 26 -> {
                if (player == null) break;
                int dx = player[0] - s.tx, dy = player[1] - s.ty;
                if (code == 11 || code == 26) { dx = -dx; dy = -dy; }
                int d = Math.abs(dx) > Math.abs(dy) ? (dx > 0 ? 6 : 4) : (dy > 0 ? 2 : dy < 0 ? 8 : s.dir);
                if (code <= 11) stepDir(s, d); else s.dir = d;
            }
            case 12 -> stepDir(s, s.dir);
            case 13 -> { int keep = s.dir; stepDir(s, 10 - s.dir); s.dir = keep; }
            case 14 -> {                                             // jump by (dx, dy)
                int dx = num(p, 0), dy = num(p, 1);
                s.tx += dx;
                s.ty += dy;
                s.jumpLeft = Math.max(1.0, Math.hypot(dx, dy));
                if (Math.abs(dx) > Math.abs(dy)) s.dir = dx > 0 ? 6 : 4; else if (dy != 0) s.dir = dy > 0 ? 2 : 8;
            }
            case 15 -> s.waitTicks = Math.max(1, (num(p, 0) + 2) / 3);
            case 16 -> s.dir = 2;
            case 17 -> s.dir = 4;
            case 18 -> s.dir = 6;
            case 19 -> s.dir = 8;
            case 20 -> s.dir = switch (s.dir) { case 2 -> 4; case 4 -> 8; case 8 -> 6; default -> 2; };
            case 21 -> s.dir = switch (s.dir) { case 2 -> 6; case 6 -> 8; case 8 -> 4; default -> 2; };
            case 22 -> s.dir = 10 - s.dir;
            case 23 -> s.dir = RANDOM.nextBoolean() ? switch (s.dir) { case 2 -> 4; case 4 -> 8; case 8 -> 6; default -> 2; }
                    : switch (s.dir) { case 2 -> 6; case 6 -> 8; case 8 -> 4; default -> 2; };
            case 24 -> s.dir = 2 * (1 + RANDOM.nextInt(4));
            case 27 -> story.setSw(num(p, 0), true);
            case 28 -> story.setSw(num(p, 0), false);
            case 29 -> s.speed = num(p, 0);
            case 37 -> s.through = true;
            case 38 -> s.through = s.page != null && s.page.through();
            case 39 -> s.transparent = true;
            case 40 -> s.transparent = false;
            case 41 -> {
                s.graphic = p.size() > 0 && p.get(0) instanceof String g ? g : "";
                s.graphicIndex = num(p, 1);
            }
            default -> {}                                           // frequency, animations, opacity, sounds, scripts
        }
    }

    private static void stepDir(State s, int d) {
        switch (d) {
            case 2 -> step(s, 0, 1, 2);
            case 4 -> step(s, -1, 0, 4);
            case 6 -> step(s, 1, 0, 6);
            default -> step(s, 0, -1, 8);
        }
    }

    private static void step(State s, int dx, int dy, int dir) {
        s.dir = dir;
        s.tx += dx;
        s.ty += dy;
    }

    private static int num(List<Object> p, int k) {
        return k < p.size() && p.get(k) instanceof Number n ? n.intValue() : 0;
    }
}
