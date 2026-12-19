package dev.bs2mc.client;

/** VX Game_CharacterBase advances 0,1,2,1 while moving and restores the page pose at rest. */
final class PatrolWalk {
    private double x, z, phase;
    private int lastTick = -1;

    int pattern(int rest, int tick, double px, double pz) {
        double distance = Math.max(Math.abs(px - x), Math.abs(pz - z));
        int elapsed = tick - lastTick;
        // Map events send positions every two ticks. Keep the same foot forward between packets.
        if (lastTick >= 0 && elapsed >= 0 && elapsed <= 2 && distance < .001) return frame(rest, phase);
        x = px;
        z = pz;
        if (lastTick < 0 || elapsed > 5 || elapsed < 0 || distance < .001 || distance > 2) {
            phase = 0;
        } else {
            // EventMotion moves 2 * 3 * 2^speed / 256 blocks per tick, including diagonal steps.
            int speed = Math.clamp(Math.round(Math.log(distance * 256 / (6 * Math.max(1, elapsed))) / Math.log(2)), 1, 6);
            int frames = (int) ((18 - 2 * speed) / 1.5) + 1;
            phase += 3.0 * elapsed / frames;
        }
        lastTick = tick;
        return frame(rest, phase);
    }

    private static int frame(int rest, double phase) {
        int pattern = (rest + (int) phase) & 3;
        return pattern == 3 ? 1 : pattern;
    }
}
