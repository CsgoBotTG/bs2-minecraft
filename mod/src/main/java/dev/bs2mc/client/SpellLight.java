package dev.bs2mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.OverlayTexture;

import static net.minecraft.util.Mth.cos;
import static net.minecraft.util.Mth.sin;

/** Local substitutes for missing RTP cells. Follow the real target, frame clock and authored gaps. */
record SpellLight(PoseStack.Pose pose, VertexConsumer buffer, float intensity) {
    enum Shape {
        BLOCK, PARRY, ASH, CUT, BACKSTAB, SWORD, REND, BREAK, SHOT, HEAL, BLESS, HEX, VENOM, MIASMA,
        WATER, SOUL, RAIN, DARK, DRAIN, QUAKE, MIST, VORPAL, BOLT, FIRE, COLUMN
    }

    /** Map 137, audience before T186: commands 212 on events 9 and 10. Other map effects retain mist. */
    static Shape substitute(int id, boolean attached) {
        return attached || id == 65 || id == 57 ? shape(id) : null;
    }

    // Animation IDs, not skill IDs. An unknown sheet keeps the ordinary particle fallback.
    static Shape shape(int id) {
        return switch (id) {
            case 31 -> Shape.MIST;
            case 57, 58, 59, 422 -> Shape.FIRE;
            case 65, 66 -> Shape.BOLT;
            case 108 -> Shape.COLUMN;
            case 479 -> Shape.VORPAL;
            case 218 -> Shape.BACKSTAB;
            case 221 -> Shape.CUT;
            case 243, 244, 245 -> Shape.SWORD;
            case 233 -> Shape.REND;
            case 135, 181 -> Shape.BREAK;
            case 217, 240, 246, 247, 385 -> Shape.SHOT;
            case 37, 39, 40, 42, 228 -> Shape.HEAL;
            case 43, 44, 350 -> Shape.BLESS;
            case 45, 46, 54, 56 -> Shape.HEX;
            case 299, 300 -> Shape.VENOM;
            case 258 -> Shape.MIASMA;
            case 69, 263 -> Shape.WATER;
            case 75, 76, 229, 295 -> Shape.SOUL;
            case 296 -> Shape.RAIN;
            case 77, 78, 253, 265 -> Shape.DARK;
            case 49, 289 -> Shape.DRAIN;
            case 71, 236, 288, 315 -> Shape.QUAKE;
            default -> null;
        };
    }

    static void submit(PoseStack stack, SubmitNodeCollector collector, Shape shape, float age, boolean self) {
        collector.order(2).submitCustomGeometry(stack, CombatLight.animation.apply(Telegraph.white()), (pose, buffer) -> {
            var light = new SpellLight(pose, buffer, self ? 0.48F : 1F);
            switch (shape) {
                case BLOCK, PARRY -> light.deflect(age, shape == Shape.PARRY);
                case MIST -> light.mist(age, 0xC2B9DA);
                case MIASMA -> light.mist(age, 0x99E38B);
                case VORPAL -> light.vorpal(age);
                case BOLT -> light.bolt(age);
                case FIRE -> light.fire(age);
                case COLUMN -> light.column(age);
                case ASH -> light.ash(age);
                case CUT, SWORD -> light.cut(age);
                case BACKSTAB -> light.backstab(age);
                case REND -> light.rend(age);
                case BREAK -> light.shatter(age);
                case SHOT -> light.burst(age, 0xFFA356);
                case HEAL -> light.spiral(age, 0x6BFFC4, false);
                case BLESS -> light.spiral(age, 0xFFCE5A, false);
                case HEX -> light.spiral(age, 0xA97AFF, true);
                case VENOM -> light.bubbles(age, 0xD079FF, 0x75FFB4);
                case WATER -> light.bubbles(age, 0x4DCBFF, 0xCBFBFF);
                case SOUL -> light.rays(age, 0x54C9FF, false);
                case RAIN -> light.rays(age, 0xA469FF, true);
                case DARK -> light.vortex(age, 0x9260F8);
                case DRAIN -> light.vortex(age, 0xFF466C);
                case QUAKE -> {
                    light.ring(0, 0, 1.35F * age, 0.28F * age, 0.09F, 0xFFC585, 1 - age);
                    light.burst(age, 0xFFBB65);
                }
            }
        });
    }

