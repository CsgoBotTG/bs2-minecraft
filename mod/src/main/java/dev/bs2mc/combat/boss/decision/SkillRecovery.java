package dev.bs2mc.combat.boss.decision;

import dev.bs2mc.data.EnemyData.Action;
import dev.bs2mc.data.SkillData;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Script 141. Each fighter owns its timers, measured in server ticks (VR commitSkill). */
public final class SkillRecovery {
    private static final Pattern NOTE = Pattern.compile("<クールタイム[:：]\\s*(\\d{1,8})\\s*>");
    private final Map<Integer, Long> ready = new HashMap<>();

    public static int ticks(String note) {
        if (note == null) return 0;
        var match = NOTE.matcher(note);
        return match.find() ? (int) Math.min(Integer.MAX_VALUE, 30L * Integer.parseInt(match.group(1))) : 0;
    }

    public void start(SkillData skill, long now) {
        int delay = ticks(skill.note());
        if (delay > 0) ready.put(skill.id(), now + delay);
    }

    /** Filter before rating cutoff. Otherwise Edith's flight below 50% suppresses every attack. */
    public List<Action> filter(List<Action> actions, long now) {
        if (ready.isEmpty()) return actions;
        ready.values().removeIf(t -> t <= now);
        return ready.isEmpty() ? actions : actions.stream().filter(a -> !ready.containsKey(a.skillId())).toList();
    }

    public boolean ready(int skill, long now) { return ready.getOrDefault(skill, 0L) <= now; }

    public void clear() { ready.clear(); }
}
