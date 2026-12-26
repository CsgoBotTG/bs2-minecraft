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
        int opacity = 255;
        public String graphic;                    // null: the page's own picture
        public int graphicIndex;
        StoryData.Page page;
        List<Object> route;                       // the forced route (Set Move Route), null: none
        int ip, waitTicks;
        boolean repeat, skippable;
        List<Object> own;                         // the page's own route (move type "custom")
        int ownIp, stopTicks;
        boolean ownRepeat, ownSkippable, locked;
        int wanderFreq;                           // >0: wanders at random at this frequency whatever its page says (a roaming monster)
        int blocked;                              // ticks the forced route's step has been blocked
        int jumpPeak, jumpFrames;                 // Game_Character#jump, in original frames
        boolean appearanceDirty = true;
        int eventId;                              // whose state it is

        /** The cell it stands on (or is stepping onto). */
        public int cellX() { return tx; }
        public int cellY() { return ty; }

        boolean moving() {
            return jumpFrames > 0 || Math.abs(x - tx) > 1e-6 || Math.abs(y - ty) > 1e-6;
        }

        /** Game_CharacterBase#jump_height, pixels to cells. */
        double jumpHeight() {
            return jumpFrames * (2 * jumpPeak - jumpFrames) / 64.0;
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
            n.eventId = e.id();
            n.x = n.tx = e.x();
            n.y = n.ty = e.y();
            // Hanover: after checking the ticket, 45/e11 steps southeast before setting S428.
            // A reloaded p1 only speaks. Spawning on p0's cell would seal the train entrance again.
            if (mapId == 45 && e.id() == 11 && e.x() == 16 && e.y() == 11 && page != null
                    && page.cond().switch1() && page.cond().switch1Id() == 428) {
                n.x = n.tx = 17;
                n.y = n.ty = 12;
            }
            n.dir = page == null ? 2 : page.direction();
            n.speed = page == null ? 3 : page.moveSpeed();
            return n;
        });
        if (s.page != page) {                     // another page: its own picture, direction and speed (the game: refresh)
            s.appearanceDirty = true;
            s.page = page;
            s.graphic = null;
            // Opacity and transparency belong to the route, not the page (51/e59 returns via e96 or e97).
            s.through = page != null && page.through();
            if (page != null) { s.dir = page.direction(); s.speed = page.moveSpeed(); }
            RObject r = page == null ? null : page.moveRoute();
            s.own = r == null ? null : r.list("list");
            s.ownRepeat = r == null || r.b("repeat");
            s.ownSkippable = r != null && r.b("skippable");
            s.ownIp = 0;
        }
        return s;
    }

    enum Contact { NONE, STEP, BUMP }

    /** A route can remove a barrier without a page change (52/e22, CE40). */
    static Contact contact(int mapId, StoryData.Event e, StoryData.Page page) {
        if (page == null || (page.trigger() != 1 && page.trigger() != 2)) return Contact.NONE;
        if (page.priority() != 1) return Contact.STEP;
        State s = of(mapId, e, page);
        if (!s.through) return Contact.BUMP;
        // Preserve passable triggers authored as such, e.g. the exit 29/e5.
        return page.through() && !s.transparent && s.opacity > 0 ? Contact.STEP : Contact.NONE;
    }

    /** The cell event {@code eventId} of map {@code mapId} is on now: {x, y}, or null when it has not moved. */
    public static int[] cell(int mapId, int eventId) {
        State s = STATES.get(key(mapId, eventId));
        return s == null ? null : new int[] {s.tx, s.ty};
    }

    /** The direction event {@code eventId} of map {@code mapId} faces now (2/4/6/8), or 0 when it has not moved. */
    public static int dir(int mapId, int eventId) {
        State s = STATES.get(key(mapId, eventId));
        return s == null ? 0 : s.dir;
    }

    /** Set Event Location: there at once, its route forgotten (the game: moveto). */
    public static void place(int mapId, StoryData.Event e, StoryData.Page page, int x, int y, int dir) {
        State s = of(mapId, e, page);
        s.x = s.tx = x;
        s.y = s.ty = y;
        s.jumpFrames = 0;
        if (dir > 0) s.dir = dir;
    }

    /** The map the party left: its events go back to their places. */
    public static void forget(int mapId) {
        STATES.keySet().removeIf(k -> (int) (k >> 32) == mapId);
    }

    public static void reset() {
        STATES.clear();
    }

    /** A move route for event {@code e}: returns whether it is done (a repeating one never is). */
    /** A forced route's step blocked this long (ticks, 3 s) is taken through whatever blocks it. */
    static final int BLOCKED_TICKS = 60;

    public static java.util.function.BooleanSupplier start(int mapId, StoryData.Event e, StoryData.Page page, RObject route) {
        State s = of(mapId, e, page);
        s.blocked = 0;
        s.route = route.list("list");
        s.repeat = route.b("repeat");
        s.skippable = route.b("skippable");
        s.ip = 0;
        s.waitTicks = 0;
        return () -> s.route == null;
    }

    /**
     * Event {@code eventId} starts running (talked to, touched): as the game's Game_Event#lock it stops wandering and
     * turns to the player at {@code player} ({x, y}, null: does not turn) - unless its page fixes its direction.
     */
    public static void lock(int mapId, int eventId, int[] player) {
        State s = STATES.get(key(mapId, eventId));
        if (s == null) return;
        s.locked = true;
        if (player != null && !s.moving()) {
            int d = toward(s, player[0], player[1]);
            if (d != 0) s.dir = d;
        }
    }

    /** Event {@code eventId} wanders at random (frequency 1-5; speed 1-6, 0: its own), or not ({@code freq} 0). */
    public static void wander(int mapId, int eventId, int speed, int freq) {
        State s = STATES.get(key(mapId, eventId));
        if (s == null) return;
        // A stationary sentry can still use a symbol route for detection.
        if (s.page == null || s.page.moveType() == 0) freq = 0;
        if (freq > 0 && s.wanderFreq == 0 && speed > 0) s.speed = speed;
        s.wanderFreq = freq;
    }

    static void unlock(int mapId, int eventId) {
        State state = STATES.get(key(mapId, eventId));
        if (state != null) state.locked = false;
    }

    /** The event it ran is over: every event wanders again. */
    public static void unlockAll() {
        for (State s : STATES.values()) s.locked = false;
    }

    /** Events that walked into a player this tick: {map, event, cell x, cell y} - MapEvents starts them. */
    static final List<int[]> TOUCHED = new java.util.ArrayList<>();

    /** What an event bumps into on its map this tick: the passage, the cells of the players, the story (for the others). */
    private record Ground(int mapId, StoryData.Passage passage, List<int[]> players, StoryState story) {}

    /**
     * Every tick: steps go on, routes run their next command, events that wander (their page's move type: at random,
     * toward the player, their own route) take their next step. {@code players}: the cells of the players on the map
     * ({x, y}) - the nearest one is "the player" of "toward / away from the player".
     */
    public static void tick(int mapId, StoryState story, List<int[]> players) {
        // A spectator can keep the level loaded while the last rider is offline.
        if (players.isEmpty() && PlayerRoute.ridingOn(mapId)) return;
        Ground g = new Ground(mapId, StoryData.passage(mapId), players, story);
        for (Map.Entry<Long, State> en : STATES.entrySet()) {
            if ((int) (en.getKey() >> 32) != mapId) continue;
            State s = en.getValue();
            if (s.jumpFrames > 0) {
                // Update three original frames per tick, landing exactly on the destination.
                int frames = Math.min(3, s.jumpFrames);
                s.x += (s.tx - s.x) * frames / s.jumpFrames;
                s.y += (s.ty - s.y) * frames / s.jumpFrames;
                s.jumpFrames -= frames;
                continue;
            }
            s.jumpPeak = 0; // keep the landing tick for jumps on the spot
            if (s.moving()) {
                double step = 3.0 * Math.pow(2, s.speed) / 256.0;     // the game: 2^speed / 256 cells a frame, 3 frames a tick
                s.x = approach(s.x, s.tx, step);
                s.y = approach(s.y, s.ty, step);
                // 330/e2 reverses with the riders. Queue its next step on the landing tick.
                if (mapId != 330 || s.eventId != 2 || s.dir != 2 || s.route == null || s.moving()) continue;
            }
            if (s.waitTicks > 0) { s.waitTicks--; continue; }
            int[] player = nearest(s, players);
            if (s.route != null) {
                for (int guard = 0; guard < 64 && s.route != null && !s.moving() && s.waitTicks == 0; guard++) command(g, s, true, player);
                continue;
            }
            int type = s.wanderFreq > 0 ? 1 : s.page == null ? 0 : s.page.moveType();
            if (s.locked || type == 0) continue;
            // A contact patrol can join without a symbol lock. The saved battle owns its cell.
            if (story.battleFor(mapId, s.eventId) != null && PatrolGroup.accepts(mapId, s.eventId, s.page)) continue;
            if (player == null || Math.abs(player[0] - s.tx) + Math.abs(player[1] - s.ty) > 24) continue;   // (the game: near the screen)
            s.stopTicks++;
            int freq = s.wanderFreq > 0 ? s.wanderFreq : s.page.moveFrequency();
            if (s.stopTicks <= 10 * (5 - Math.clamp(freq, 1, 5))) continue;   // 30·(5−frequency) frames
            switch (type) {
                case 1 -> randomStep(g, s);
                case 2 -> {
                    boolean near = Math.abs(player[0] - s.tx) + Math.abs(player[1] - s.ty) < 20;
                    int r = RANDOM.nextInt(6);
                    if (!near || r == 4) randomStep(g, s);
                    else if (r == 5) go(g, s, s.dir);
                    else go(g, s, toward(s, player[0], player[1]));
                }
                default -> {
                    for (int guard = 0; guard < 64 && s.own != null && !s.moving() && s.waitTicks == 0 && s.stopTicks > 0; guard++)
                        command(g, s, false, player);
                }
            }
        }
    }

    private static int[] nearest(State s, List<int[]> players) {
        int[] best = null;
        int bd = Integer.MAX_VALUE;
        for (int[] p : players) {
            int d = Math.abs(p[0] - s.tx) + Math.abs(p[1] - s.ty);
            if (d < bd) { bd = d; best = p; }
        }
        return best;
    }

    /** The direction toward (x, y) along its longer side (0: there already). */
    private static int toward(State s, int x, int y) {
        int dx = x - s.tx, dy = y - s.ty;
        if (dx == 0 && dy == 0) return 0;
        return Math.abs(dx) > Math.abs(dy) ? (dx > 0 ? 6 : 4) : (dy > 0 ? 2 : 8);
    }

    private static void randomStep(Ground g, State s) {
        go(g, s, 2 * (1 + RANDOM.nextInt(4)));
    }

    private static double approach(double v, double to, double d) {
        return v < to ? Math.min(to, v + d) : Math.max(to, v - d);
    }

    /**
     * The next command of the forced route ({@code forced}) or of the page's own one. A step that cannot be taken is
     * tried again next tick, unless the route may skip it (as the game).
     */
    private static void command(Ground g, State s, boolean forced, int[] player) {
        List<Object> list = forced ? s.route : s.own;
        int ip = forced ? s.ip : s.ownIp;
        boolean repeat = forced ? s.repeat : s.ownRepeat, skippable = forced ? s.skippable : s.ownSkippable;
        if (ip >= list.size() || !(list.get(ip) instanceof RObject c) || c.i("code") == 0) {   // the end
            if (repeat && list.size() > 1) { if (forced) s.ip = 0; else s.ownIp = 0; }
            else if (forced) s.route = null;
            else s.own = null;
            if (!forced) s.stopTicks = 0;      // (the game: the own route's next round after the wait)
            return;
        }
        List<Object> p = c.list("parameters");
        int code = c.i("code");
        if ((code >= 16 && code <= 26) || (code >= 37 && code <= 41)) s.appearanceDirty = true;
        boolean ok = true;
        // a scene's route blocked for long (a player standing in the way: in the game the player stood still while it
        // played, here they walk about): the step is taken through them, or the story would wait for ever
        boolean wasThrough = s.through;
        if (forced && s.blocked >= BLOCKED_TICKS) s.through = true;
        switch (code) {
            case 1 -> ok = go(g, s, 2);
            case 2 -> ok = go(g, s, 4);
            case 3 -> ok = go(g, s, 6);
            case 4 -> ok = go(g, s, 8);
            case 5 -> ok = diagonal(g, s, 4, 2);
            case 6 -> ok = diagonal(g, s, 6, 2);
            case 7 -> ok = diagonal(g, s, 4, 8);
            case 8 -> ok = diagonal(g, s, 6, 8);
            case 9 -> ok = go(g, s, 2 * (1 + RANDOM.nextInt(4)));
            case 10, 11, 25, 26 -> {
                if (player == null) break;
                int d = toward(s, player[0], player[1]);
                if (d == 0) break;
                if (code == 11 || code == 26) d = 10 - d;
                if (code <= 11) ok = go(g, s, d); else s.dir = d;
            }
            case 12 -> ok = go(g, s, s.dir);
            case 13 -> { int keep = s.dir; ok = go(g, s, 10 - s.dir); s.dir = keep; }
            case 14 -> {                                             // jump by (dx, dy)
                int dx = num(p, 0), dy = num(p, 1);
                s.tx += dx;
                s.ty += dy;
                s.jumpPeak = 10 + (int) Math.round(Math.hypot(dx, dy)) - s.speed;
                s.jumpFrames = 2 * s.jumpPeak;
                s.stopTicks = 0;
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
            case 27 -> g.story.setSw(num(p, 0), true);
            case 28 -> g.story.setSw(num(p, 0), false);
            case 29 -> s.speed = num(p, 0);
            case 37 -> s.through = true;
            case 38 -> s.through = false;
            case 39 -> s.transparent = true;
            case 40 -> s.transparent = false;
            case 42 -> s.opacity = Math.clamp(num(p, 0), 0, 255);
            case 41 -> {
                s.graphic = p.size() > 0 && p.get(0) instanceof String name ? name : "";
                s.graphicIndex = num(p, 1);
            }
            case 44 -> StoryAudio.routeSe(p);                       // play SE (wings flapping, steps...)
            default -> {}                                           // frequency, animations, scripts
        }
        if (forced && s.blocked >= BLOCKED_TICKS && code != 37 && code != 38) s.through = wasThrough;
        if (ok || skippable) {
            if (forced) { s.ip++; s.blocked = 0; } else s.ownIp++;
        } else {
            s.waitTicks = 1;                                        // blocked: the same step again next tick
            if (forced) s.blocked++;
        }
    }

    /** One cell in direction {@code d} (2/4/6/8), if it can go there; turns that way either way. */
    private static boolean go(Ground g, State s, int d) {
        s.dir = d;
        int dx = d == 4 ? -1 : d == 6 ? 1 : 0, dy = d == 2 ? 1 : d == 8 ? -1 : 0;
        if (!passable(g, s, s.tx, s.ty, d)) return false;
        s.tx += dx;
        s.ty += dy;
        s.stopTicks = 0;
        return true;
    }

    /** A diagonal step: open if one of the two ways around the corner is (Game_CharacterBase#diagonal_passable?). */
    private static boolean diagonal(Ground g, State s, int horz, int vert) {
        int dx = horz == 6 ? 1 : -1, dy = vert == 2 ? 1 : -1;
        if (s.dir == 10 - horz) s.dir = horz;
        if (s.dir == 10 - vert) s.dir = vert;
        boolean open = (passable(g, s, s.tx, s.ty, vert) && passable(g, s, s.tx, s.ty + dy, horz))
                || (passable(g, s, s.tx, s.ty, horz) && passable(g, s, s.tx + dx, s.ty, vert));
        if (!open) return false;
        s.tx += dx;
        s.ty += dy;
        s.stopTicks = 0;
        return true;
    }

    /** Game_CharacterBase#passable?: the map on both sides of the step, then nobody on the cell it steps on. */
    private static boolean passable(Ground g, State s, int x, int y, int d) {
        int x2 = x + (d == 4 ? -1 : d == 6 ? 1 : 0), y2 = y + (d == 2 ? 1 : d == 8 ? -1 : 0);
        if (g.passage != null && !g.passage.inside(x2, y2)) return false;
        if (s.through) return true;
        if (g.passage != null && (!g.passage.passable(x, y, d) || !g.passage.passable(x2, y2, 10 - d))) return false;
        boolean normal = s.page != null && s.page.priority() == 1;
        if (normal) for (int[] p : g.players) if (p[0] == x2 && p[1] == y2) {
            // "event touch" (trigger 2): walking into a player starts it (Game_Event#check_event_trigger_touch)
            if (s.page.trigger() == 2 && s.eventId > 0) TOUCHED.add(new int[] {g.mapId, s.eventId, x2, y2});
            return false;
        }
        // any other event on that cell that does not let others through (the game: for an event, whatever its priority)
        for (StoryData.Event e : StoryData.events(g.mapId)) {
            State o = STATES.get(key(g.mapId, e.id()));
            if (o == s) continue;
            int ex = o == null ? e.x() : o.tx, ey = o == null ? e.y() : o.ty;
            if (ex != x2 || ey != y2) continue;
            StoryData.Page op = o != null ? o.page : g.story.page(g.mapId, e);
            boolean through = o != null ? o.through : op != null && op.through();
            if (op != null && !through) return false;
        }
        return true;
    }

    private static int num(List<Object> p, int k) {
        return k < p.size() && p.get(k) instanceof Number n ? n.intValue() : 0;
    }
}
