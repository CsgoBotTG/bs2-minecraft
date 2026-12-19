package dev.bs2mc.story;

import java.util.List;

/** A single synchronous action alongside the waiting 301. Never run dialogue, scripts or a second battle. */
final class FieldPickup {
    private FieldPickup() {}

    static boolean available(StoryState state, int map, StoryData.Event event, StoryData.Page page) {
        if (page == null || page.trigger() != 0 || page.priority() != 1 || page.through()
                || !"!Flame".equals(page.characterName()) || page.characterIndex() != 6
                || event.pages().size() != 2 || page != event.pages().getFirst()
                || state.self(map, event.id(), "A") || state.page(map, event) != page) return false;
        var spent = event.pages().getLast();
        var cond = spent.cond();
        if (!cond.selfSwitch() || !"A".equals(cond.selfSwitchCh()) || cond.switch1() || cond.switch2()
                || cond.item() || cond.variable() || cond.actor() || !spent.characterName().isEmpty()
                || spent.list().size() != 1 || spent.list().getFirst().code() != 0) return false;
        var list = page.list();
        if (list.size() < 3 || list.size() > 5 || list.getLast().code() != 0) return false;
        int flags = 0;
        for (int i = 0; i < list.size() - 1; i++) {
            var c = list.get(i);
            if (c.indent() != 0) return false;
            if (c.code() == 123 && c.params().equals(List.of("A", 0))) {
                flags++;
                continue;
            }
            if (c.code() < 126 || c.code() > 128 || c.i(0) <= 0 || c.i(3) <= 0) return false;
            if (!c.params().equals(c.code() == 126 ? List.of(c.i(0), 0, 0, c.i(3))
                    : List.of(c.i(0), 0, 0, c.i(3), false))) return false;
        }
        return flags == 1;
    }

    static boolean take(Interpreter.Host host, int map, StoryData.Event event, StoryData.Page page) {
        if (!available(host.state(), map, event, page)) return false;
        new Interpreter(host, map, event.id(), page.list()).tick();
        return true;
    }
}
