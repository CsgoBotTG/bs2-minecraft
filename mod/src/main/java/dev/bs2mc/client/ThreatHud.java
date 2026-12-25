package dev.bs2mc.client;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.combat.TelegraphData;
import dev.bs2mc.entity.Bs2Enemy;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;

/**
 * A blow wound up at you from where you are not looking (docs/design/combat-design.md "Телеграф 2.0"): an arrow at the edge
 * of the screen, toward it, in the telegraph's colour, pulsing faster as the blow comes; white in its last ticks.
 */
public final class ThreatHud {
    static final int TOP = 20;

    static double horizontalHalfAngle(int verticalFov, int width, int height) {
        return Math.toDegrees(Math.atan(Math.tan(Math.toRadians(verticalFov * .5)) * width / Math.max(1, height)));
    }

    record Warning(TelegraphData area, int blows, boolean braced) {}

    /** One slot per attacker, including when several parts of a single attack overlap. */
    static final class Warnings {
        Warning first, second;

        void add(Warning w) {
            if (first == null || w.area.end() < first.area.end()) {
                second = first;
                first = w;
            } else if (second == null || w.area.end() < second.area.end()) {
                second = w;
            }
        }
    }

    private static final double REACH = 24;

    private ThreatHud() {}

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener((RegisterGuiLayersEvent event) ->
                event.registerAboveAll(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "threats"), ThreatHud::render));
    }

    private static void render(GuiGraphicsExtractor g, net.minecraft.client.DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        var me = mc.player;
        if (me == null || mc.level == null || mc.options.hideGui || me.isSpectator()) return;
        boolean reading = mc.screen instanceof StoryScreen story && story.showThreats() && StatesHud.customBar(mc);
        if (mc.screen != null && !reading) return;
        Bs2Enemy nearest = null;
        float pt = delta.getGameTimeDeltaPartialTick(false);
        long now = mc.level.getGameTime();
        Warnings warnings = new Warnings();
        double side = horizontalHalfAngle(mc.options.fov().get(), g.guiWidth(), g.guiHeight());
        for (Bs2Enemy e : mc.level.getEntitiesOfClass(Bs2Enemy.class, me.getBoundingBox().inflate(REACH))) {
            if (!e.isAlive()) continue;
            var t = e.telegraph();
            TelegraphData next = threatens(t, me, now) ? t : null;
            var parts = e.parts();
            for (var part : parts) {
                if ((next == null || part.end() < next.end()) && threatens(part, me, now)) next = part;
            }
            if (next == null) continue;
            int blows = next == t ? e.blowsLeft() : 1;
            if (next != t) {
                long second = Long.MAX_VALUE;
                for (var later : parts) {
                    if (later.end() <= next.end() || !threatens(later, me, now)) continue;
                    if (second != Long.MAX_VALUE && second != later.end()) { blows = 3; break; }
                    second = later.end();
                    blows = 2;
                }
            }
            warnings.add(new Warning(next, blows, e.braced()));
            if (reading) {
                if (warnings.first.area() == next) nearest = e;
            } else arrow(g, mc, next, e, side, now, pt);
        }
        if (reading) {
            if (nearest != null || me.hurtTime > 0) danger(g, mc, nearest, warnings.first, now, pt);
            return;
        }
        if (warnings.first == null) return;
        HudLayout.push(g, HudLayout.Group.WARNING);
        countdown(g, warnings.first, now + pt, 0);
        if (warnings.second != null) countdown(g, warnings.second, now + pt, 7);
        g.pose().popMatrix();
    }

    private static boolean threatens(TelegraphData t, net.minecraft.world.entity.player.Player me, long now) {
        return !t.none() && t.end() >= now && Math.abs(me.getY() - t.y()) <= 3
                && t.covers(me.getX(), me.getZ(), me.getBbWidth() / 2);
    }

    /** Only the first incoming strike and HP during dialogue. Keep both out of the text and portrait. */
    private static void danger(GuiGraphicsExtractor g, Minecraft mc, Bs2Enemy nearest, Warning warning, long now, float pt) {
        var me = mc.player;
        var hero = dev.bs2mc.net.HeroPayload.shown;
        if (hero == null || !me.isAlive()) return;
        float fraction = Math.clamp(me.getHealth() / Math.max(1, me.getMaxHealth()), 0F, 1F);
        g.fill(4, 4, 108, 19, 0xD411171D);
        g.fill(6, 6, 106, 17, 0xFF481E22);
        g.fill(6, 6, 6 + Math.round(100*fraction), 17, 0xFFB32E2E);
        g.centeredText(mc.font, Math.round(hero.mhp()*fraction) + " / " + hero.mhp(), 56, 7, MenuSkin.PAPER);
        var hit = me.getLastDamageSource();
        var source = nearest != null ? nearest : hit == null ? null : hit.getEntity();
        if (source == null || source == me) return;
        double angle = Math.atan2(me.getX() - source.getX(), source.getZ() - me.getZ()) - Math.toRadians(me.getYRot(pt));
        int color = warning == null || warning.area.end() - now <= Telegraph.FLASH_TICKS
                ? 0xFFFFF4DA : 0xFF000000 | warning.area.color();
        chevron(g, 121, 11, angle, 2, color, 255, 1);
    }

    /** A short, outlined meter below the crosshair. Dots are the remaining beats (three or more). */
    private static void countdown(GuiGraphicsExtractor g, Warning warning, double now, int offset) {
        var t = warning.area;
        int blows = offset == 0 ? Math.min(3, warning.blows) : 0;
        double progress = Math.clamp((now - t.start()) / Math.max(1, t.end() - t.start()), 0, 1);
        int color = t.end() - now <= Telegraph.FLASH_TICKS ? 0xFFFFF4DA : 0xFF000000 | t.color();
        meter(g, offset, progress, color, blows, warning.braced);
    }

    static void preview(GuiGraphicsExtractor g) {
        meter(g, 0, .74, 0xFFFFB271, 3, true);
        meter(g, 7, .36, 0xFFE38078, 0, false);
    }

    private static void meter(GuiGraphicsExtractor g, int offset, double progress, int color, int blows, boolean braced) {
        int x = g.guiWidth() / 2, y = g.guiHeight() / 2 + TOP + 7 + offset;
        g.fill(x - 19, y - 1, x + 19, y + 4, 0xEB120C11);
        g.fill(x - 18, y, x + 18, y + 3, 0xFF663941);
        g.fill(x - 18, y, x - 18 + (int) Math.round(36 * progress), y + 3, color);
        for (int i = 0; blows > 1 && i < blows; i++) {
            int cx = x + 6 * i - 3 * (blows - 1);
            g.fill(cx - 2, y - 7, cx + 3, y - 2, 0xEB120C11);
            g.fill(cx - 1, y - 6, cx + 2, y - 3, i == 0 ? color : 0xFFFFE5AB);
        }
        if (braced) {
            g.fill(x - 21, y - 2, x - 19, y + 5, 0xFFFFD165);
            g.fill(x + 19, y - 2, x + 21, y + 5, 0xFFFFD165);
        }
    }

    private static void arrow(GuiGraphicsExtractor g, Minecraft mc, TelegraphData t, Bs2Enemy source,
                              double side, long now, float pt) {
        var me = mc.player;
        // A targeted area may be centred under the player. Point to the attacker.
        double dx = source.getX() - me.getX(), dz = source.getZ() - me.getZ();
        double toward = Math.toDegrees(Math.atan2(-dx, dz));
        double a = net.minecraft.util.Mth.wrapDegrees(toward - me.getYRot(pt));
        if (Math.abs(a) < side && dx * dx + dz * dz > 1) return;
        double left = t.end() - (now + pt), span = Math.max(1, t.end() - t.start());
        if (left < -2) return;
        float progress = (float) Math.clamp(1 - left / span, 0, 1);
        boolean last = left <= Telegraph.FLASH_TICKS;
        float pulse = 0.55F + 0.45F * (float) Math.sin((now + pt) * (0.5 + 1.5 * progress));
        int alpha = Math.round(255 * Math.clamp(0.75F + 0.25F * progress * pulse, 0F, 1F));
        int color = (alpha << 24) | (last ? 0xFFFFFF : t.color() & 0xFFFFFF);
        double r = Math.toRadians(a);
        float cx = g.guiWidth() / 2F, cy = g.guiHeight() / 2F;
        float x = cx + (float) Math.sin(r) * g.guiWidth() * 0.40F, y = cy - (float) Math.cos(r) * g.guiHeight() * (Math.cos(r) < 0 ? 0.28F : 0.40F);   // (behind: above the hotbar)
        // The rotated chevron must fit even at a small GUI size.
        int edge = Math.min(g.guiWidth(), g.guiHeight());
        if (edge < 14) return;
        int s = Math.min(3 + Math.round(progress), (edge - 4) / 10);
        float margin = 5 * s + 2;
        x = Math.clamp(x, margin, g.guiWidth() - margin);
        y = Math.clamp(y, margin, g.guiHeight() - margin);
        chevron(g, x, y, r, s, color, alpha, progress);
    }

    private static void chevron(GuiGraphicsExtractor g, float x, float y, double r, int s, int color, int alpha, float progress) {
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.rotate((float) r);                                                  // the chevron points away from the middle
        int outline = Math.max(alpha, 220) << 24;
        for (int k = 0; k < 6; k++) {                                            // a dark edge, then a "^" of two slanted bars
            g.fill(-k * s / 2 - s - 1, k * s / 2 - 1, -k * s / 2 + 1, k * s / 2 + s + 1, outline);
            g.fill(k * s / 2 - 1, k * s / 2 - 1, k * s / 2 + s + 1, k * s / 2 + s + 1, outline);
        }
        for (int k = 0; k < 6; k++) {
            g.fill(-k * s / 2 - s, k * s / 2, -k * s / 2, k * s / 2 + s, color);
            g.fill(k * s / 2, k * s / 2, k * s / 2 + s, k * s / 2 + s, color);
        }
        int highlight = Math.round(120 + 135 * progress) << 24 | 0xFFF6DE;
        g.fill(-s / 2, 0, s / 2, s, highlight);
        pose.popMatrix();
    }
}
