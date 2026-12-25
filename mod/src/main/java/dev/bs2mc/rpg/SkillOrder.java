package dev.bs2mc.rpg;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import net.minecraft.nbt.CompoundTag;

/** Per-player preferences only. Neither a saved id nor a menu row can grant a skill. */
final class SkillOrder {
    private SkillOrder() {}

    private static final String QUICK = "bs2mc_quick_skill"; // existing worlds
    private static final String ORDER = "bs2mc_skill_order";

    static boolean custom(CompoundTag data) {
        return data.contains(ORDER);
    }

    /** Do not rewrite the saved order here: a temporarily unequipped art will return to its old position. */
    static List<Integer> choices(CompoundTag data, List<Integer> available) {
        if (!custom(data)) return available;
        var valid = new HashSet<>(available);
        return Arrays.stream(data.getIntArray(ORDER).orElseGet(() -> new int[0]))
                .boxed().filter(valid::remove).toList();
    }

    /** Original list editor. A second click removes an entry, adding it again moves it last. */
    static List<Integer> toggle(List<Integer> draft, int id) {
        var next = new ArrayList<>(draft);
        if (!next.remove(Integer.valueOf(id))) next.add(id);
        return List.copyOf(next);
    }

    static List<Integer> move(List<Integer> draft, int id, int direction) {
        int i = draft.indexOf(id);
        if (i < 0 || direction == 0) return draft;
        var next = new ArrayList<>(draft);
        java.util.Collections.swap(next, i, Math.floorMod(i + Integer.signum(direction), draft.size()));
        return List.copyOf(next);
    }

    static boolean saveRows(CompoundTag data, Menus.View<Integer> view, String token,
                            List<Integer> rows, List<Integer> available) {
        var order = new ArrayList<Integer>();
        for (int row : rows) {
            var id = view.pick(token, row);
            if (id == null || id <= 0) return false;
            order.add(id);
        }
        return save(data, order, available);
    }

    /** Only an explicit reset returns to automatic mode. A stale draft cannot replace the last valid order. */
    static boolean save(CompoundTag data, List<Integer> draft, List<Integer> available) {
        if (draft.isEmpty() || !available.containsAll(draft) || new HashSet<>(draft).size() != draft.size()) return false;
        data.putIntArray(ORDER, draft.stream().mapToInt(Integer::intValue).toArray());
        if (!draft.contains(data.getIntOr(QUICK, 0))) select(data, draft.getFirst());
        return true;
    }

    static void automatic(CompoundTag data) {
        data.remove(ORDER);
        data.remove(QUICK);
    }

    static void select(CompoundTag data, int id) {
        data.putInt(QUICK, id);
    }

    /** An unavailable selection falls back to the first *chosen* skill, never an unrelated spell. */
    static int at(CompoundTag data, List<Integer> choices, int offset) {
        if (choices.isEmpty()) return 0;
        int pos = Math.max(0, choices.indexOf(data.getIntOr(QUICK, 0)));
        return choices.get(Math.floorMod(pos + offset, choices.size()));
    }
}
