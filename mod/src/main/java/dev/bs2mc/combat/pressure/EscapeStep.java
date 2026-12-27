package dev.bs2mc.combat.pressure;

import dev.bs2mc.data.EnemyData.Action;
import java.util.List;

/** VX Ace effect 41 (S6). Flee for a few blocks; never remove a live troop member or finish its battle. */
public final class EscapeStep {
    private EscapeStep() {}
    public static final int SKILL = 6;

    public static boolean passive(List<Action> actions) {
        boolean escape = false;
        for (var action : actions) {
            if (action.skillId() == SKILL) escape = true;
            else if (action.skillId() != 7 && action.skillId() != 284) return false;
        }
        return escape;
    }

    /** Try either diagonal first so a pack scatters, then straight down a narrow passage. */
    public static GroupApproach.Slot destination(GroupApproach.Member self, int attempt) {
        double distance = Math.hypot(self.x(), self.z());
        if (distance < .05 || distance > 6 || attempt < 0 || attempt > 2) return null;
        double side = attempt == 2 ? 0 : ((self.id() + attempt) % 2 == 0 ? 1.6 : -1.6);
        double forward = distance + (attempt == 2 ? 3 : 2.4);
        return new GroupApproach.Slot((self.x() * forward - self.z() * side) / distance,
                (self.z() * forward + self.x() * side) / distance);
    }
}
