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
        int speed, frequency;
        boolean walkAnime, stepAnime, directionFix;
        private boolean scriptedFacing, ambient;
        private int prelockDirection;
        private int originalPattern, phase, animeHalfFrames;
        public boolean through, transparent;
        int opacity = 255;
        public String graphic;                    // null: the page's own picture
        public int graphicIndex;
        StoryData.Page page;
        List<Object> route;                       // the forced route (Set Move Route), null: none
        int ip, waitTicks;
        boolean repeat, skippable, pageTurns;
        List<Object> own;                         // the page's own route (move type "custom")
        int ownIp, stopTicks, turnWaitFrames;
        boolean turnCycle;
        boolean ownRepeat, ownSkippable, offscreenRoute, locked;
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

        private void face(int d) {
            if (d == 0 || dir == d || scriptedFacing && directionFix) return;
            dir = d;
            if (scriptedFacing) appearanceDirty = true;
        }

        private void unlock() {
            if (!locked) return;
            locked = false;
            face(prelockDirection);
            prelockDirection = 0;
        }

        // VX uses four phases for three columns. Phase 3 passes through the middle pose.
        int pattern() { return phase == 3 ? 1 : phase; }

        private void pose(int base) {
            originalPattern = phase = base;
            animeHalfFrames = 0;
        }

        private void animate() {
            boolean walking = walkAnime && jumpFrames == 0 && moving();
            if (!walking && !stepAnime && phase == originalPattern) return;
            // Three VX frames per server tick. Moving contributes 1.5 per frame,
            // idle animation contributes 1. Test each frame to keep the original cadence.
            for (int i = 0; i < 3; i++) {
                animeHalfFrames += walking ? 3 : 2;
                if (animeHalfFrames <= 2 * (18 - 2 * speed)) continue;
                animeHalfFrames = 0;
                if (!walking && !stepAnime) {
                    phase = originalPattern;
                    break;
                }
                phase = (phase + 1) % 4;
            }
        }

        /** Game_CharacterBase#jump_height, pixels to cells. */
        double jumpHeight() {
            return jumpFrames * (2 * jumpPeak - jumpFrames) / 64.0;
        }
    }

    private static final Map<Long, State> STATES = new HashMap<>();
    private static final Map<Integer, List<StoryData.Event>> SWITCH_ROUTES = new HashMap<>();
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
            // A chest can turn while its switch selects a different page in the same tick.
            // Its leftover turns must not repaint the new page. Keep jumps, movement,
            // switch commands and any route the interpreter is actually waiting for.
            if (s.route != null && s.pageTurns) {
                s.route = null;
                s.waitTicks = 0;
            }
            s.appearanceDirty = true;
            s.page = page;
            s.prelockDirection = 0;
            s.directionFix = page != null && page.directionFix();
            // Keep introductory staging and combat facing (including symbol detection) independent.
            s.scriptedFacing = mapId != 1 && mapId != 110 && page != null
                    && (page.trigger() == 0 || page.list().stream().noneMatch(c -> c.code() == 301));
            s.graphic = null;
            // Opacity and transparency belong to the route, not the page (51/e59 returns via e96 or e97).
            s.through = page != null && page.through();
            if (page != null) { s.dir = page.direction(); s.speed = page.moveSpeed(); }
            s.pose(page == null ? 1 : page.pattern());
            s.walkAnime = page != null && page.walkAnime();
            s.stepAnime = page != null && page.stepAnime();
            s.frequency = page == null ? 3 : page.moveFrequency();
            RObject r = page == null ? null : page.moveRoute();
            s.own = r == null ? null : r.list("list");
            s.ownRepeat = r == null || r.b("repeat");
            s.ownSkippable = r != null && r.b("skippable");
            // Ambient action-button pages (animals, fairies and roaming books), never a patrol.
            s.ambient = s.scriptedFacing && page.trigger() == 0 && (page.moveType() == 1 || page.moveType() == 2)
                    && page.list().stream().noneMatch(c -> c.code() == 301);
            // 画面外自律移動 applies to wandering NPCs too. Symbol scripts keep their own range.
            s.offscreenRoute = page != null && e.name().contains("<uninhibited>")
                    && (s.ambient || page.moveType() == 3 && s.own != null
                        && page.list().stream().noneMatch(c -> c.code() == 301)
                        && s.own.stream().noneMatch(o -> o instanceof RObject c
                            && (c.i("code") == 10 || c.i("code") == 11 || c.i("code") == 45)));
            // Turn-only rows are animation frames. Running the entire list in one tick
            // would leave the rabbit (52/e9) permanently facing the last direction.
            s.turnCycle = s.scriptedFacing && page.trigger() == 0 && page.moveType() == 3
                    && s.frequency == 5 && !page.characterName().isEmpty() && !s.directionFix
                    && s.ownRepeat && s.own != null && s.own.size() > 1 && s.own.stream().allMatch(o -> {
                        if (!(o instanceof RObject c)) return false;
                        int code = c.i("code");
                        return code == 0 || code >= 15 && code <= 19;
                    });
            s.turnWaitFrames = 0;
            s.ownIp = 0;
        }
        return s;
    }

    enum Contact { NONE, STEP, BUMP }

    /** A route can remove a barrier without a page change (52/e22, CE40). */
    static Contact contact(int mapId, StoryData.Event e, StoryData.Page page) {
        if (page == null || (page.trigger() != 1 && page.trigger() != 2)) return Contact.NONE;
        // The door is within examine reach from the near side of the mist.
        // CE40 first fades the event, then turns it transparent and finally passable.
        if (mapId == 172 && e.id() == 45) {
            var mist = STATES.get(key(172, 46));
            if (mist == null || !mist.transparent || !mist.through) return Contact.NONE;
        }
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

    /** Set Event Location: there at once, previous talk direction forgotten (the game: moveto). */
    public static void place(int mapId, StoryData.Event e, StoryData.Page page, int x, int y, int dir) {
        State s = of(mapId, e, page);
        s.x = s.tx = x;
        s.y = s.ty = y;
        s.jumpFrames = 0;
        s.prelockDirection = 0;
        if (s.scriptedFacing) s.appearanceDirty = true;
        if (dir > 0) s.face(dir);
    }

    // 261/e15 keeps two actors on stage across CE254 and several questions.
    // Their page defaults are offstage (e17 even has an empty sheet). The saved
    // cursor is already past the movement, so rebuild its end poses silently.
    static void resumeCellScene(StoryState story, List<StoryData.Cmd> scene, BattleCheckpoint.Cursor frame) {
        if (story.sw(613)) return;
        STATES.remove(key(261, 16));
        STATES.remove(key(261, 17));
        Ground g = new Ground(261, StoryData.passage(261), List.of(), story);
        boolean matched = false;
        int skip = Integer.MAX_VALUE;
        for (int i = 0; i < frame.index(); i++) {
            var c = scene.get(i);
            if (c.indent() > skip) continue;
            skip = Integer.MAX_VALUE;
            // Only the S20 transfer and the S470 visitor have conditional routes.
            if (c.code() == 111) matched = story.sw(c.i(1)) == (c.i(2) == 0);
            if (c.code() == 111 && !matched || c.code() == 411 && matched
                    || c.code() == 402 && frame.branches().getOrDefault(c.indent(), -1) != c.i(0)) {
                skip = c.indent();
                continue;
            }
            if (c.code() != 203 && c.code() != 205 || c.i(0) != 16 && c.i(0) != 17) continue;
            var e = StoryData.event(261, c.i(0));
            if (e == null) continue;
            var page = story.page(261, e);
            if (c.code() == 203 && c.i(1) == 0) {
                place(261, e, page, c.i(2), c.i(3), c.i(4));
            } else if (c.code() == 205 && c.params().get(1) instanceof RObject route) {
                var s = of(261, e, page);
                // Keep the skippable step against e13. Its switched page
                // still blocks that step, even though its sheet is now empty.
                s.skippable = route.b("skippable");
                s.route = route.list("list");
                for (int j = 0; j < s.route.size(); j++) {
                    if (!(s.route.get(j) instanceof RObject step)) continue;
                    int code = step.i("code");
                    // Only deterministic movement and appearance. Never replay a
                    // wait, sound, switch, random step or command on the hero.
                    if (!(code >= 1 && code <= 8 || code == 13 || code >= 16 && code <= 19
                            || code >= 29 && code <= 41)) continue;
                    s.ip = j;
                    command(g, s, true, null);
                }
                s.route = null;
                s.x = s.tx;
                s.y = s.ty;
                s.appearanceDirty = true;
            }
        }
    }

    /** The map the party left: its events go back to their places. */
    public static void forget(int mapId) {
        STATES.keySet().removeIf(k -> (int) (k >> 32) == mapId);
    }

    public static void reset() {
        STATES.clear();
        SWITCH_ROUTES.clear();
    }

    /** A move route for event {@code e}: returns whether it is done (a repeating one never is). */
    /** A forced route's step blocked this long (ticks, 3 s) is taken through whatever blocks it. */
    static final int BLOCKED_TICKS = 60;

    public static java.util.function.BooleanSupplier start(int mapId, StoryData.Event e, StoryData.Page page, RObject route) {
        State s = of(mapId, e, page);
        s.prelockDirection = 0;
        s.blocked = 0;
        s.route = route.list("list");
        s.repeat = route.b("repeat");
        s.skippable = route.b("skippable");
        s.pageTurns = s.scriptedFacing && !s.repeat && !route.b("wait") && s.route.stream().allMatch(o -> {
            if (!(o instanceof RObject c)) return false;
            int code = c.i("code");
            return code == 0 || code >= 15 && code <= 26 || code == 35 || code == 36;
        });
        s.ip = 0;
        s.turnWaitFrames = 0;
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
        if (s.scriptedFacing) {
            if (s.locked) return;
            s.prelockDirection = s.dir;
        }
        s.locked = true;
        if (player != null && !s.moving()) s.face(toward(s, player[0], player[1]));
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
        if (state != null) state.unlock();
    }

    /** The event it ran is over: every event wanders again. */
    public static void unlockAll() {
        for (State s : STATES.values()) s.unlock();
    }

    /** Events that walked into a player this tick: {map, event, cell x, cell y} - MapEvents starts them. */
    static final List<int[]> TOUCHED = new java.util.ArrayList<>();

    // A custom route can release another event waiting on a switch. It has to run even when
    // the map has no exported sprite for it. Cache the candidates, never the active page.
    private static boolean changesSwitch(StoryData.Page page) {
        if (page.moveType() != 3 || page.moveRoute() == null) return false;
        for (Object step : page.moveRoute().list("list"))
            if (step instanceof RObject cmd && (cmd.i("code") == 27 || cmd.i("code") == 28)) return true;
        return false;
    }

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
        var routes = SWITCH_ROUTES.computeIfAbsent(mapId, id -> StoryData.events(id).stream()
                .filter(e -> e.pages().stream().anyMatch(EventMotion::changesSwitch)).toList());
        for (var e : routes) of(mapId, e, story.page(mapId, e));
        Ground g = new Ground(mapId, StoryData.passage(mapId), players, story);
        for (Map.Entry<Long, State> en : STATES.entrySet()) {
            if ((int) (en.getKey() >> 32) != mapId) continue;
            State s = en.getValue();
            if (mapId != 1 && mapId != 110) s.animate();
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
                if (!s.moving() && s.scriptedFacing) s.appearanceDirty = true;
                // 330/e2 reverses with the riders. Queue its next step on the landing tick.
                if (mapId != 330 || s.eventId != 2 || s.dir != 2 || s.route == null || s.moving()) continue;
            }
            if (s.waitTicks > 0) { s.waitTicks--; continue; }
            int[] player = nearest(s, players);
            if (s.route != null) {
                for (int guard = 0; guard < 64 && s.route != null && !s.moving() && s.waitTicks == 0; guard++) {
                    command(g, s, true, player);
                    // Retry on the next tick. An extra wait here doubles the blocked-step timeout.
                    if (s.blocked > 0) break;
                }
                continue;
            }
            int type = s.wanderFreq > 0 ? 1 : s.page == null ? 0 : s.page.moveType();
            if (s.locked || type == 0) continue;
            // A contact patrol can join without a symbol lock. The saved battle owns its cell.
            if (story.battleFor(mapId, s.eventId) != null && PatrolGroup.accepts(mapId, s.eventId, s.page)) continue;
            if (player == null || (!s.offscreenRoute || s.wanderFreq > 0) && !nearScreen(s, player)) continue;
            s.stopTicks++;
            int freq = s.wanderFreq > 0 ? s.wanderFreq : s.frequency;
            if (s.stopTicks <= 10 * (5 - Math.clamp(freq, 1, 5))) continue;   // 30·(5−frequency) frames
            switch (type) {
                case 1 -> {
                    if (s.ambient && s.wanderFreq == 0) stroll(g, s);
                    else randomStep(g, s);
                }
                case 2 -> {
                    boolean near = Math.abs(player[0] - s.tx) + Math.abs(player[1] - s.ty) < 20;
                    int r = RANDOM.nextInt(6);
                    if (!near || r == 4) randomStep(g, s);
                    else if (r == 5) go(g, s, s.dir);
                    else if (s.ambient) follow(g, s, player);
                    else go(g, s, toward(s, player[0], player[1]));
                }
                default -> {
                    if (s.turnCycle) {
                        // Three VX frames per tick. The end marker also consumes a frame.
                        for (int frame = 0; frame < 3; frame++) {
                            if (s.turnWaitFrames > 0) s.turnWaitFrames--;
                            else command(g, s, false, player);
                        }
                        continue;
                    }
                    for (int guard = 0; guard < 64 && s.own != null && !s.moving() && s.waitTicks == 0 && s.stopTicks > 0; guard++)
                        command(g, s, false, player);
                }
            }
        }
    }

    private static boolean nearScreen(State s, int[] player) {
        return Math.abs(player[0] - s.tx) + Math.abs(player[1] - s.ty) <= 24;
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

    // Game_Event#move_type_random: two chances to change course, three to keep
    // walking, one to pause. A blocked stroll does not turn the NPC into the wall.
    private static void stroll(Ground g, State s) {
        int action = RANDOM.nextInt(6);
        if (action == 5) {
            s.stopTicks = 0;
            return;
        }
        int d = action < 2 ? 2 * (1 + RANDOM.nextInt(4)) : s.dir;
        go(g, s, d, false);
    }

    // Game_Character#move_toward_character also tries the other axis.
    private static boolean follow(Ground g, State s, int[] player) {
        int d = toward(s, player[0], player[1]);
        if (d == 0 || go(g, s, d)) return true;
        int other = d == 2 || d == 8 ? toward(s, player[0], s.ty) : toward(s, s.tx, player[1]);
        return other != 0 && go(g, s, other);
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
            case 10 -> ok = player == null || follow(g, s, player);
            case 11, 25, 26 -> {
                if (player == null) break;
                int d = toward(s, player[0], player[1]);
                if (d == 0) break;
                if (code == 11 || code == 26) d = 10 - d;
                if (code == 11) ok = go(g, s, d); else s.face(d);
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
                if (Math.abs(dx) > Math.abs(dy)) s.face(dx > 0 ? 6 : 4);
                else if (dy != 0) s.face(dy > 0 ? 2 : 8);
            }
            case 15 -> {
                if (!forced && s.turnCycle) s.turnWaitFrames = Math.max(0, num(p, 0) - 1);
                else s.waitTicks = Math.max(1, (num(p, 0) + 2) / 3);
            }
            case 16 -> s.face(2);
            case 17 -> s.face(4);
            case 18 -> s.face(6);
            case 19 -> s.face(8);
            case 20 -> s.face(switch (s.dir) { case 2 -> 4; case 4 -> 8; case 8 -> 6; default -> 2; });
            case 21 -> s.face(switch (s.dir) { case 2 -> 6; case 6 -> 8; case 8 -> 4; default -> 2; });
            case 22 -> s.face(10 - s.dir);
            case 23 -> s.face(RANDOM.nextBoolean() ? switch (s.dir) { case 2 -> 4; case 4 -> 8; case 8 -> 6; default -> 2; }
                    : switch (s.dir) { case 2 -> 6; case 6 -> 8; case 8 -> 4; default -> 2; });
            case 24 -> s.face(2 * (1 + RANDOM.nextInt(4)));
            case 27 -> g.story.setSw(num(p, 0), true);
            case 28 -> g.story.setSw(num(p, 0), false);
            case 29 -> s.speed = num(p, 0);
            case 30 -> s.frequency = num(p, 0);
            case 31 -> s.walkAnime = true;
            case 32 -> s.walkAnime = false;
            case 33 -> s.stepAnime = true;
            case 34 -> s.stepAnime = false;
            case 35, 36 -> {
                if (s.scriptedFacing) {
                    s.directionFix = code == 35;
                    s.appearanceDirty = true;
                }
            }
            case 37 -> s.through = true;
            case 38 -> s.through = false;
            case 39 -> s.transparent = true;
            case 40 -> s.transparent = false;
            case 42 -> s.opacity = Math.clamp(num(p, 0), 0, 255);
            case 41 -> {
                s.graphic = p.size() > 0 && p.get(0) instanceof String name ? name : "";
                s.graphicIndex = num(p, 1);
                if (g.mapId != 1 && g.mapId != 110 && (s.walkAnime || s.stepAnime)) s.pose(1);
            }
            case 44 -> {
                // Route sounds are broadcast to the party. Keep distant hazards silent.
                if (forced || nearScreen(s, player)) StoryAudio.routeSe(p);
            }
            default -> {}                                           // blend mode, scripts
        }
        if (forced && s.blocked >= BLOCKED_TICKS && code != 37 && code != 38) s.through = wasThrough;
        if (ok || skippable) {
            if (forced) { s.ip++; s.blocked = 0; } else s.ownIp++;
        } else if (forced) s.blocked++;
        else s.waitTicks = 1;
    }

    /** One cell in direction {@code d} (2/4/6/8), if it can go there; turns that way either way. */
    private static boolean go(Ground g, State s, int d) {
        return go(g, s, d, true);
    }

    private static boolean go(Ground g, State s, int d, boolean turnIfBlocked) {
        boolean open = passable(g, s, s.tx, s.ty, d);
        if (open || turnIfBlocked) s.face(d);
        if (!open) return false;
        int dx = d == 4 ? -1 : d == 6 ? 1 : 0, dy = d == 2 ? 1 : d == 8 ? -1 : 0;
        step(g, s, dx, dy);
        return true;
    }

    /** A diagonal step: open if one of the two ways around the corner is (Game_CharacterBase#diagonal_passable?). */
    private static boolean diagonal(Ground g, State s, int horz, int vert) {
        int dx = horz == 6 ? 1 : -1, dy = vert == 2 ? 1 : -1;
        if (s.dir == 10 - horz) s.face(horz);
        if (s.dir == 10 - vert) s.face(vert);
        boolean open = (passable(g, s, s.tx, s.ty, vert) && passable(g, s, s.tx, s.ty + dy, horz))
                || (passable(g, s, s.tx, s.ty, horz) && passable(g, s, s.tx + dx, s.ty, vert));
        if (!open) return false;
        step(g, s, dx, dy);
        return true;
    }

    // A background procession (103) keeps its spacing across the map edge.
    // Draw one ordinary step from just beyond the opposite edge, never across the whole map.
    private static boolean loops(Ground g, State s) {
        return g.passage != null && g.passage.scrollType() != 0 && s.route == null
                && s.offscreenRoute && s.through && s.wanderFreq == 0;
    }

    private static void step(Ground g, State s, int dx, int dy) {
        s.tx += dx;
        s.ty += dy;
        if (loops(g, s)) {
            s.tx = g.passage.wrapX(s.tx);
            s.ty = g.passage.wrapY(s.ty);
            s.x = s.tx - dx;
            s.y = s.ty - dy;
        }
        s.stopTicks = 0;
    }

    /** Game_CharacterBase#passable?: the map on both sides of the step, then nobody on the cell it steps on. */
    private static boolean passable(Ground g, State s, int x, int y, int d) {
        int x2 = x + (d == 4 ? -1 : d == 6 ? 1 : 0), y2 = y + (d == 2 ? 1 : d == 8 ? -1 : 0);
        if (g.passage != null && !g.passage.inside(x2, y2))
            return loops(g, s) && g.passage.inside(g.passage.wrapX(x2), g.passage.wrapY(y2));
        if (s.through) return true;
        if (g.passage != null && (!g.passage.passable(x, y, d) || !g.passage.passable(x2, y2, 10 - d))) return false;
        boolean normal = s.page != null && s.page.priority() == 1;
        if (normal) for (int[] p : g.players) if (p[0] == x2 && p[1] == y2) {
            // "event touch" (trigger 2): walking into a player starts it (Game_Event#check_event_trigger_touch)
            if (s.page.trigger() == 2 && s.eventId > 0) TOUCHED.add(new int[] {g.mapId, s.eventId, x2, y2});
            return false;
        }
        // A1_EventPath: on tagged maps, only same-level events block an NPC. Floor triggers remain active.
        for (StoryData.Event e : StoryData.events(g.mapId)) {
            State o = STATES.get(key(g.mapId, e.id()));
            if (o == s) continue;
            int ex = o == null ? e.x() : o.tx, ey = o == null ? e.y() : o.ty;
            if (ex != x2 || ey != y2) continue;
            StoryData.Page op = o != null ? o.page : g.story.page(g.mapId, e);
            boolean through = o != null ? o.through : op != null && op.through();
            if (op != null && !through && (op.priority() == 1 || !StoryData.throughEvents(g.mapId))) return false;
        }
        return true;
    }

    private static int num(List<Object> p, int k) {
        return k < p.size() && p.get(k) instanceof Number n ? n.intValue() : 0;
    }
}
