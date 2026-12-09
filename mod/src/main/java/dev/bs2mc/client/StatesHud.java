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
}
