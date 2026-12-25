package dev.bs2mc.client;

import java.util.Random;

/** Two seamless latitude strips. A fixed sky and a translucent cloud deck share one texture. */
final class Moonlight {
    static final int WIDTH = 2048, ROWS = 640, HORIZON = 512;
    private static final int OFFSET = WIDTH * ROWS;
    private static final float MOON_X = 101, MOON_Y = 308, RADIUS = 38;

    private Moonlight() {}

    // Horizontal period is exactly one revolution, including fine details on the moon.
    private static float lattice(int x, int y, int mask) {
        int n = (x & mask) * 76831 ^ y * 0x9E3779B9;
        n = (n ^ (n >>> 16)) * 0x7feb352d;
        n = (n ^ (n >>> 15)) * 0x846ca68b;
        return (n >>> 8) * 0x1.0p-24F;
    }

    private static float mix(float a, float b, float t) { return a+(b-a)*t; }

    private static float smooth(float t) {
        t = Math.clamp(t,0,1);
        return t*t*(3-2*t);
    }

    private static float noise(float x, float y, int scale) {
        x /= scale;
        y /= scale;
        int i = (int)Math.floor(x), j = (int)Math.floor(y);
        float u = smooth(x-i), v = smooth(y-j);
        int mask = WIDTH/scale-1;
        return mix(mix(lattice(i,j,mask), lattice(i+1,j,mask),u),
                mix(lattice(i,j+1,mask), lattice(i+1,j+1,mask),u),v);
    }

    private static float billows(float x, float y) {
        float warp = noise(x,y,128)*58;
        x += warp;
        y += warp*.47F;
        return noise(x,y,128)*.42F + noise(x,y,64)*.26F + noise(x,y,32)*.15F
                + noise(x,y,16)*.09F + noise(x,y,8)*.05F + noise(x,y,4)*.03F;
    }

    private static int channel(float c) { return Math.clamp(Math.round(c),0,255); }

    private static int colour(float r, float g, float b, float alpha) {
        return channel(alpha)<<24 | channel(r)<<16 | channel(g)<<8 | channel(b);
    }

    static int[] bake() {
        int[] pixels = new int[2*OFFSET];
        Random random = new Random(4891);
        for (int y=0; y<ROWS; y++) {
            float horizon = smooth((y-70)/442F);
            float rim = smooth((y-345)/167F);
            float depth = smooth((y-HORIZON)/127F);
            float veil = smooth(y/172F) * (1-smooth((y-441)/71F));
            float stretch = (float)Math.sin(y * Math.PI / (HORIZON*2));
            for (int x=0; x<WIDTH; x++) {
                int k = y*WIDTH+x;
                float dx = Math.min(Math.abs(x-MOON_X), WIDTH-Math.abs(x-MOON_X))*.81F;
                float dy = y-MOON_Y;
                float d = (float)Math.sqrt(dx*dx+dy*dy);
                float halo = 1/(1+d*d*.00014F);
                float grain = random.nextFloat()-.5F;
                float haze = (billows(x, y*2.7F)-.5F)*veil;
                float atmosphere = (1-depth)*(halo*94+haze*30+grain*2);
                float r = 9+30*horizon+84*rim+atmosphere;
                float g = 11+34*horizon+54*rim+atmosphere*1.03F;
                float b = 28+46*horizon+40*rim+atmosphere*1.13F;
                if (d < RADIUS+.5F) {
                    float coverage = smooth(RADIUS+.5F-d);
                    float maria = smooth((billows(x*6,y*6)-.48F)*7);
                    float relief = maria*33 + 19*(dy/RADIUS) + grain*6;
                    float edge = 1-smooth((RADIUS-d)/4);
                    r = mix(r,255-relief+edge*45,coverage);
                    g = mix(g,242-relief+edge*32,coverage);
                    b = mix(b,211-relief*.6F+edge*19,coverage);
                } else if (y < HORIZON && random.nextFloat() < .0019F*stretch) {
                    float glint = (1-halo)*veil*random.nextFloat()*145;
                    r += glint;
                    g += glint;
                    b += glint*1.15F;
                }
                pixels[k] = colour(mix(r,24,depth),mix(g,20,depth),mix(b,35,depth),255);
                if (veil == 0) continue;
                float f = billows(x+737,y*2.15F+1024);
                float density = smooth((f-.37F)*3.9F);
                float fold = 22+36*(1-density)+haze*25+grain*2;
                pixels[k+OFFSET] = colour(fold+rim*47,fold+1+rim*24,fold+19+rim*19,veil*density*194);
            }
        }
        return pixels;
    }
}
