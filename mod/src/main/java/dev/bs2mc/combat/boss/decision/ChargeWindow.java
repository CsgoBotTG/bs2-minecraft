package dev.bs2mc.combat.boss.decision;

import dev.bs2mc.data.SkillData;

/** Two-action preparations in States: casting uses the first turn, the following action the second. */
public final class ChargeWindow {
    private ChargeWindow() {}

    // All seven have auto_removal_timing=1, min=max=2 and remove_by_restriction.
    public static boolean preparation(int state) {
        return (state >= 31 && state <= 36) || state == 213;
    }

    /** Only the caster's own buffs are considered. Never touch states added by a troop page. */
    public static boolean expires(int state, SkillData appliedBuff) {
        return preparation(state) && (appliedBuff == null
                || appliedBuff.addsStates().stream().noneMatch(effect -> effect.dataId() == state));
    }
}
