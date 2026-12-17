package dev.bs2mc.story;

import dev.bs2mc.map.MapLayout;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/** A single transit for the caller. Never inject I47 into the shared bag or change page conditions. */
final class PlaytestDoor {
    private PlaytestDoor() {}

    // Only 51/e3 has this plain I47 -> C door. Other I47 pages can branch or run story events.
    static StoryData.Page passage(int map, StoryData.Event event, StoryData.Page active, boolean god, boolean fighting) {
        if (!god || fighting || map != 51 || event == null || event.id() != 3 || event.x() != 23 || event.y() != 58
                || event.pages().size() != 3) return null;
        var locked = event.pages().get(0);
        var keyed = event.pages().get(1);
        var open = event.pages().get(2);
        if (active != locked && active != keyed) return null; // already open: ordinary transfer
        if (!plain(locked) || locked.cond().item() || !plain(keyed) || !keyed.cond().item() || keyed.cond().itemId() != 47)
            return null;
        var message = locked.list();
        if (message.size() != 4 || message.get(0).code() != 250 || message.get(1).code() != 101
                || message.get(2).code() != 401 || message.get(3).code() != 0) return null;
        var use = keyed.list();
        if (use.size() != 15 || use.get(0).indent() != 0 || use.get(1).indent() != 0
                || use.get(0).code() != 123 || !use.get(0).params().equals(List.of("C", 0))
                || use.get(1).code() != 126 || !use.get(1).params().equals(List.of(47, 1, 0, 1))) return null;
        if (EscapeDoor.destination(open) != 53 || !open.cond().selfSwitch()
                || !open.list().get(11).params().equals(List.of(0, 53, 23, 78, 8, 0))) return null;
        // A 205 move route can contain a script even when its 505 continuation lines are unchanged.
        if (EscapeDoor.directTransfer(use.subList(2, use.size())) != 53
                || !use.get(13).params().equals(open.list().get(11).params())) return null;
        return open;
    }

    // A tavern or upper-city entrance still executes its own facing check, travel and post-arrival events.
    static int keyedDestination(int map, StoryData.Event event) {
        if (event == null) return 0;
        if (map == 51 && event.id() == 3) return 53;
        if (map == 3 && event.id() == 13 && event.x() == 6 && event.y() == 3) return 59;
        if (map == 8 && event.id() == 48 && event.x() == 41 && event.y() == 10) return 151;
        return 0;
    }

    static StoryData.Page cityPassage(int map, StoryData.Event event, StoryData.Page active, boolean god, boolean fighting, boolean north) {
        int destination = keyedDestination(map, event);
        if (!god || fighting || !north || destination == 0 || map == 51 || event.pages().size() != 3) return null;
        var keyed = event.pages().get(1);
        var open = event.pages().getLast();
        if (active != event.pages().getFirst() && active != keyed) return null;
        for (var page : event.pages()) {
            var c = page.cond();
            if (page.trigger() != 0 || page.priority() != 0 || !page.characterName().equals("!_doors")
                    || c == null || c.switch1() || c.switch2() || c.variable() || c.actor()
                    || c.item() != (page == keyed) || c.selfSwitch() != (page == open)) return null;
        }
        if (keyed.cond().itemId() != 47 || !open.cond().selfSwitchCh().equals("C")) return null;
        var list = open.list();
        if (list.isEmpty() || !list.getFirst().equals(cmd(111, 6, -1, 8))
                || list.stream().filter(c -> c.code() == 201).count() != 1
                || list.stream().noneMatch(c -> c.code() == 201 && c.i(0) == 0 && c.i(1) == destination)
                || list.stream().anyMatch(c -> c.code() == 123 || c.code() == 126 || c.code() == 301)) return null;
        return open;
    }

