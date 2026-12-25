package dev.bs2mc.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.bs2mc.Bs2Mc;
import dev.bs2mc.net.StoryHintPayload;
import dev.bs2mc.net.StoryInputPayload;
import dev.bs2mc.net.StoryPayload;
import dev.bs2mc.net.WorldReadyPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/**
 * The examine key (R - the game's action button: talk to someone, read a sign, open a door, look at a thing), the
 * "[R] examine" hint when the server says something is in front of the player, and the message window opened and
 * closed as the server's messages come.
 */
public final class TalkKey {
    public static final KeyMapping KEY = new KeyMapping("key.bs2mc.talk", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, EvadeKey.CATEGORY);
    private static int seen;
    private static boolean held, ready;

    private TalkKey() {}

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener((RegisterKeyMappingsEvent event) -> event.register(KEY));
        modEventBus.addListener((RegisterGuiLayersEvent event) ->
                event.registerAboveAll(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "examine"), TalkKey::hud));
        NeoForge.EVENT_BUS.addListener(TalkKey::tick);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) -> {
            held = ready = false;
            StoryPayload.latest = null;
            seen = StoryPayload.received = 0;
            StoryHintPayload.shown = false;
        });
    }

    private static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (!ready && mc.player.connection.hasClientLoaded()
                && !(mc.screen instanceof net.minecraft.client.gui.screens.LevelLoadingScreen)) {
            ready = true;
            if (mc.player.connection.hasChannel(WorldReadyPayload.TYPE))
                ClientPacketDistributor.sendToServer(new WorldReadyPayload());
        }
        // a message (or the end of the event) from the server
        if (StoryPayload.received != seen) {
            StoryPayload p = StoryPayload.latest;
            // A prompt can precede the first playable frame. Do not dismiss the loading screen or lose a reader.
            if (p != null && !p.close() && (mc.screen instanceof net.minecraft.client.gui.screens.LevelLoadingScreen
                    || (!p.canAnswer() && mc.screen != null && !(mc.screen instanceof StoryScreen)))) return;
            seen = StoryPayload.received;
            if (p != null && p.close()) {
                if (mc.screen instanceof StoryScreen) mc.setScreen(null);
            } else if (p != null) {
                if (mc.screen instanceof StoryScreen s) s.show(p);
                else if (mc.screen == null || p.canAnswer()) mc.setScreen(new StoryScreen(p));
            }
        }
        // One press opens the portrait, a second press closes it. Ignore key repeat across both transitions.
        while (KEY.consumeClick()) {
            if (mc.screen == null && !held) {
                if (ScreenFx.viewingPortrait()) ScreenFx.cancelTelescope();
                else ClientPacketDistributor.sendToServer(StoryInputPayload.examine());
            }
            held = true;
        }
        if (!KEY.isDown()) held = false;
    }

    private static void hud(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (!StoryHintPayload.shown || mc.screen != null || mc.options.hideGui || mc.player == null) return;
        // small, under the crosshair: a quiet hint, not a sign over the view
        Component line = Component.translatable("hud.bs2mc.examine", KEY.getTranslatedKeyMessage());
        float k = 0.66F;
        int w = mc.font.width(line);
        float cx = g.guiWidth() / 2.0F, cy = g.guiHeight() / 2.0F + 12;
        g.pose().pushMatrix();
        // Keep the cost of the equipped skill legible on the left.
        float x = Math.max(cx - 8, cx - w * k / 2);
        g.pose().translate(x, cy);
        g.pose().scale(k, k);
        g.fill(-3, -2, w + 3, mc.font.lineHeight + 1, 0x70000000);
        g.text(mc.font, line, 0, 0, 0xFFE8DCC0, true);
        g.pose().popMatrix();
    }
}