    /** Thin rising sparks leave the feet as the painting sinks. No screen-wide death flash. */
    private void ash(float t) {
        for (int i = 0; i < 13; i++) {
            float u = (t - (i % 5) * 0.08F) / 0.68F;
            if (u <= 0 || u >= 1) continue;
            float x = 0.36F * sin(i * 2.4F + u) + 0.08F * sin(7 * u + i);
            float y = u * (1.3F + i % 4 * 0.24F);
            float fade = sin(3.14159F * u);
            stroke(x, y - 0.26F, x, y, 0, 0.025F, 0x54AEC6, fade * 0.6F);
            flare(x, y, 0.064F * fade, 0xA1F5FF, fade * 0.86F);
        }
    }

    // 337 on T309. Keep the centre thin enough to read her windup.
    private void mist(float t, int color) {
        float fade = sin(3.14159F * t);
        for (int i = 0; i < 7; i++) {
            float drift = (i % 2 == 0 ? t : 1 - t) - 0.5F;
            float x = 1.1F * drift + 0.35F * cos(4 * i);
            float y = i * 0.22F - 0.78F + 0.16F * sin(3 * i + t * 5);
            float bend = 0.18F * cos(i + t * 4);
            stroke(x - 1.3F, y - bend, x, y, 0, 0.34F, color, fade * 0.4F);
            stroke(x, y, x + 1.3F, y + bend, 0.34F, 0, color, fade * 0.4F);
        }
    }

    private void vorpal(float t) {
        float fade = sin(3.14159F * t);
        for (int i = 0; i < 12; i++) {
            float a = i * 0.5236F + t * 1.1F;
            float r = 0.48F + (i % 2 == 0 ? 0.9F : 0.62F) * t;
            float x = r * cos(a), y = r * sin(a);
            stroke(x * 0.34F, y * 0.34F, x, y, 0.15F, 0, 0xFF355D, fade);
            flare(x, y, 0.14F * fade, 0xFFC8BE, fade);
        }
        ring(0, 0, 0.44F + 0.32F * t, 0.44F + 0.32F * t, 0.12F, 0xFF455F, fade);
    }

    static final float BOLT_HEIGHT = 2.16F, FIRE_HEIGHT = 1.7F;

    private void bolt(float t) {
        float fade = sin(3.14159F * t);
        float x = 0, y = 0;
        for (int i = 1; i <= 8; i++) {
            float next = i * 0.065F + 0.17F * sin(i * 2.4F + (int) (t * 6));
            float height = i * BOLT_HEIGHT / 8;
            stroke(x, y, next, height, 0.22F, 0.22F, 0x848DFF, fade * 0.6F);
            stroke(x, y, next, height, 0.06F, 0.05F, 0xF5FAFF, fade);
            if (i % 3 == 0) stroke(x, y, x - 0.48F, y - 0.24F, 0.054F, 0, 0xB7CDFF, fade);
            x = next;
            y = height;
        }
        burst(t, 0xBDDDFF);
    }

    private void fire(float t) {
        float fade = sin(3.14159F * t);
        for (int i = 0; i < 12; i++) {
            float x = 0.72F * sin(i * 2.4F);
            float h = (FIRE_HEIGHT - Math.abs(x)) * (0.76F + 0.24F * sin(8 * t + i * 2)) * fade;
            float dx = 0.17F * cos(i + t * 7);
            stroke(x, 0, x + dx, h, 0.29F, 0, 0xFF3D0C, fade * 0.88F);
            stroke(x, 0, x + dx * 0.8F, h * 0.68F, 0.11F, 0, 0xFFD25A, fade);
            flare(x + dx, h + 0.6F * t, 0.06F, 0xFF9922, fade);
        }
    }

