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
 * A blow wound up at you from where you are not looking (docs/combat-design.md "Телеграф 2.0"): an arrow at the edge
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
        for (Bs2Enemy e : mc.level.getEntitiesOfClass(Bs2Enemy.class, me.getBoundingBox().inflate(REACH))) {
            if (!e.isAlive()) continue;
            arrow(g, mc, e.telegraph(), now, pt);
            for (TelegraphData t : e.parts()) arrow(g, mc, t, now, pt);
        }
    }

    private static void arrow(GuiGraphicsExtractor g, Minecraft mc, TelegraphData t, long now, float pt) {
        if (t == null || t.none()) return;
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
        int alpha = Math.round(255 * Math.clamp(0.35F + 0.65F * progress * pulse, 0F, 1F));
        int color = (alpha << 24) | (last ? 0xFFFFFF : t.color() & 0xFFFFFF);
        double r = Math.toRadians(a);
        float cx = g.guiWidth() / 2F, cy = g.guiHeight() / 2F;
        float x = cx + (float) Math.sin(r) * g.guiWidth() * 0.40F, y = cy - (float) Math.cos(r) * g.guiHeight() * (Math.cos(r) < 0 ? 0.28F : 0.40F);   // (behind: above the hotbar)
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.rotate((float) r);                                                  // the chevron points away from the middle
        int s = 4 + Math.round(4 * progress);
        for (int k = 0; k < 6; k++) {                                            // a dark edge, then a "^" of two slanted bars
            g.fill(-k * s / 2 - s - 1, k * s / 2 - 1, -k * s / 2 + 1, k * s / 2 + s + 1, (alpha / 2) << 24);
            g.fill(k * s / 2 - 1, k * s / 2 - 1, k * s / 2 + s + 1, k * s / 2 + s + 1, (alpha / 2) << 24);
        }
        for (int k = 0; k < 6; k++) {
            g.fill(-k * s / 2 - s, k * s / 2, -k * s / 2, k * s / 2 + s, color);
            g.fill(k * s / 2, k * s / 2, k * s / 2 + s, k * s / 2 + s, color);
        }
        pose.popMatrix();
    }
}
