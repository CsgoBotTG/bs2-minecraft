package dev.bs2mc.story;

import java.util.List;

/** Only the two one-shot hallucinations on map 66 can share a tick with a pursuit. */
final class WardCue {
    private WardCue() {}

    static int trigger(Interpreter.Host host, int x, int y) {
        if (!(y == 11 && x >= 55 && x <= 58 || x == 10 && y >= 18 && y <= 21)) return 0;
        for (var event : StoryData.events(66)) {
            if (event.x() != x || event.y() != y) continue;
            var page = host.state().page(66, event);
            if (page == null || page != event.pages().getFirst() || page.trigger() != 1 || page.priority() != 0
                    || !safe(event.id(), page.list())) continue;
            // Do not replace the battle interpreter, complete the troop or change the party leader.
            new Interpreter(host, 66, event.id(), page.list()).tick();
            return event.id();
        }
        return 0;
    }

    static boolean safe(int event, List<StoryData.Cmd> list) {
        int flag = switch (event) {
            case 46, 47, 48, 49 -> 225;
            case 50, 52, 53, 54 -> 455;
            default -> 0;
        };
        if (flag == 0 || list.size() != (flag == 225 ? 5 : 4)) return false;
        var start = list.getFirst();
        if (start.code() != 121 || start.i(0) != flag || start.i(1) != flag || start.i(2) != 0) return false;
        for (int i = 1; i < list.size()-2; i++) if (list.get(i).code() != 250) return false;
        var flash = list.get(list.size()-2);
        return flash.code() == 224 && !flash.b(2) && list.getLast().code() == 0;
    }
}