    private void column(float t) {
        float fade = sin(3.14159F * t);
        for (int i = 0; i < 7; i++) {
            float x = 0.6F * sin(i * 2.4F + t);
            float h = fade * (2.1F + i % 4 * 0.7F);
            stroke(x, 0, x * 1.25F, h, 0.19F, 0, 0xFFDD86, 0.8F * fade);
            flare(x, h * ((t + i * 0.14F) % 1), 0.15F, 0xFFF9CD, fade);
        }
        ring(0, 0.14F, 0.75F, 0.13F, 0.08F, 0xFFF9CD, fade);
    }

    // A233 alternates three short rakes before the finishing cut on frame six.
    private void rend(float t) {
        for (int i = 0; i < 3; i++) {
            float u = (t * 12 - i * 2) / 4;
            if (u < 0 || u >= 1) continue;
            float side = i == 1 ? -1 : 1;
            float y = i * 0.52F - 0.52F;
            float x = side * (u * 1.6F - 0.55F);
            float fade = sin(3.14159F * u);
            stroke(x - side, y - 0.33F, x, y, 0, 0.15F, 0xFF427A, fade);
            stroke(x - side, y - 0.33F, x, y, 0, 0.05F, 0xFFF2E5, fade);
        }
        if (t >= 0.5F) cut(2 * t - 1);
    }

    // Only the missing tail of an intact Sword11 + missing Special13 pair is replaced.
    private void shatter(float t) {
        if (t < 6F / 11) cut(t * 11 / 6);
        float u = (t * 11 - 2) / 9;
        if (u <= 0) return;
        float fade = 1 - u * u;
        for (int i = 0; i < 9; i++) {
            float a = i * 0.69813F, r = (0.25F + u) * (1 + 0.16F * cos(4 * i));
            float x = r * cos(a), y = r * sin(a);
            stroke(x, y, x * 1.25F, y * 1.25F, 0.082F, 0, 0xDD96FF, fade);
            stroke(x, y, r * cos(a + 0.48F), r * sin(a + 0.48F), 0.072F, 0, 0xCF81FF, fade);
        }
    }

    // A218: contact and three sound cues on frame 1. The inner Attack6 cell expands and
    // disappears by frame 4 while both attack sheets carry the impact out to frame 6.
    private void backstab(float t) {
        float frame = t * 7;
        float hit = Math.min(1, frame);
        float u = Math.max(0, (frame - 1) / 6);
        float fade = 1 - u;
        float x = 1.32F * (hit - 1) + 0.63F * (1 - fade * fade);
        float tail = x - 1.48F * fade;
        stroke(tail, 0.38F * tail, x, 0.38F * x, 0, 0.22F, 0xFF273F, fade);
        stroke(tail, 0.38F * tail, x, 0.38F * x, 0, 0.07F, 0xFFF6D8, fade);
        if (frame < 1) return;
        float shock = Math.max(0, 1 - (frame - 1) / 3);
        float r = 0.48F + (1 - shock) * 0.58F;
        ring(0, 0, r * 0.72F, r, 0.16F, 0xFF4D65, shock);
        flare(0, 0, 0.72F * shock, 0xFFF0CA, shock);
        for (int i = 0; i < 10; i++) {
            float angle = 2.4F * i;
            float radius = (0.28F + 1.22F * (1 - fade * fade)) * (0.82F + 0.13F * cos(4 * i));
            float dx = radius * cos(angle), dy = radius * sin(angle);
            stroke(dx * u, dy * u, dx, dy, 0.11F * fade, 0, 0xFF3A53, fade);
            flare(dx, dy, 0.09F * fade, 0xFFD8B8, fade);
        }
    }

