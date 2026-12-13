package dev.bs2mc.story;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** One independent interpreter per enabled trigger-2 event on the party's map. */
final class ParallelCommons {
    private final Map<Integer, Interpreter> running = new HashMap<>();
    private int map;

    void clear() {
        running.clear();
        map = 0;
    }

    void tick(int mapId, boolean fighting, List<StoryData.Common> events, Interpreter.Host host) {
        if (map != mapId) {
            clear();
            map = mapId;
        }
        if (mapId <= 0) return;
        StoryState state = host.state();
        for (StoryData.Common event : events) {
            if (event == null || event.trigger() != 2 || event.list().size() <= 1) continue;
            int id = event.id();
            if (!state.sw(event.switchId())) {
                running.remove(id);
                continue;
            }
            Interpreter in = running.get(id);
            if (in == null) {
                // As in gamemap.js, a fight delays a new run, not an already active route.
                if (fighting) continue;
                in = new Interpreter(host, mapId, 0, event.list());
                running.put(id, in);
            }
            in.tick();
            if (in.awaiting()) in.answer(0); // same non-interactive host as parallel map pages
            if (!in.running() || !state.sw(event.switchId())) running.remove(id);
        }
    }
}
