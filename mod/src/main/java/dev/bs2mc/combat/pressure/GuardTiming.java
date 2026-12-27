package dev.bs2mc.combat.pressure;

/** VR updateGuard. An early press can be held through recovery but cannot become a fresh parry. */
public final class GuardTiming {
    private static final int RECOVERY = 10;
    private long ready = Long.MIN_VALUE, raised = Long.MIN_VALUE;
    private boolean held, free;
    private long rewarded = Long.MIN_VALUE;

    /** Every frontal hit in the window is parried. The shared guard action pays out only once. */
    public boolean firstReward(long pressTick) {
        if (rewarded == pressTick) return false;
        rewarded = pressTick;
        return true;
    }

    public void press(long now) {
        if (held && raised == now) return;
        // A release and a new use can reach the server between two player ticks.
        release(now);
        held = true;
        raised = now >= ready ? now : Long.MIN_VALUE;
    }

    public void release(long now) {
        if (!held) return;
        if (now >= ready) ready = free ? now : now + RECOVERY;
        held = free = false;
        raised = Long.MIN_VALUE;
    }

    /** Caller checks actual sword use. Missing press events can guard, but never parry. */
    public boolean ready(long now) {
        return now >= ready;
    }

    /** Only call for a frontal blow that reached the guard. */
    public boolean parry(long now, int window) {
        if (!held || raised == Long.MIN_VALUE || raised > now || raised < now - window) return false;
        free = true;
        return true;
    }
}
