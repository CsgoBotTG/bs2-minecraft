package dev.bs2mc.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/** Keep the old key mapping so player preferences survive the switch to a shared hotbar. */
public final class FlaskKey {
    public static final KeyMapping KEY = new KeyMapping("key.bs2mc.flask", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, EvadeKey.CATEGORY);

    private FlaskKey() {}

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener((RegisterKeyMappingsEvent event) -> event.register(KEY));
        NeoForge.EVENT_BUS.addListener(Hotbar::interact);
        OffhandSwap.register();
        NeoForge.EVENT_BUS.addListener(HeldItemView::render);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) -> {
            dev.bs2mc.net.MenuPayload.clearHotbar();
            dev.bs2mc.net.HeroPayload.shown = null;
            dev.bs2mc.net.HeroProfilePayload.shown = null;
            dev.bs2mc.net.StatesPayload.shown = java.util.List.of();
            dev.bs2mc.net.StaminaPayload.shown = new dev.bs2mc.net.StaminaPayload(1, false, false);
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            Minecraft mc = Minecraft.getInstance();
            Hotbar.release(mc);
            while (KEY.consumeClick()) Hotbar.use(mc);
        });
    }
}
