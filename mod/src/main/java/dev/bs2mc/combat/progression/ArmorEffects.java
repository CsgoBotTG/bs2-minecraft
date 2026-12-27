package dev.bs2mc.combat.progression;

import dev.bs2mc.combat.PlayerStates;
import dev.bs2mc.data.RObject;
import dev.bs2mc.data.SkillData;
import dev.bs2mc.data.StateData;
import dev.bs2mc.rpg.Hero;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** Defender-side VX Ace special parameters. Independent of DEF/MDF, elements and flasks. */
public final class ArmorEffects {
    public static final boolean ENABLED = Boolean.parseBoolean(System.getProperty("bs2mc.gearTraits", "true"));
    private static final int GUARD = 1, PHYSICAL = 6, MAGIC = 7;

    private ArmorEffects() {}

    /** Use on damage from an enemy's formula, before blocking. Fixed executions and HP effects bypass it. */
    public static double incoming(Player player, SkillData skill) {
        if (!ENABLED) return 1;
        int stat = parameter(skill);
        return stat < 0 ? 1 : rate(player, stat);
    }

    static int parameter(SkillData skill) {
        if (skill == null || (skill.damageType() != 1 && skill.damageType() != 2 && skill.damageType() != 5 && skill.damageType() != 6)) return -1;
        return switch (skill.hitType()) {
            case 1 -> PHYSICAL;
            case 2 -> MAGIC;
            default -> -1;
        };
    }

    /** Factor on the existing ordinary guard share. No additional bonus merely for occupying slot 1. */
    public static float guard(Player player) {
        return ENABLED ? guardFactor(rate(player, GUARD)) : 1;
    }

    static float guardFactor(double grd) {
        return (float) (1 / Math.max(.5, grd));
    }

    private static double rate(Player player, int stat) {
        if (!(player instanceof ServerPlayer sp) || sp.level().getServer() == null) return 1;
        var hero = Hero.of(sp);
        double value = rate(Hero.spirit(hero.partner()), stat);
        for (int k = 0; k < Hero.SLOTS; k++)
            value *= rate(Hero.dbItem(k == 0 ? 'w' : 'a', hero.equip(k)), stat);
        for (var state : PlayerStates.states(sp)) value *= stateRate(state, stat);
        return Math.max(0, value);
    }

    static double rate(RObject source, int stat) {
        if (source == null) return 1;
        double value = 1;
        for (Object o : source.list("features"))
            if (o instanceof RObject f && f.i("code") == 23 && f.i("data_id") == stat)
                value *= f.d("value");
        return value;
    }

    static double stateRate(StateData state, int stat) {
        double value = 1;
        for (var f : state.features()) if (f.code() == 23 && f.dataId() == stat) value *= f.value();
        return value;
    }
}
