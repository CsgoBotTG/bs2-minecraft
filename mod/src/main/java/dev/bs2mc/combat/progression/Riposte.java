package dev.bs2mc.combat.progression;

import java.util.HashMap;
import java.util.UUID;

/** One reply to the same enemy per player, only while perfect guard's existing reward lasts. */
public final class Riposte {
    private record Opening(long until, boolean dodge) {}
    private final HashMap<UUID, Opening> expiry = new HashMap<>();

    public void open(UUID player, long now, int ticks) {
        expiry.values().removeIf(t -> t.until <= now);
        expiry.put(player, new Opening(now + ticks, false));
    }

    /** A roll through a live hit never extends or replaces a stronger parry. */
    public void rolled(UUID player, long now) {
        expiry.values().removeIf(t -> t.until <= now);
        expiry.putIfAbsent(player, new Opening(now + 40, true));
    }

    /** Tells only the owners of live openings. Looking at the cue must not consume a hit. */
    public boolean signal(long now, java.util.function.BiConsumer<UUID,Boolean> show) {
        expiry.values().removeIf(t -> t.until <= now);
        expiry.forEach((player, t) -> show.accept(player, t.dodge));
        return !expiry.isEmpty();
    }

    public double spend(UUID player, long now) {
        Opening opening = expiry.remove(player);
        if (opening == null || opening.until <= now) return 0;
        return opening.dodge ? .5 : 1;
    }

    /** A sure hit can be a spell. Physical delivery can also carry an exclusively magical formula. */
    public static int stat(dev.bs2mc.data.SkillData skill) {
        if (skill == null || skill.formula() == null || (skill.damageType() != 1 && skill.damageType() != 5)) return -1;
        if (skill.id() >= 984 && skill.id() <= 986 && WeaponAttack.special(skill)) return 0;
        String formula = skill.formula();
        if (formula.contains("a.atk")) return 2;
        return formula.contains("a.mat") ? 4 : -1;
    }

    /** Leiden's axes contribute 10% of current HP instead of 4 ATK. Use the same units for the floor. */
    public static double weaponFloor(int[] target, double factor, int stat, int[] user, int hp) {
        return floor(target[0], factor, stat == 0 ? Math.max(0, hp) / 40.0 : user[stat],
                target[stat == 4 ? 5 : 3]);
    }

    /** The 5000 HP reference fight in combat-design is already paced for ordinary swings.
     * Scale only the excess, independent of party HP or server tuning, and leave resistance intact. */
    public static double floor(double baseHp, double classFactor, double attack, double defense) {
        if (baseHp <= 5000 || attack <= 0) return 0;
        double leverage = attack / (attack + 25 + Math.max(0, defense) * .20);
        return (baseHp - 5000) * classFactor * .055 * leverage;
    }
}
