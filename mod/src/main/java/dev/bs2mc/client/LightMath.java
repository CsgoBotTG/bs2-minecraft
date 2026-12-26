package dev.bs2mc.client;

final class LightMath {
    private LightMath() {}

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
