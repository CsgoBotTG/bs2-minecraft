package dev.bs2mc.story;

import dev.bs2mc.data.RObject;
import java.util.List;

/** Only verified encounter and plain door templates. The interpreter still owns both command lists. */
final class EscapeDoor {
    private EscapeDoor() {}

    // CE49, 301 and the three single-command branches. In particular 602 can only turn B on.
    private static final int[] FIGHT = {117, 301, 601, 123, 0, 602, 123, 0, 603, 117, 0, 604, 0};
    private static final int[] DOOR = {250, 205, 505, 505, 505, 505, 505, 505, 205, 505, 250, 201, 0};

    private static final int[] NORTH = {111, 205, 505, 505, 505, 505, 505, 505, 505, 250, 201, 117, 0, 411, 0, 412, 0};
    private static final int[] NORTH_WAIT = {111, 205, 505, 505, 505, 505, 505, 505, 505, 505, 250, 201, 117, 0, 411, 0, 412, 0};
    private static final int[] NORTH_FADE = {111, 205, 505, 505, 505, 505, 505, 505, 505, 250, 221, 201, 222, 0, 411, 0, 412, 0};

    static boolean ordinary(StoryData.Page page) {
        return ordinary(0, 0, page);
    }

    private static boolean ordinary(int map, int event, StoryData.Page page) {
        if (page == null || page.trigger() != 2 || page.priority() != 1 || page.through()) return false;
        var list = page.list();
        return list.size() == FIGHT.length && opener(list.getFirst()) && fight(list, 1, 0)
                || rolled(map, event, list);
    }

    private static boolean opener(StoryData.Cmd c) {
        return c.code() == 117 && c.indent() == 0 && c.i(0) == 49;
    }

    private static boolean fight(List<StoryData.Cmd> list, int at, int depth) {
        for (int i = 1; i < FIGHT.length; i++) {
            int nested = switch (i) { case 3, 4, 6, 7, 9, 10 -> 1; default -> 0; };
            var c = list.get(at + i - 1);
            if (c.code() != FIGHT[i] || c.indent() != depth + nested) return false;
        }
        var fight = list.get(at);
        return fight.i(0) == 0 && fight.i(1) > 0 && fight.b(2) && fight.b(3)
                && list.get(at + 2).params().equals(List.of("D", 0))
                && list.get(at + 5).params().equals(List.of("B", 0))
                && list.get(at + 8).i(0) == PartyDeath.DEATH_EVENT;
    }

    // Keep joining and opening strikes limited to the original three-way template.
    static boolean rolled(List<StoryData.Cmd> list) {
        return rolled(0, 0, list);
    }

    private static final List<Integer> PARK_SOUTH = List.of(288, 287, 286);
    private static final List<Integer> PARK_NORTH = List.of(289, 290);
    private static final List<Integer> NURSES = List.of(161, 170);
    private static final List<Integer> HOLLOWS = List.of(162, 165, 166, 167, 168, 169);

    static List<Integer> soloTroops(int map, int event) {
        if (map == 6 && event >= 54 && event <= 61) return PARK_SOUTH;
        if (map == 6 && (event == 62 || event == 63)) return PARK_NORTH;
        if (map == 153 && event == 12) return NURSES;
        if (map == 153 && event == 27) return HOLLOWS;
        return List.of();
    }

    // CE49, V4 = random(1..N), then N independent IFs, each with a complete ordinary battle.
    static boolean rolled(int map, int event, List<StoryData.Cmd> list) {
        var troops = soloTroops(map, event);
        int count = troops.isEmpty() ? 3 : troops.size();
        if (list.size() != 3 + 14 * count || !opener(list.getFirst()) || list.get(1).code() != 122
                || list.get(1).indent() != 0 || !list.get(1).params().equals(List.of(4, 4, 0, 2, 1, count))
                || list.getLast().code() != 0 || list.getLast().indent() != 0) return false;
        for (int i = 0; i < count; i++) {
            int at = 3 + 14 * i;
            var test = list.get(at - 1);
            var end = list.get(at + 12);
            if (test.code() != 111 || test.indent() != 0 || !test.params().equals(List.of(1, 4, 0, i + 1, 0))
                    || !fight(list, at, 1) || end.code() != 412 || end.indent() != 0) return false;
            if (!troops.isEmpty() && list.get(at).i(1) != troops.get(i)) return false;
        }
        return true;
    }

