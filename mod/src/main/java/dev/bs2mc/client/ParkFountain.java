package dev.bs2mc.client;

import dev.bs2mc.entity.FountainKind;
import java.util.ArrayList;
import java.util.List;

/** 6/e5. Revolve a continuous stone profile, closing each bowl with its recessed water surface. */
final class ParkFountain {
    record Vertex(float x, float y, float z, float u, float v, float nx, float ny, float nz, int color) {}

    private static final int SIDES = 24;
    private static final int WATER = 0xFFB7EFFF;
    static final List<Vertex> MESH = new ParkFountain().build();

    // At speed 4, update_animation advances after count > 10 (11 VX frames at 60 Hz).
    static int frame(float age) {
        int phase = (int) (age * 3 / 11) % 4;
        return phase == 3 ? 1 : phase;
    }

    private final List<Vertex> vertices = new ArrayList<>();
    private float radius = 3, height;

    private List<Vertex> build() {
        // The paving skirt is wider than the solid bowl. Use the seams at the foot of the drawing.
        float base = FountainKind.PARK_DIAMETER / 2;
        stone(3, .09F, 91, 87);
        stone(2.94F, .14F, 90, 88);
        stone(base, .14F, 92, 83);
        stone(base, .26F, 87, 82);
        stone(2.30F, .34F, 82, 78);
        stone(2.30F, .96F, 84, 74);
        lip(base, 1.18F, .65F);
        pedestal(2.45F, 1.50F);
        lip(1.56F, 2.70F, .42F);
        pedestal(3.95F, 1.15F);
        lip(1.24F, FountainKind.PARK_HEIGHT, 0);
        return List.copyOf(vertices);
    }

    private void pedestal(float top, float spread) {
        float bottom = height;
        stone(radius, bottom + .12F, 57, 54);
        stone(radius * .72F, bottom + .23F, 46, 43);
        stone(radius, top - .38F, 57, 49);
        stone(radius * 1.26F, top - .29F, 44, 41);
        stone(spread * .78F, top - .18F, 31, 26);
        stone(spread, top, 30, 25);
    }

    private void lip(float outer, float top, float centre) {
        stone(outer, top - .13F, 75, 72);
        stone(outer, top - .035F, 73, 69);
        stone(outer - .05F, top, 70, 67);
        stone(outer - .19F, top, 67, 63);
        stone(outer - .23F, top - .07F, 64, 69);
        water(centre);
    }

    // One flat normal per stone facet. UVs stay on the opaque central strip of the 96px frame.
    private void stone(float r, float y, int low, int high) {
        float rise = y - height, run = radius - r;
        float slope = run * (float) Math.cos(Math.PI / SIDES);
        float len = (float) Math.hypot(rise, slope);
        for (int i = 0; i < SIDES; i++) {
            double mid = (i + .5) * 2 * Math.PI / SIDES;
            float nx = (float) Math.cos(mid) * rise / len;
            float nz = (float) Math.sin(mid) * rise / len;
            float u = 33 + 10 * (i % 3);
            point(i, radius, height, u, low, nx, slope / len, nz, -1);
            point(i, r, y, u, high, nx, slope / len, nz, -1);
            point(i + 1, r, y, u + 10, high, nx, slope / len, nz, -1);
            point(i + 1, radius, height, u + 10, low, nx, slope / len, nz, -1);
        }
        radius = r;
        height = y;
    }

    // Project the unbroken pool in the top bowl across each tier, leaving the pillar cut out.
    private void water(float centre) {
        for (int i = 0; i < SIDES; i += centre == 0 ? 2 : 1) {
            poolPoint(i, radius);
            poolPoint(i, centre);
            if (centre == 0) poolPoint(i + 2, radius);
            else poolPoint(i + 1, centre);
            poolPoint(i + 1, radius);
        }
        radius = centre;
    }

    private void poolPoint(int i, float r) {
        double angle = (i % SIDES) * 2 * Math.PI / SIDES;
        float u = 48 + (float) Math.cos(angle) * 13 * r / radius;
        float v = 13 + (float) Math.sin(angle) * 6 * r / radius;
        point(i, r, height, u, v, 0, 1, 0, WATER);
    }

    private void point(int i, float r, float y, float u, float v, float nx, float ny, float nz, int color) {
        double angle = (i % SIDES) * 2 * Math.PI / SIDES;
        vertices.add(new Vertex((float) Math.cos(angle) * r, y, (float) Math.sin(angle) * r,
                u, v, nx, ny, nz, color));
    }
}
