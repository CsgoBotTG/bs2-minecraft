package dev.bs2mc.client;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.net.StatesPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;

/**
 * The game's states on the player (poison 54 s, bleeding...), listed in the top left corner of the screen. A GUI layer
 * is one more thing Minecraft draws over the world every frame, after its own HUD.
 */
public final class StatesHud {
    private StatesHud() {}

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener((RegisterGuiLayersEvent event) ->
                event.registerAboveAll(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "states"), StatesHud::render));
    }

    private static void render(GuiGraphicsExtractor g, net.minecraft.client.DeltaTracker delta) {
        var list = StatesPayload.shown;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;
        var font = mc.font;
        int y = 6;
        // the stamina bar (VR: green, red while winded), hidden when full out of a fight
        var st = dev.bs2mc.net.StaminaPayload.shown;
        if (st.show() && !mc.player.isCreative() && !mc.player.isSpectator()) {
            int w = 100, fillW = Math.round(w * Math.clamp(st.stamina(), 0F, 1F));
            g.fill(4, 4, 6 + w, 11, 0x90000000);
            g.fill(5, 5, 5 + fillW, 10, st.winded() ? 0xFFC04030 : 0xFF50C050);
            y = 16;
        }
        hero(g, mc);
        for (StatesPayload.Entry e : list) {
            var line = e.seconds() >= 0
                    ? net.minecraft.network.chat.Component.translatable("hud.bs2mc.state_seconds", e.name(), e.seconds())
                    : net.minecraft.network.chat.Component.literal(e.name());
            int w = font.width(line);
            g.fill(4, y - 2, 10 + w, y + font.lineHeight, 0x90000000);
            g.text(font, line, 7, y, 0xFF000000 | e.color(), true);
            y += font.lineHeight + 4;
        }
    }

    /**
     * The hero (CLAUDE.md 9.7) in the bottom left corner, in Wonderland: level, HP as the game counts it (from the
     * player's health as a share of MHP), souls, EXP to the next level.
     */
    private static void hero(GuiGraphicsExtractor g, Minecraft mc) {
        var h = dev.bs2mc.net.HeroPayload.shown;
        if (h == null || mc.screen != null || mc.player.isSpectator() || mc.level == null
                || mc.level.dimension() != dev.bs2mc.map.MapWorld.WONDERLAND) return;
        var font = mc.font;
        int hp = Math.round(mc.player.getHealth() / Math.max(1, mc.player.getMaxHealth()) * h.mhp());
        int w = Math.clamp((g.guiWidth() - 182) / 2 - 14, 70, 120), x = 6, y = g.guiHeight() - 40;   // (beside the hotbar)
        g.fill(x - 2, y - 2, x + w + 2, y + 34, 0x90000000);
        g.text(font, net.minecraft.network.chat.Component.translatable("hud.bs2mc.hero_level", h.level()), x, y, 0xFFE8D8B0, true);
        // the flasks above the panel: [G] x3
        var fl = net.minecraft.network.chat.Component.translatable("hud.bs2mc.flasks", FlaskKey.KEY.getTranslatedKeyMessage(), h.flasks());
        g.fill(x - 2, y - 14, x + font.width(fl) + 2, y - 3, 0x90000000);
        g.text(font, fl, x, y - 12, h.flasks() > 0 ? 0xFF90E090 : 0xFF909090, true);
        String souls = net.minecraft.network.chat.Component.translatable("hud.bs2mc.hero_souls", h.souls()).getString();
        g.text(font, souls, x + w - font.width(souls), y, 0xFFB8D8F0, true);
        int bar = Math.round(w * Math.clamp(hp / (float) Math.max(1, h.mhp()), 0F, 1F));
        g.fill(x, y + 11, x + w, y + 20, 0xFF301010);
        g.fill(x, y + 11, x + bar, y + 20, 0xFFB02828);
        String hps = hp + " / " + h.mhp();
        g.text(font, hps, x + (w - font.width(hps)) / 2, y + 12, 0xFFFFFFFF, true);
        if (h.mmp() > 0) {                              // MP: a thin blue bar under HP
            int mb = Math.round(w * Math.clamp(h.mp() / (float) h.mmp(), 0F, 1F));
            g.fill(x, y + 22, x + w, y + 25, 0xFF101830);
            g.fill(x, y + 22, x + mb, y + 25, 0xFF3070D0);
        }
        if (h.next() > 0) {
            int ex = Math.round(w * Math.clamp(h.exp() / (float) h.next(), 0F, 1F));
            g.fill(x, y + 28, x + w, y + 31, 0xFF202020);
            g.fill(x, y + 28, x + ex, y + 31, 0xFFD0B040);
        }
    }
}
