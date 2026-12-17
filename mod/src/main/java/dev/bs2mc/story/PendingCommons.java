package dev.bs2mc.story;

import java.util.ArrayDeque;
import java.util.List;
import java.util.UUID;
import java.util.function.IntPredicate;

/** Server-thread queue. Each common event keeps its own initiator until the interpreter is free. */
final class PendingCommons {
    record Request(int id, UUID who, int itemId) {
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
        if (waiting.stream().anyMatch(r -> r.id == id)) return false;
        waiting.addLast(new Request(id, who));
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