    // 2/e60p0 closes the gate behind the hero. Never skip that scene or its outstanding effects.
    static boolean gate(StoryState story, int map, StoryData.Event event, StoryData.Page active,
                        boolean god, boolean fighting) {
        if (!god || fighting || event == null) return false;
        boolean trap = map == 2 && event.id() == 60 && event.x() == 31 && event.y() == 44;
        if (trap) {
            if (!story.sw(179) || !story.sw(180) || story.sw(7) || story.flag("noMenu") != null) return false;
        } else if (!(map == 5 && event.id() == 21 && event.x() == 64 && event.y() == 23)
                && !(map == 6 && event.id() == 3 && event.x() == 37 && event.y() == 71)) return false;
        var pages = event.pages();
        if (pages.size() != (trap ? 4 : 3) || active != story.page(map, event)) return false;
        var locked = pages.get(trap ? 1 : 0);
        var keyed = pages.get(trap ? 2 : 1);
        var open = pages.getLast();
        if (active != locked && active != keyed) return false;
        if (!plain(locked, trap) || locked.cond().item() || !plain(keyed, false)
                || !keyed.cond().item() || keyed.cond().itemId() != 47
                || !"!Doorhoh1".equals(locked.characterName()) || !locked.characterName().equals(keyed.characterName()))
            return false;
        var cond = open.cond();
        if (cond == null || !cond.selfSwitch() || !"A".equals(cond.selfSwitchCh()) || cond.switch1()
                || cond.switch2() || cond.variable() || cond.item() || cond.actor() || open.priority() != 0
                || open.trigger() != 0 || !open.characterName().isEmpty() || !open.list().equals(List.of(cmd(0)))) return false;
        var message = locked.list();
        var use = keyed.list();
        if (message.size() != 4 || message.get(0).code() != 250 || message.get(1).code() != 101
                || message.get(2).code() != 401 || message.get(3).code() != 0
                || use.size() != (trap ? 8 : 4) || use.getFirst().code() != 250
                || !use.get(1).equals(cmd(123, "A", 0)) || !use.get(2).equals(cmd(126, 47, 1, 0, 1))
                || !use.getLast().equals(cmd(0))) return false;
        return !trap || use.subList(3, 7).equals(List.of(cmd(135, 1), cmd(121, 179, 179, 0),
                cmd(121, 180, 180, 0), cmd(121, 7, 7, 1)));
    }

    private static StoryData.Cmd cmd(int code, Object... params) {
        return new StoryData.Cmd(code, 0, List.of(params));
    }

    // These openings run north/south. Only cross one flat gate from an adjacent cell.
    static Vec3 landing(MapLayout map, StoryData.Event gate, Vec3 from) {
        int x = gate.x(), y = gate.y();
        if (map.cellX((int) Math.floor(from.x)) != x) return null;
        int step = y - map.cellY((int) Math.floor(from.z));
        if (Math.abs(step) != 1) return null;
        int top = map.top(x, y);
        if (top == MapLayout.NO_TOP || map.top(x, y - step) != top || map.top(x, y + step) != top
                || Math.abs(from.y - top - 1.0) > 0.01) return null;
        var pass = StoryData.passage(map.mapId());
        int dir = step == 1 ? 2 : 8;
        if (pass == null || !pass.passable(x, y - step, dir) || !pass.passable(x, y, 10 - dir)
                || !pass.passable(x, y, dir) || !pass.passable(x, y + step, 10 - dir)) return null;
        return new Vec3(map.ox() + (x + 0.5) * MapLayout.BLOCKS, top + 1.0,
                map.oz() + (y + step + 0.5) * MapLayout.BLOCKS);
    }

    private static boolean plain(StoryData.Page page) {
        return plain(page, false);
    }

    private static boolean plain(StoryData.Page page, boolean trap) {
        var cond = page.cond();
        return page.trigger() == 1 && page.priority() == 1 && page.moveType() == 0 && !page.through()
                && cond != null && cond.switch1() == trap && (!trap || cond.switch1Id() == 180) && !cond.switch2() && !cond.variable()
                && !cond.actor() && !cond.selfSwitch();
    }
}
