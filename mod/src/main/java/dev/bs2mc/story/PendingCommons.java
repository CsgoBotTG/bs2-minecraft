package dev.bs2mc.story;

import dev.bs2mc.data.RObject;
import java.util.ArrayDeque;
import java.util.List;
import java.util.UUID;
import java.util.function.IntPredicate;

/** Server-thread queue. Each common event keeps its own initiator until the interpreter is free. */
final class PendingCommons {
    // A backward step at a region boundary undoes the crossing, even if the player strafed.
    record Entry(int map, int x, int y, int fromX, int fromY, UUID who) {
        int common() {
            var call = StoryData.regionCalls(map).get(StoryData.region(map, x, y));
            return call != null && call[1] == 0 ? call[0] : 0;
        }

        RObject recoilRoute() {
            var ce = StoryData.common(common());
            if (ce == null) return null;
            for (var cmd : ce.list()) {
                if (cmd.code() != 205 || cmd.i(0) != -1 || cmd.params().size() != 2
                        || !(cmd.params().get(1) instanceof RObject r) || !r.b("wait") || r.b("repeat")
                        || r.b("skippable")) continue;
                var steps = r.list("list");
                int[] codes = {35, 13, 36, 0};
                if (steps.size() != codes.length) continue;
                int i = 0;
                while (i < codes.length && steps.get(i) instanceof RObject c && c.i("code") == codes[i]) i++;
                if (i == codes.length) return r;
            }
            return null;
        }
    }

    record Request(int id, UUID who, int itemId, Entry entry) {
        Request(int id, UUID who, int itemId) { this(id, who, itemId, null); }
        Request(int id, UUID who) { this(id, who, 0); }
    }

    private final ArrayDeque<Request> waiting = new ArrayDeque<>();

    boolean isEmpty() { return waiting.isEmpty(); }
    void clear() { waiting.clear(); }
    Request poll() { return waiting.poll(); }

    void wipe(int id) {
        waiting.addFirst(new Request(id, null));
    }

    boolean region(int id, UUID who) {
        return region(id, who, null);
    }

    boolean region(int id, UUID who, Entry entry) {
        boolean recoil = entry != null && who.equals(entry.who) && entry.common() == id && entry.recoilRoute() != null;
        // A second player crossing the same boundary needs a separate return step.
        if (waiting.stream().anyMatch(r -> r.id == id && (!recoil || r.entry == null || who.equals(r.who)))) return false;
        waiting.addLast(new Request(id, who, 0, recoil ? entry : null));
        return true;
    }

    void travel(List<Integer> ids, UUID who) {
        for (int id : ids) waiting.addLast(new Request(id, who));
    }

    boolean item(List<Integer> ids, UUID who, boolean running, IntPredicate exists) {
        return item(ids, who, running, exists, 0);
    }

    boolean item(List<Integer> ids, UUID who, boolean running, IntPredicate exists, int itemId) {
        if (running || !isEmpty() || ids.isEmpty() || !ids.stream().allMatch(exists::test)) return false;
        for (int id : ids) waiting.addLast(new Request(id, who, itemId));
        return true;
    }
}