    static boolean matches(StoryData.Page page, BattleCheckpoint saved) {
        if (saved.frames().size() != 1 || !ordinary(saved.map(), saved.event(), page)) return false;
        var cursor = saved.frames().getFirst();
        var list = page.list();
        int at = cursor.index();
        return at >= 0 && at < list.size() && list.get(at).code() == 301
                && list.get(at).i(1) == saved.troop() && cursor.layout() == BattleCheckpoint.Cursor.layout(list);
    }

    /** Pass the active page only. Zero rejects key use, branching, scripts and non-door transfers. */
    static int destination(StoryData.Page page) {
        if (page == null || page.trigger() != 1 || page.priority() != 1 || page.through() || page.moveType() != 0)
            return 0;
        var cond = page.cond();
        if (cond == null || cond.item() || cond.actor() || cond.switch1() || cond.switch2() || cond.variable()
                || (cond.selfSwitch() && !"C".equals(cond.selfSwitchCh()))) return 0;
        return directTransfer(page.list());
    }

    static boolean facesNorth(StoryData.Page page) {
        if (page.trigger() != 0 || page.priority() != 0 || !"!_doors".equals(page.characterName())
                || page.list().isEmpty()) return false;
        var test = page.list().getFirst();
        return test.code() == 111 && test.indent() == 0 && test.params().equals(List.of(6, -1, 8));
    }

    /** Walkable map boundaries use no door animation. CE6 and CE9 restore the destination's local state. */
    static int exit(StoryData.Page page, boolean north) {
        return exit(0, 0, page, north);
    }

    static int exit(int map, int event, StoryData.Page page, boolean north) {
        int door = destination(page);
        if (door != 0 || page == null || page.moveType() != 0) return door;
        var cond = page.cond();
        if (cond == null || cond.item() || cond.actor() || cond.switch2() || cond.variable()) return 0;
        var list = page.list();
        if (page.trigger() == 1 && !page.through() && page.characterName().isEmpty() && page.tileId() == 0
                && !cond.selfSwitch() && !list.isEmpty() && list.getFirst().code() == 250 && list.getFirst().indent() == 0) {
            // These barriers have already been removed on the active page. Never set the unlock switch here.
            if (map == 9 && event >= 2 && event <= 4 && page.priority() == 0 && cond.switch1() && cond.switch1Id() == 90)
                return boundary(list, OXWARD_SOUTH);
            if (map == 155 && event == 67 && page.priority() == 1 && cond.switch1() && cond.switch1Id() == 392)
                return boundary(list, COLLEGE_NORTH);
            if (page.priority() == 0 && !cond.switch1()) {
                if (map == 153 && event == 9) return boundary(list, LUTWIDGE_NORTH);
                if (map == 6 && event >= 9 && event <= 11) return boundary(list, PARK_RETURN);
                if (map == 6 && event >= 12 && event <= 14) return boundary(list, PARK_EXIT);
            }
        }
        if (page.priority() != 0) return 0;
        // Only the active door revealed by the ward lever. Neither consume nor set its switch.
        if (cond.switch1() && !(map == 66 && event == 25 && cond.switch1Id() == 84)) return 0;
        if (cond.selfSwitch() && !(map == 8 && event == 48 && "C".equals(cond.selfSwitchCh()))) return 0;
        if (north && facesNorth(page)) {
            if (map == 66 && event == 21) return fadedDoor(list, false, 67, 117);
            if (map == 67 && event == 32) return fadedDoor(list, false, 69, 117, 251);
            if (map == 69 && event == 14) return fadedDoor(list, false, 85, 251);
            if (map == 8 && event == 48) return cond.selfSwitch() ? fadedDoor(list, true, 151, 117) : 0;
            if (list.size() != NORTH.length && list.size() != NORTH_FADE.length) return 0;
            // Oxward's gate has one extra wait after turning up.
            boolean pause = list.size() == NORTH_WAIT.length && list.get(9).code() == 505;
            int[] codes = pause ? NORTH_WAIT : list.size() == NORTH.length ? NORTH : NORTH_FADE;
            if (codes != NORTH_FADE && !list.get(codes.length - 6).params().equals(List.of(6))) return 0;
            return northDoor(list, pause, codes, codes.length - 7);
        }
        if (cond.selfSwitch()) return 0;
        // The bridge exit includes a forced walk south after landing in the sewer.
        if (map == 131 && event == 2 && page.trigger() == 1 && !page.through() && page.characterName().isEmpty()
                && list.size() == 11 && list.getFirst().code() == 250 && list.get(2).code() == 205
                && list.get(1).params().equals(List.of(0, 56, 24, 16, 2, 0))
                && list.getLast().code() == 0 && list.stream().allMatch(c -> c.indent() == 0)
                && list.subList(3, 10).stream().allMatch(c -> c.code() == 505)
                && route(list.get(2), -1, 37, 32, 1, 1, 1, 38, 31, 0)) return target(list.get(1));
        if (page.trigger() != 1 || page.through() || !page.characterName().isEmpty() || list.size() < 2
                || list.size() > 5 || list.getLast().code() != 0 || list.stream().anyMatch(c -> c.indent() != 0)) return 0;
        int i = list.getFirst().code() == 250 ? 1 : 0;
        int dest = target(list.get(i++));
        if (dest == 0) return 0;
        if (i < list.size() - 1) {
            var tail = list.get(i++);
            if (tail.code() == 117 && (tail.i(0) == 6 || tail.i(0) == 9)) {
                if (list.get(i).code() == 251) i++;
            } else if (tail.code() != 121 || !tail.params().equals(List.of(58, 58, 0))) return 0;
        }
        return i == list.size() - 1 ? dest : 0;
    }

