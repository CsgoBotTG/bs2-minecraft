package dev.bs2mc.story;

import java.util.List;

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

    private static boolean plain(StoryData.Page page) {
        var cond = page.cond();
        return page.trigger() == 1 && page.priority() == 1 && page.moveType() == 0 && !page.through()
                && cond != null && !cond.switch1() && !cond.switch2() && !cond.variable()
                && !cond.actor() && !cond.selfSwitch();
    }
}
