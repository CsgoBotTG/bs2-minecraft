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
    /** How far off the view's middle a threat must be to get an arrow (degrees): what is ahead is seen on the floor. */
    private static final double SIDE = 50;
    private static final double REACH = 24;

    private ThreatHud() {}

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener((RegisterGuiLayersEvent event) ->
                event.registerAboveAll(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "threats"), ThreatHud::render));
    }

    private static void render(GuiGraphicsExtractor g, net.minecraft.client.DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        var me = mc.player;
        if (me == null || mc.level == null || mc.options.hideGui || mc.screen != null || me.isSpectator()) return;
        float pt = delta.getGameTimeDeltaPartialTick(false);
        long now = mc.level.getGameTime();
        TelegraphData next = null;
        int blows = 0;
        boolean braced = false;
        for (Bs2Enemy e : mc.level.getEntitiesOfClass(Bs2Enemy.class, me.getBoundingBox().inflate(REACH))) {
            if (!e.isAlive()) continue;
            arrow(g, mc, e.telegraph(), now, pt);
            var t = e.telegraph();
            if (threatens(t, me, now) && (next == null || t.end() < next.end())) {
                next = t;
                blows = e.blowsLeft();
                braced = e.braced();
            }
            for (var part : e.parts()) {
                arrow(g, mc, part, now, pt);
                if (!threatens(part, me, now) || (next != null && part.end() >= next.end())) continue;
                next = part;
                blows = 1;
                braced = e.braced();
                // Crossing bands at the same tick are one warning, not a series.
                long second = Long.MAX_VALUE;
                for (var later : e.parts()) {
                    if (later.end() <= part.end() || !threatens(later, me, now)) continue;
                    if (second != Long.MAX_VALUE && second != later.end()) { blows = 3; break; }
                    second = later.end();
                    blows = 2;
                }
            }
        }
        if (next != null) countdown(g, next, now + pt, blows, braced);
    }

    private static boolean threatens(TelegraphData t, net.minecraft.world.entity.player.Player me, long now) {
        return !t.none() && t.end() >= now && Math.abs(me.getY() - t.y()) <= 3
                && t.covers(me.getX(), me.getZ(), me.getBbWidth() / 2);
    }

    /** A short, outlined meter below the crosshair. Dots are the remaining beats (three or more). */
    private static void countdown(GuiGraphicsExtractor g, TelegraphData t, double now, int blows, boolean braced) {
        int x = g.guiWidth() / 2, y = g.guiHeight() / 2 + 19;
        double progress = Math.clamp((now - t.start()) / Math.max(1, t.end() - t.start()), 0, 1);
        int color = t.end() - now <= Telegraph.FLASH_TICKS ? 0xFFFFF4DA : 0xFF000000 | t.color();
        g.fill(x - 19, y - 1, x + 19, y + 4, 0xEB120C11);
        g.fill(x - 18, y, x + 18, y + 3, 0xFF663941);
        g.fill(x - 18, y, x - 18 + (int) Math.round(36 * progress), y + 3, color);
        for (int i = 0; i < blows; i++) {
            int cx = x + 6 * i - 3 * (blows - 1);
            g.fill(cx - 2, y - 7, cx + 3, y - 2, 0xEB120C11);
            g.fill(cx - 1, y - 6, cx + 2, y - 3, i == 0 ? color : 0xFFFFE5AB);
        }
        if (braced) {
            g.fill(x - 21, y - 2, x - 19, y + 5, 0xFFFFD165);
            g.fill(x + 19, y - 2, x + 21, y + 5, 0xFFFFD165);
        }
    }

    private static void arrow(GuiGraphicsExtractor g, Minecraft mc, TelegraphData t, long now, float pt) {
        if (t == null || !threatens(t, mc.player, now)) return;
        var me = mc.player;
        double dx = t.x() - me.getX(), dz = t.z() - me.getZ();
        double reach = t.radius() + t.width() + 1.5;
        if (dx * dx + dz * dz > reach * reach) return;                          // not a blow that reaches you
        // where its middle is, against where you look (0: ahead, + to the right)
        double toward = Math.toDegrees(Math.atan2(-dx, dz));
        double a = net.minecraft.util.Mth.wrapDegrees(toward - me.getYRot(pt));
        if (Math.abs(a) < SIDE && dx * dx + dz * dz > 1) return;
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
