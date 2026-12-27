package dev.bs2mc.combat.pressure;

/** Only a continuation against the same player who faces another committed attack. */
public final class PairedTempo {
    private PairedTempo() {}

    public static long impact(int step, long now, long proposed, long other, int cooldown) {
        if (step <= 0 || other < now || cooldown <= 0) return proposed;
        long answer = now + cooldown;
        // After each pair, leave room to answer the partner's imminent strike as well.
        // A long, slow warning must not drag this chain along with it.
        if (step % 2 == 0 && other <= answer) answer = other + cooldown;
        return Math.max(proposed, answer);
    }
}