    private void cut(float t) {
        float head = Math.min(1F, 2.8F * t);
        float tail = Math.max(0, (t - 0.27F) / 0.73F);
        float x = 0, y = 0, w = 0;
        for (int i = 0; i <= 20; i++) {
            float u = i / 20F, a = tail + (head - tail) * u;
            float nx = 2.4F * a - 1.2F, ny = 0.82F * nx + 0.46F * nx * nx;
            float nw = sin(u * 3.14159F) * (1 - t);
            if (i > 0) {
                stroke(x, y, nx, ny, w * 0.35F, nw * 0.35F, 0xFF5A2D, 0.56F);
                stroke(x, y, nx, ny, w * 0.10F, nw * 0.10F, 0xFFF2C4, 1);
            }
            x = nx; y = ny; w = nw;
        }
        if (t > 0.17F) burst((t - 0.17F) / 0.83F, 0xFFAB67);
    }

    // VR spawnSparks: glance sideways and fall under gravity. Keep the centre clear after contact.
    private void deflect(float t, boolean perfect) {
        int color = perfect ? 0xFFD590 : 0x86C8FF;
        float fade = 1 - t;
        flare(0, 0, 0.58F * Math.max(0, 1 - 3 * t), 0xFFF9E0, fade);
        if (perfect) {
            float r = 0.72F * (1 - fade * fade);
            ring(0, 0, r, r, 0.08F, color, fade);
        }
        for (int i = 0; i < (perfect ? 12 : 8); i++) {
            float vx = (i % 2 == 0 ? 1 : -1) * (1.04F + 0.53F * sin(i * 2.4F));
            float vy = 0.92F + 0.76F * cos(i * 1.6F);
            float tail = Math.max(0, t - 0.18F * fade);
            float x = vx * t, y = (vy - 1.3F * t) * t;
            stroke(vx * tail, (vy - 1.3F * tail) * tail, x, y, 0, 0.055F, color, fade);
            flare(x, y, 0.095F * fade, color, fade);
        }
    }

    private void burst(float t, int color) {
        float growth = (float) Math.sqrt(t);
        flare(0, 0, 0.64F * (1 - growth), 0xFFF8D4, 1 - t);
        for (int i = 0; i < 10; i++) {
            float angle = 2.4F * i, r = growth * (0.65F + i % 4 * 0.16F);
            float x = r * cos(angle), y = r * sin(angle);
            stroke(x * growth, y * growth, x, y, 0, 0.046F, color, 1 - t);
        }
    }

    private void spiral(float t, int color, boolean falling) {
        float fade = sin(3.14159F * t);
        for (int i = 0; i < 9; i++) {
            float u = (i / 9F + t) % 1;
            float a = 2.4F * i + t * 3.5F;
            float x = cos(a) * 0.74F, y = (u - 0.5F) * (falling ? -1.65F : 1.65F);
            float strength = fade * sin(3.14159F * u);
            stroke(x + sin(a) * 0.14F, y + (falling ? 0.42F : -0.42F), x, y, 0, 0.08F, color, 0.48F * strength);
            flare(x, y, 0.22F * strength, color, strength);
        }
        ring(0, (t - 0.5F) * (falling ? -1 : 1), 0.8F, 0.14F, 0.05F, color, fade * 0.65F);
    }

    private void bubbles(float t, int rim, int glint) {
        for (int i = 0; i < 8; i++) {
            float u = (t * 1.5F + i / 8F) % 1;
            // Keep the torso open for another animation on the same actor (e.g. T42's sword).
            float x = (i % 2 == 0 ? -1 : 1) * (0.68F + 0.31F * cos(2.4F * i + 3 * u));
            float y = 2.15F * (u - 0.5F);
            float r = (0.079F + i % 3 * 0.048F) * (1 - u * 0.25F);
            float fade = Math.min(1, 2 * sin(3.14159F * t)) * sin(3.14159F * u);
            stroke(x + 0.07F, y - 3.5F * r, x, y - r, 0, 0.13F, glint, 0.42F * fade);
            ring(x, y, r, r, 0.063F, rim, fade);
            flare(x - r * 0.45F, y + r * 0.45F, r, glint, fade);
        }
    }

