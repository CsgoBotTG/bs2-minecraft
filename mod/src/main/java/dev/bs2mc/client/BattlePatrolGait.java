package dev.bs2mc.client;

/** Leg motion in the unmirrored painting. The two sides of the gap between the legs share
 * vertices with the legs: even the cards' touching greaves cannot split the painting. */
record BattlePatrolGait(Legs legs, float sweep, float lift, int dir) {
    // All distances in source texels. The cleric also has a grounded staff to the left.
    record Legs(int hip, int knee, int left, int right, int stride, int rise, int staff) {}

    static BattlePatrolGait moving(BattlePatrol patrol, int dir, float swing, float passing) {
        if (patrol == null || patrol.legs == null) return null;
        float speedSquared = swing * swing + passing * passing;
        if (speedSquared < .005F * .005F) return null;
        // The free foot passes the planted one a quarter cycle after the stride reaches its limit.
        // Cap the whole stride at running speed so neither component pauses at its extreme.
        float gain = speedSquared > .25F ? 1F / (float) Math.sqrt(speedSquared) : 2F;
        return new BattlePatrolGait(patrol.legs, swing * gain, passing * gain, dir);
    }

    private boolean profile() {
        return dir == 4 || dir == 6;
    }

    float lean() {
        // Transfer weight over the planted boot, or lean into the run in profile.
        if (profile()) return -(Math.abs(sweep) + .68F * Math.abs(lift));
        return (dir == 8 ? 1.4F : -1.4F) * lift;
    }

    float rise(boolean left, boolean knee) {
        return Math.max(0, left ? lift : -lift) * legs.rise * (knee ? .35F : 1F);
    }

    float reach(boolean left, boolean knee) {
        // Preserve the painted width of the shoes even as the legs come together.
        float span = Math.max(sweep * legs.stride, -.27F * (legs.right - legs.left));
        float stride = (left ? -span : span) * (profile() ? 1F : .18F);
        if (!knee) return stride;
        // Bend the free knee toward the direction of travel. Front and rear views foreshorten it.
        return .43F * stride - (profile() ? .65F * rise(left, false) : 0F);
    }
}
