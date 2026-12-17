package dev.bs2mc.client;

/** Selection consumes the press even when a trackpad moves less than one notch. */
final class SkillGesture {
    private boolean held, scrolled;
    private double remainder;
    private long started;

    boolean held() { return held; }

    boolean visible(long now) { return held && (scrolled || now - started >= 200); }

    void press(long now) {
        if (held) return;
        started = now;
        held = true;
    }

    int scroll(double delta, long now) {
        if (!Double.isFinite(delta) || delta == 0) return 0;
        press(now);
        scrolled = true;
        if (Math.signum(delta) != Math.signum(remainder)) remainder = 0;
        remainder += delta;
        if (Math.abs(remainder) < 1) return 0;
        remainder = 0;
        return delta > 0 ? -1 : 1;
    }

    boolean release(long now) {
        boolean cast = held && !scrolled && now - started < 200;
        cancel();
        return cast;
    }

    void cancel() {
        held = scrolled = false;
        remainder = 0;
    }
}