    private void rays(float t, int color, boolean rain) {
        for (int i = 0; i < 5; i++) {
            float u = t * 2 - i * 0.25F;
            if (u < 0 || u > 1) continue;
            float x = (i % 3 - 1) * 0.33F;
            float y = (rain ? 0.12F : -0.22F) + 1.65F * Math.max(0, 1 - u * 1.6F);
            float fade = sin(3.14159F * u);
            stroke(x + 0.42F, y + 1.1F, x, y, 0, 0.15F, color, 0.60F * fade);
            stroke(x + 0.30F, y + 0.78F, x, y, 0, 0.045F, color, fade);
            if (rain) ring(x, y, 0.09F, 0.09F, 0.065F, color, fade);
            else flare(x, y, 0.18F * fade, 0xA1F0FF, fade);
        }
    }

    private void vortex(float t, int color) {
        float fade = sin(3.14159F * t);
        for (int i = 0; i < 9; i++) {
            float a = 2.4F * i + 5.3F * t;
            float r = (1 - t) * (0.83F + i % 3 * 0.28F);
            float x = r * cos(a), y = r * sin(a);
            stroke(r * 1.4F * cos(a - 0.6F), r * 1.4F * sin(a - 0.6F), x, y, 0, 0.13F, color, 0.8F * fade);
            flare(x, y, 0.10F, color, fade);
        }
        ring(0, 0, 0.36F * fade, 0.36F * fade, 0.13F, color, fade);
    }

    private void flare(float x, float y, float r, int color, float a) {
        stroke(x, y - r, x, y, 0, 0.29F * r, color, a);
        stroke(x, y + r, x, y, 0, 0.29F * r, color, a);
        stroke(x - r * 0.72F, y, x, y, 0, 0.29F * r, color, a);
        stroke(x + r * 0.72F, y, x, y, 0, 0.29F * r, color, a);
    }

    private void ring(float x, float y, float rx, float ry, float w, int color, float a) {
        if (a < 0.02F || rx <= 0 || ry <= 0) return;
        int n = rx > 0.5F ? 32 : 16;
        int hot = Math.round(a * intensity * 255) << 24 | color;
        for (int i = 0; i < n; i++) {
            float u = 6.283185F * i / n, v = 6.283185F * (i + 1) / n;
            for (int side = -1; side <= 1; side += 2) {
                float dx = Math.max(0, rx + side * w), dy = Math.max(0, ry + side * w);
                point(x + rx * cos(u), y + ry * sin(u), hot);
                point(x + rx * cos(v), y + ry * sin(v), hot);
                point(x + dx * cos(v), y + dy * sin(v), color);
                point(x + dx * cos(u), y + dy * sin(u), color);
            }
        }
    }

    /** Two soft shoulders around a narrow highlight, with independent widths at either end. */
    private void stroke(float x, float y, float x1, float y1, float w, float w1, int color, float alpha) {
        float len = (float) Math.hypot(x1 - x, y1 - y);
        if (len < 0.001F || alpha < 0.02F) return;
        float dx = (y1 - y) / len, dy = (x - x1) / len;
        int hot = Math.round(alpha * intensity * 255) << 24 | color;
        for (int side = -1; side <= 1; side += 2) {
            point(x, y, hot);
            point(x1, y1, hot);
            point(x1 + side * dx * w1, y1 + side * dy * w1, color);
            point(x + side * dx * w, y + side * dy * w, color);
        }
    }

    private void point(float x, float y, int color) {
        buffer.addVertex(pose, x, y, 0).setColor(color).setUv(0.5F, 0.5F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0, 1, 0);
    }
}
