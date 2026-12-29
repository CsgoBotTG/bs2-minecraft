package dev.bs2mc.combat.pressure;

/** New warnings against a player who already faces a committed attack. */
public final class PairedTempo {
    private PairedTempo() {}

    /** For two dodgeable patrol openers, avoid the dead time between the end of one
     * evade and the next legal press. Delay only the new warning. Never split a shared parry. */
    public static long opening(long proposed, long other, int protectedTicks, int cooldown) {
        long gap = Math.abs(proposed - other);
        if (gap < protectedTicks || gap >= cooldown) return proposed;
        return proposed < other ? other : other + cooldown;
    }

    /** Check every new warning against the other attack, even if only one is a follow-up. */
    public static long wave(int step, long now, long proposed, long other, int protectedTicks, int cooldown) {
        long end = impact(step, now, proposed, other, cooldown);
        return opening(end, other, protectedTicks, cooldown);
    }

    public static long impact(int step, long now, long proposed, long other, int cooldown) {
        if (step <= 0 || other < now || cooldown <= 0) return proposed;
        long answer = now + cooldown;
        // After each pair, leave room to answer the partner's imminent strike as well.
        // A long, slow warning must not drag this chain along with it.
        if (step % 2 == 0 && other <= answer) answer = other + cooldown;
        return Math.max(proposed, answer);
    }
}
