package dev.bs2mc.client;

import dev.bs2mc.net.MenuPayload;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/** Local editor state. All numbers are row indices in the original menu, never database IDs. */
final class MenuArtOrder {
    private record State(List<Integer> order, Map<Integer, Integer> removed, boolean automatic) {}

    final List<Integer> available;
    private final State initial;
    private State state;
    private final ArrayDeque<State> history = new ArrayDeque<>();

    MenuArtOrder(List<MenuPayload.Entry> entries) {
        available = IntStream.range(2, entries.size()).filter(i -> entries.get(i).enabled()).boxed().toList();
        var chosen = available.stream().filter(i -> entries.get(i).binding() < 0)
                .sorted(Comparator.comparingInt(i -> -entries.get(i).binding())).toList();
        initial = new State(chosen, Map.of(), !entries.get(1).right().isEmpty());
        state = initial;
    }

    List<Integer> rows() { return state.order; }
    boolean automatic() { return state.automatic; }
    boolean changed() { return state.automatic != initial.automatic || !state.order.equals(initial.order); }
    boolean canUndo() { return !history.isEmpty(); }
    void undo() { if (canUndo()) state = history.pop(); }
    void clear() { apply(List.of(), false); }
    void all() { apply(available, true); }

    private void apply(List<Integer> order, boolean automatic) {
        if (order.equals(state.order) && automatic == state.automatic) return;
        var removed = new HashMap<>(state.removed);
        for (int i = 0; i < state.order.size(); i++) {
            int row = state.order.get(i);
            if (!order.contains(row)) removed.put(row, i);
        }
        history.push(state);
        if (history.size() > 32) history.removeLast();
        state = new State(List.copyOf(order), Map.copyOf(removed), automatic);
    }

    void toggle(int row) {
        if (!available.contains(row)) return;
        var order = new ArrayList<>(rows());
        if (!order.remove(Integer.valueOf(row)))
            order.add(Math.min(order.size(), state.removed.getOrDefault(row, order.size())), row);
        apply(order, false);
    }

    void move(int row, int direction) {
        int at = rows().indexOf(row);
        if (at >= 0) place(row, Math.floorMod(at + direction, rows().size()));
    }

    void place(int row, int at) {
        if (!available.contains(row) || at < 0 || at > rows().size()) return;
        int from = rows().indexOf(row);
        if (from == at) return;
        var order = new ArrayList<>(rows());
        if (at == order.size()) {
            if (from >= 0) order.remove(from);
            order.add(row);
        } else if (from < 0) order.set(at, row);
        else Collections.swap(order, from, at);
        apply(order, false);
    }
}
