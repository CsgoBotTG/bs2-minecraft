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
        return list.size() == FIGHT.length && opener(list.getFirst())
                && fight(list, 1, 0, map == 57 || map == 155 || map == 165)
                || rolled(map, event, list);
    }

    private static boolean opener(StoryData.Cmd c) {
        return c.code() == 117 && c.indent() == 0 && c.i(0) == 49;
    }

    private static boolean fight(List<StoryData.Cmd> list, int at, int depth, boolean localVictory) {
        // Some patrols use the area's S31..40 instead of D for victory. Escape is still
        // exactly one B command. Never treat these as joinable patrols or award the switch.
        var won = list.get(at + 2);
        boolean area = localVictory && won.code() == 121 && won.i(0) >= 31 && won.i(0) <= 40
                && won.params().equals(List.of(won.i(0), won.i(0), 0));
        for (int i = 1; i < FIGHT.length; i++) {
            int nested = switch (i) { case 3, 4, 6, 7, 9, 10 -> 1; default -> 0; };
            var c = list.get(at + i - 1);
            if (c.code() != (i == 3 && area ? 121 : FIGHT[i]) || c.indent() != depth + nested) return false;
        }
        var fight = list.get(at);
        return fight.i(0) == 0 && fight.i(1) > 0 && fight.b(2) && fight.b(3)
                && (area || won.params().equals(List.of("D", 0)))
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
        // The alternate S14 patrol in 37 rolls directly, without CE49.
        if (list.size() < 30 || !list.getLast().equals(END)) return false;
        int roll = opener(list.getFirst()) ? 1 : 0;
        if (roll == 0 && (map != 37 || event == 0)) return false;
        return rollBody(map, event, list, roll, list.size() - 1);
    }

    // Index after the final 412. Two surrounding 132s occur on DLC pages that must
    // still perform their cleanup. They never qualify a boss for a pursuit exit.
    static int afterRoll(int map, int event, List<StoryData.Cmd> list) {
        if (rolled(map, event, list)) return list.size() - 1;
        int tail = list.size() - 2;
        if (event <= 0 || list.size() < 33 || !opener(list.getFirst()) || !list.getLast().equals(END)
                || !battleCue(list.get(1)) || !battleCue(list.get(tail))) return -1;
        return rollBody(map, event, list, 2, tail) ? tail : -1;
    }

    private static boolean battleCue(StoryData.Cmd c) {
        return c.code() == 132 && c.indent() == 0 && c.params().size() == 1 && c.params().getFirst() instanceof RObject;
    }

    private static boolean rollBody(int map, int event, List<StoryData.Cmd> list, int roll, int tail) {
        var troops = soloTroops(map, event);
        int count = (tail - roll - 1) / 14;
        if (count < 2 || count > 11 || tail != roll + 1 + 14 * count) return false;
        if (!troops.isEmpty() && count != troops.size()) return false;
        if ((map <= 0 || event <= 0) && count != 3) return false;
        // Preserve the original holes. In 95/102/106 roll 5 has no fight. In 161
        // the final two tests are unreachable unless another event overwrites V4.
        boolean shortRoll = map == 161 && count == 5;
        int bound = shortRoll ? 3 : (map == 95 || map == 102 || map == 106) && count == 4 ? 5 : count;
        if (list.get(roll).code() != 122 || list.get(roll).indent() != 0
                || !list.get(roll).params().equals(List.of(4, 4, 0, 2, 1, bound))) return false;
        for (int i = 0; i < count; i++) {
            int at = roll + 2 + 14 * i;
            int value = shortRoll && i >= 3 ? i + 2 : i + 1;
            var test = list.get(at - 1);
            var end = list.get(at + 12);
            if (test.code() != 111 || test.indent() != 0 || !test.params().equals(List.of(1, 4, 0, value, 0))
                    || !fight(list, at, 1, false) || end.code() != 412 || end.indent() != 0) return false;
            if (!troops.isEmpty() && list.get(at).i(1) != troops.get(i)) return false;
        }
        return true;
    }

    /** A solo roll can have a gated first page, empty troop pages or enemy-only opening states.
     * Never extend the join/strike templates to these troops. */
    static boolean soloRoll(int map, int event, StoryData.Page page) {
        if (page == null || page.cond() == null || page.cond().selfSwitch() || page.cond().item()
                || page.cond().actor() || page.characterName().isEmpty() || page.trigger() != 2
                || page.priority() != 1 || page.through() || !rolled(map, event, page.list())) return false;
        var source = StoryData.event(map, event);
        if (source == null || source.pages().stream().noneMatch(p -> p == page)) return false;
        var plain = StoryData.troop(1);
        if (plain == null || plain.pages().size() != 1) return false;
        var opening = plain.pages().getFirst().list();
        for (var c : page.list()) if (c.code() == 301) {
            var troop = StoryData.troop(c.i(1));
            if (troop == null || troop.ownMusic() || troop.members().isEmpty()
                    || troop.members().stream().anyMatch(StoryData.Member::hidden)) return false;
            for (var part : troop.pages()) {
                var commands = part.list();
                int i = 0;
                // Volunteers, Corpse-Eaters and Star Pests start with status 27 and/or 16.
                while (i < commands.size() && commands.get(i).code() == 333) {
                    var change = commands.get(i++);
                    if (change.indent() != 0 || change.params().size() != 3 || change.i(0) < 0
                            || change.i(0) >= troop.members().size() || change.i(1) != 0
                            || (change.i(2) != 27 && change.i(2) != 16)) return false;
                }
                var tail = commands.subList(i, commands.size());
                if (!tail.equals(opening) && !tail.equals(List.of(END))) return false;
            }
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
        if (cond == null || cond.item() || cond.actor() || cond.switch2()) return 0;
        var list = page.list();
        boolean ramp = map == 312 && (event == 45 || event == 46) && cond.variable()
                && cond.variableId() == 885 && cond.variableValue() == 10;
        if (cond.variable() && !ramp) return 0;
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
        // Some stairs and bridges draw their tile on the touch page itself.
        boolean strip = page.trigger() == 1 && page.priority() == 0 && page.characterName().isEmpty();
        if (map > 0 && event > 0 && (page.tileId() == 0 || strip)) {
            int transfer = 0;
            boolean action = page.trigger() == 0 && page.priority() == 1
                    && (page.characterName().equals("!$_boat") || page.characterName().equals("!Other2")
                    || page.characterName().isEmpty());
            boolean balcony = page.trigger() == 0 && page.priority() == 0 && page.characterName().equals("!$Door-Balcony01");
            boolean northSwitch = north && !list.isEmpty() && list.getFirst().equals(FACING_NORTH);
            if (northSwitch && (map == 3 && event == 13 || map == 5 && event == 22))
                transfer = streetDoor(list);
            else if (northSwitch && map == 134 && event == 11 && cond.switch1() && cond.switch1Id() == 44)
                transfer = fadedDoor(list, false, 142, 117);
            else if ((action || balcony || page.trigger() == 1) && !page.through()
                    && (!cond.selfSwitch() || "C".equals(cond.selfSwitchCh())
                    || map == 339 && event == 13 && "A".equals(cond.selfSwitchCh())))
                transfer = travelExit(page, action);
            // The open page may depend on a lever or local A. Keep the direction check
            // and never run the locked page to obtain the transfer.
            else if (north && page.trigger() == 0 && list.size() == NORTH_FADE.length
                    && (facesNorth(page) || page.characterName().equals("!Doorhoh2")
                    && list.getFirst().params().equals(List.of(6, -1, 8))))
                transfer = northDoor(list, false, NORTH_FADE, 11);
            if (transfer != 0) {
                var source = StoryData.event(map, event);
                if (source != null && source.pages().stream().anyMatch(p -> p == page)) return transfer;
            }
        }
        if (page.priority() != 0) return 0;
        // Only the active door revealed by the ward lever. Neither consume nor set its switch.
        if (cond.switch1() && !(map == 66 && event == 25 && cond.switch1Id() == 84)) return 0;
        if (cond.selfSwitch() && !((map == 8 && event == 48 || map == 41 && event == 6)
                && "C".equals(cond.selfSwitchCh()))) return 0;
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

    private static final StoryData.Cmd FACING_NORTH = new StoryData.Cmd(111, 0, List.of(6, -1, 8));
    // Two entrances share the same arrival check. Never accept the first-use key page.
    private static final List<StoryData.Cmd> STREET = List.of(
            new StoryData.Cmd(117, 1, List.of(6)), new StoryData.Cmd(111, 1, List.of(0, 90, 1)),
            new StoryData.Cmd(111, 2, List.of(1, 11, 0, 4, 1)), new StoryData.Cmd(121, 3, List.of(185, 185, 0)),
            new StoryData.Cmd(0, 3, List.of()), new StoryData.Cmd(412, 2, List.of()),
            new StoryData.Cmd(0, 2, List.of()), new StoryData.Cmd(412, 1, List.of()));

    private static int streetDoor(List<StoryData.Cmd> list) {
        int at = list.size() - 14;
        if ((at != 12 && at != 14) || !list.subList(at, at + STREET.size()).equals(STREET)) return 0;
        var base = new java.util.ArrayList<>(list);
        base.subList(at, at + STREET.size()).clear();
        if (at == 12) return northDoor(base, false, NORTH_FADE, 11);
        if (!route(base.get(2), 0, 17, 15, 18, 15, 19, 37, 0) || !route(base.get(9), -1, 12, 0)) return 0;
        int[] codes = {111, 250, 205, 505, 505, 505, 505, 505, 505, 205, 505, 250, 221, 201, 222, 0, 411, 0, 412, 0};
        return northCommands(base, codes, 13);
    }

    // The interpreter runs the untouched page, including CE6 at its original position.
    // A switch-gated exit is eligible only on its already-open page. Do not run any key,
    // switch, dialogue or branching command to make it eligible.
    private static int travelExit(StoryData.Page page, boolean action) {
        var list = page.list();
        if (list.size() < 2 || !list.getLast().equals(END)) return 0;
        if (!action && !page.characterName().isEmpty() && !page.characterName().equals("!Other2"))
            return (page.priority() == 1 || page.characterName().equals("!$Door-Balcony01"))
                    && list.stream().allMatch(c -> c.indent() == 0) ? animatedExit(list) : 0;
        if (page.priority() > 1 || page.cond().selfSwitch()) return 0;
        if (list.size() == 2) return list.getFirst().indent() == 0 ? target(list.getFirst()) : 0;
        if (list.getFirst().code() == 250 && list.getFirst().indent() == 0 && list.get(1).indent() == 0
                && target(list.get(1)) > 0 && arrivalEffects(list.subList(2, list.size() - 1)))
            return target(list.get(1));
        if (list.stream().anyMatch(c -> c.indent() != 0)) return 0;
        if (action && list.size() == 5 && list.getFirst().equals(FADE_OUT)
                && list.get(2).equals(RESET) && list.get(3).equals(FADE_IN)) return target(list.get(1));
        int i = list.getFirst().code() == 251 ? 1 : 0;
        if (list.get(i++).code() != 250) return 0;
        boolean fade = list.get(i).equals(FADE_OUT);
        boolean resetFirst = list.get(i).equals(RESET);
        if (fade || resetFirst) i++;
        if (fade && list.get(i).code() == 250) i++;
        // The elevator switches S9 (top) and S10 (bottom) always change together.
        boolean lift = elevator(list, i);
        if (lift) i += 2;
        if (i >= list.size() - 1) return 0;
        int map = target(list.get(i++));
        if (map == 0) return 0;
        if (!resetFirst && (list.get(i).equals(RESET) || lift && list.get(i).equals(RESET_NIGHT))) i++;
        if (list.get(i).equals(RESUME_BGM)) i++;
        if (list.get(i).code() == 251) i++;
        if (fade) {
            if (list.get(i).equals(STOP_FOG) || list.get(i).equals(STOP_SUN)
                    || lift && list.get(i).equals(STOP_LEAVES)) i++;
            if (!list.get(i++).equals(FADE_IN)) return 0;
            // The three paths out of 326 reset local encounters after the fade.
            if (list.get(i).equals(RESET)) i++;
        }
        return i == list.size() - 1 ? map : 0;
    }

    private static boolean elevator(List<StoryData.Cmd> list, int i) {
        if (i + 1 >= list.size() || list.get(i).code() != 121 || list.get(i + 1).code() != 121) return false;
        int flag = list.get(i).i(2);
        return (flag == 0 || flag == 1) && list.get(i).params().equals(List.of(9, 9, flag))
                && list.get(i + 1).params().equals(List.of(10, 10, 1 - flag));
    }

    /** Effects after an unconditional fixed transfer. The event interpreter evaluates all
     * switches and branches on arrival. No locks, costs, battle, choice or second transfer. */
    private static boolean arrivalEffects(List<StoryData.Cmd> effects) {
        if (effects.size() == 10 && effects.getFirst().code() == 205
                && route(effects.getFirst(), -1, 37, 32, 1, 1, 1, 1, 1, 38, 31, 0)
                && effects.subList(1, 10).stream().allMatch(c -> c.code() == 505)) return true;
        if (!effects.contains(RESET)) return false;
        for (var c : effects) {
            switch (c.code()) {
                case 0, 250, 411, 412 -> {}
                case 117 -> {
                    if (!c.params().equals(List.of(6)) && !c.params().equals(List.of(34))
                            && !c.params().equals(List.of(199))) return false;
                }
                case 111 -> {
                    if (c.i(0) != 0 && c.i(0) != 1) return false;
                }
                case 121 -> {
                    if (c.i(0) != c.i(1)) return false;
                    switch (c.i(0)) {
                        case 45, 46, 192, 199, 205, 206, 903, 945 -> {}
                        default -> { return false; }
                    }
                }
                case 122 -> {
                    if (!c.params().equals(List.of(38, 38, 1, 0, 5))) return false;
                }
                default -> { return false; }
            }
        }
        return true;
    }

    // Hospital and DLC doors can turn collision off for the single step through.
    private static int animatedExit(List<StoryData.Cmd> list) {
        if (list.size() < 8 || list.getFirst().code() != 250 || list.get(1).code() != 205) return 0;
        if (list.size() == 8 && route(list.get(1), -1, 37, 12, 38, 0) && list.get(6).equals(RESET)
                && list.subList(2, 5).stream().allMatch(c -> c.code() == 505)) return target(list.get(5));
        if (list.size() < 13 || !(route(list.get(1), 0, 17, 15, 18, 15, 19, 37, 0)
                     || route(list.get(1), 0, 36, 17, 15, 18, 15, 19, 37, 0)
                     || route(list.get(1), 0, 17, 15, 18, 15, 19, 0))) return 0;
        int i = 2;
        while (list.get(i).code() == 505) i++;
        if (list.get(i).code() != 205) return 0;
        boolean hidden = route(list.get(i), -1, 37, 12, 39, 38, 0);
        if (!hidden && !route(list.get(i), -1, 12, 0) && !route(list.get(i), -1, 37, 12, 38, 0)) return 0;
        i++;
        while (list.get(i).code() == 505) i++;
        if (list.get(i++).code() != 250) return 0;
        // The DLC gates hide the party on entry and must undo that route on arrival.
        if (hidden) {
            if (list.size() - i != 8 || !list.get(i).equals(FADE_OUT) || !list.get(i + 1).equals(RESET)
                    || list.get(i + 3).code() != 205 || !route(list.get(i + 3), -1, 40, 38, 0)
                    || list.get(i + 4).code() != 505 || list.get(i + 5).code() != 505
                    || !list.get(i + 6).equals(FADE_IN)) return 0;
            return target(list.get(i + 2));
        }
        boolean fade = list.get(i).equals(FADE_OUT);
        if (fade) i++;
        boolean resetFirst = list.get(i).equals(RESET);
        if (resetFirst) i++;
        int dest = target(list.get(i++));
        if (dest == 0 || !resetFirst && !list.get(i++).equals(RESET)) return 0;
        if (fade && elevator(list, i)) i += 2;
        if (fade && !list.get(i++).equals(FADE_IN)) return 0;
        return i == list.size() - 1 ? dest : 0;
    }

    // Exact commands after the opening sound. The interpreter still performs the transfer,
    // the local reset, the fog change and the one-time park progress award.
    private static final StoryData.Cmd END = new StoryData.Cmd(0, 0, List.of());
    private static final StoryData.Cmd RESET = new StoryData.Cmd(117, 0, List.of(6));
    private static final StoryData.Cmd RESET_NIGHT = new StoryData.Cmd(117, 0, List.of(9));
    private static final StoryData.Cmd RESUME_BGM = new StoryData.Cmd(121, 0, List.of(7, 7, 1));
    private static final StoryData.Cmd FADE_OUT = new StoryData.Cmd(221, 0, List.of());
    private static final StoryData.Cmd FADE_IN = new StoryData.Cmd(222, 0, List.of());
    private static final StoryData.Cmd STOP_LEAVES = new StoryData.Cmd(355, 0, List.of("end_fallen_leaves"));
    private static final StoryData.Cmd STOP_FOG = new StoryData.Cmd(355, 0, List.of("rich_fog_stop"));
    private static final StoryData.Cmd STOP_SUN = new StoryData.Cmd(355, 0, List.of("rich_sunshine_stop"));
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
        return northCommands(list, codes, at);
    }

    private static int northCommands(List<StoryData.Cmd> list, int[] codes, int at) {
        if (list.size() != codes.length) return 0;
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

    // Pond e29 is a local descent. Never replace a running battle interpreter with
    // an arbitrary move route, even one whose first commands look like the slide.
    static RObject pondSlide(int map, int event, StoryData.Page page) {
        if (map != 37 || event != 29 || page == null || page.trigger() != 1
                || page.priority() != 1 || page.through() || page.moveType() != 0) return null;
        var list = page.list();
        if (list.size() != 11 || !list.getLast().equals(END) || list.getFirst().code() != 205
                || list.getFirst().indent() != 0 || !route(list.getFirst(), -1, 37, 32, 1, 1, 1, 1, 1, 38, 31, 0))
            return null;
        var slide = (RObject) list.getFirst().params().get(1);
        if (slide.b("skippable")) return null;
        for (int i = 1; i < 10; i++) {
            var line = list.get(i);
            if (line.code() != 505 || line.indent() != 0) return null;
        }
        return slide;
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
