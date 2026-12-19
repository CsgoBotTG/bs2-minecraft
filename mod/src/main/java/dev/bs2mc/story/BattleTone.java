package dev.bs2mc.story;

/** The map and the troop have separate screens in VX Ace. Restore the map if combat ends between the two 223s. */
final class BattleTone {
    private int[] map = new int[5];
    private boolean active;

    void map(int[] tone) {
        map = tone.clone();
        active = false;
    }

    int[] show(int[] tone) {
        active = tone[0] != 0 || tone[1] != 0 || tone[2] != 0 || tone[3] != 0;
        return active ? tone : restore(tone[4]);
    }

    int[] finish() {
        if (!active) return null;
        active = false;
        return restore(10); // T187 and T544 return to neutral in 30 VX frames.
    }

    private int[] restore(int ticks) {
        int[] target = map.clone();
        target[4] = ticks;
        return target;
    }
}