    // Exact commands after the opening sound. The interpreter still performs the transfer,
    // the local reset, the fog change and the one-time park progress award.
    private static final StoryData.Cmd END = new StoryData.Cmd(0, 0, List.of());
    private static final StoryData.Cmd RESET = new StoryData.Cmd(117, 0, List.of(6));
    private static final StoryData.Cmd FADE_OUT = new StoryData.Cmd(221, 0, List.of());
    private static final StoryData.Cmd FADE_IN = new StoryData.Cmd(222, 0, List.of());
    private static final StoryData.Cmd STOP_FOG = new StoryData.Cmd(355, 0, List.of("rich_fog_stop"));
    private static final List<StoryData.Cmd> OXWARD_SOUTH = List.of(
            new StoryData.Cmd(201, 0, List.of(0, 153, 14, 3, 2, 0)), RESET, END);
    private static final List<StoryData.Cmd> COLLEGE_NORTH = List.of(
            new StoryData.Cmd(201, 0, List.of(0, 149, 14, 31, 8, 0)), RESET, END);
    private static final List<StoryData.Cmd> LUTWIDGE_NORTH = List.of(
            FADE_OUT, new StoryData.Cmd(201, 0, List.of(0, 9, 19, 88, 8, 2)), RESET, STOP_FOG, FADE_IN, END);
    private static final List<StoryData.Cmd> PARK_RETURN = List.of(
            FADE_OUT, new StoryData.Cmd(201, 0, List.of(0, 4, 49, 1, 2, 2)), STOP_FOG, FADE_IN, END);
    private static final List<StoryData.Cmd> PARK_EXIT = List.of(
            new StoryData.Cmd(201, 0, List.of(0, 8, 36, 71, 8, 0)),
            new StoryData.Cmd(111, 0, List.of(0, 182, 0)), new StoryData.Cmd(0, 1, List.of()),
            new StoryData.Cmd(411, 0, List.of()), new StoryData.Cmd(121, 1, List.of(182, 182, 0)),
            new StoryData.Cmd(122, 1, List.of(11, 11, 1, 0, 1)), new StoryData.Cmd(0, 1, List.of()),
            new StoryData.Cmd(412, 0, List.of()), END);

    private static int boundary(List<StoryData.Cmd> list, List<StoryData.Cmd> expected) {
        if (!list.subList(1, list.size()).equals(expected)) return 0;
        for (var c : expected) if (c.code() == 201) return target(c);
        return 0;
    }

