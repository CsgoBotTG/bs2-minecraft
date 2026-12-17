package dev.bs2mc.story;

import dev.bs2mc.data.RObject;
import java.util.List;

/** Only the direct encounter and plain door templates. The interpreter still owns both command lists. */
final class EscapeDoor {
    private EscapeDoor() {}

    // CE49, 301 and the three single-command branches. In particular 602 can only turn B on.
    private static final int[] FIGHT = {117, 301, 601, 123, 0, 602, 123, 0, 603, 117, 0, 604, 0};
    private static final int[] DOOR = {250, 205, 505, 505, 505, 505, 505, 505, 205, 505, 250, 201, 0};

    private static final int[] NORTH = {111, 205, 505, 505, 505, 505, 505, 505, 505, 250, 201, 117, 0, 411, 0, 412, 0};
    private static final int[] NORTH_FADE = {111, 205, 505, 505, 505, 505, 505, 505, 505, 250, 221, 201, 222, 0, 411, 0, 412, 0};

    static boolean ordinary(StoryData.Page page) {
        if (page == null || page.trigger() != 2 || page.priority() != 1 || page.through()) return false;
        var list = page.list();
        if (list.size() != FIGHT.length) return false;
        for (int i = 0; i < FIGHT.length; i++) {
            int depth = switch (i) { case 3, 4, 6, 7, 9, 10 -> 1; default -> 0; };
            if (list.get(i).code() != FIGHT[i] || list.get(i).indent() != depth) return false;
        }
        var fight = list.get(1);
        return list.get(0).i(0) == 49 && fight.i(0) == 0 && fight.i(1) > 0 && fight.b(2) && fight.b(3)
                && list.get(3).params().equals(List.of("D", 0)) && list.get(6).params().equals(List.of("B", 0))
                && list.get(9).i(0) == PartyDeath.DEATH_EVENT;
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

    /** Walkable map boundaries use no door animation. CE6 and CE9 restore the destination's local state. */
    static int exit(StoryData.Page page, boolean north) {
        int door = destination(page);
        if (door != 0 || page == null || page.priority() != 0 || page.moveType() != 0) return door;
        var cond = page.cond();
        if (cond == null || cond.item() || cond.actor() || cond.switch1() || cond.switch2() || cond.variable()
                || cond.selfSwitch()) return 0;
        var list = page.list();
        if (page.trigger() == 0 && north && page.characterName().equals("!_doors")) {
            // The outside door in Lutwidge and the ward's internal doors require the player to face up.
            if ((list.size() != NORTH.length && list.size() != NORTH_FADE.length) || !list.getFirst().params().equals(List.of(6, -1, 8))
                    || !route(list.get(1), 0, 44, 36, 17, 15, 18, 15, 19, 0)) return 0;
            boolean fades = list.size() == NORTH_FADE.length;
            int[] codes = fades ? NORTH_FADE : NORTH;
            if (!fades && !list.get(11).params().equals(List.of(6))) return 0;
            for (int i = 0; i < codes.length; i++) {
                int depth = (i >= 1 && i <= codes.length - 5) || i == codes.length - 3 ? 1 : 0;
                if (list.get(i).code() != codes[i] || list.get(i).indent() != depth) return 0;
            }
            return target(list.get(fades ? 11 : 10));
        }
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
