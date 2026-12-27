package dev.bs2mc.client;

final class LightMath {
    private LightMath() {}

    interface Solid {
        boolean at(int x, int y, int z);
    }

    // Trace from a ceiling fitting to a shared floor corner at head height.
    // The corner itself can belong to the wall that is being lit.
    static boolean blocked(int x, int y, int z, int dx, int dz, Solid solid) {
        int steps = 2*Math.max(Math.abs(dx),Math.abs(dz));
        for (int n=1; n<steps; n++) {
            if (solid.at(x+Math.floorDiv(dx*n,steps),y,z+Math.floorDiv(dz*n,steps))) return true;
        }
        return false;
    }

    static float pool(float u, float v) {
        float t = Math.max(0, 1-u*u-v*v);
        return t*t;
    }

    static int mix(int a, int b, float weight) {
        int f = Math.clamp(Math.round(weight*256),0,256);
        int redBlue = ((a&0xff00ff)*(256-f)+(b&0xff00ff)*f) >>> 8;
        int green = ((a&0x00ff00)*(256-f)+(b&0x00ff00)*f) >>> 8;
        return 0xff000000 | redBlue&0xff00ff | green&0xff00;
    }
}