    // Keep the original CE6 and/or Stop SE between the transfer and fade-in.
    private static int fadedDoor(List<StoryData.Cmd> list, boolean pause, int map, int... tail) {
        int at = pause ? 12 : 11;
        if (list.size() != at + 7 + tail.length) return 0;
        for (int i = 0; i < tail.length; i++) {
            var c = list.get(at + 1 + i);
            if (c.code() != tail[i] || c.indent() != 1 || tail[i] == 117 && !c.params().equals(List.of(6))) return 0;
        }
        // Validate the remaining commands against the standard fade template.
        var base = new java.util.ArrayList<>(list);
        base.subList(at + 1, at + 1 + tail.length).clear();
        if (pause) {
            var wait = base.remove(9);
            if (wait.code() != 505 || wait.indent() != 1) return 0;
        }
        return northDoor(base, pause, NORTH_FADE, 11) == map ? map : 0;
    }

    private static int northDoor(List<StoryData.Cmd> list, boolean pause, int[] codes, int at) {
        if (!(pause ? route(list.get(1), 0, 44, 36, 17, 15, 18, 15, 19, 15, 0)
                : route(list.get(1), 0, 44, 36, 17, 15, 18, 15, 19, 0))) return 0;
        for (int i = 0; i < codes.length; i++) {
            int depth = (i >= 1 && i <= codes.length - 5) || i == codes.length - 3 ? 1 : 0;
            if (list.get(i).code() != codes[i] || list.get(i).indent() != depth) return 0;
        }
        return target(list.get(at));
    }

    record RegionExit(int common, int map, int x, int y) {}

    /** Lutwidge street boundaries and the two one-way sewer drops. Never treat arbitrary RCEs as exits. */
    static RegionExit regionExit(int map, int region, int x, int y) {
        if (map != 5 && map != 56) return null;
        int[] call = StoryData.regionCalls(map).get(region);
        if (call == null || call[1] != 0 || StoryData.region(map, x, y) != region) return null;
        int id = call[0];
        var common = StoryData.common(id);
        if (common == null || common.trigger() != 0) return null;
        var list = common.list();
        if (map == 56) {
            int drop = region == 7 && id == 78 ? 11 : region == 8 && id == 79 ? 21 : 0;
            if (drop == 0 || list.size() < 2 || list.get(1).code() != 111
                    || !list.get(1).params().equals(List.of(0, 23, 0)) || !PlaytestFall.matches(list, 1)) return null;
            return new RegionExit(id, map, x, y + drop);
        }
        if (id < 203 || id > 207 || list.size() != 4 || list.getFirst().code() != 250
                || list.get(2).code() != 117 || list.get(2).i(0) != 6 || list.getLast().code() != 0
                || list.stream().anyMatch(c -> c.indent() != 0)) return null;
        var move = list.get(1);
        int dest = target(move);
        return dest == 0 || dest == map ? null : new RegionExit(id, dest, move.i(2), move.i(3));
    }

    private static int target(StoryData.Cmd c) {
        return c.code() == 201 && c.params().size() == 6 && c.i(0) == 0 && c.i(1) > 0
                && c.i(2) >= 0 && c.i(3) >= 0 ? c.i(1) : 0;
    }

    /** Also check the route after a verified playtest lock's two opening commands. */
    static int directTransfer(List<StoryData.Cmd> list) {
        if (list.size() != DOOR.length) return 0;
        for (int i = 0; i < DOOR.length; i++)
            if (list.get(i).code() != DOOR[i] || list.get(i).indent() != 0) return 0;
        // The actual moves reside inside 205. Its 505 lines alone do not rule out a script or switch.
        if (!route(list.get(1), 0, 17, 15, 18, 15, 19, 37, 0) || !route(list.get(8), -1, 12, 0)) return 0;
        return target(list.get(11));
    }

    private static boolean route(StoryData.Cmd cmd, int target, int... codes) {
        if (cmd.params().size() != 2 || cmd.i(0) != target || !(cmd.params().get(1) instanceof RObject route)
                || route.b("repeat") || !route.b("wait")) return false;
        var moves = route.list("list");
        if (moves.size() != codes.length) return false;
        for (int i = 0; i < codes.length; i++)
            if (!(moves.get(i) instanceof RObject move) || move.i("code") != codes[i]) return false;
        return true;
    }
}
