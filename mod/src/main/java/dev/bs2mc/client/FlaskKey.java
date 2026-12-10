package dev.bs2mc.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.bs2mc.net.UseItemPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/** The flask key (G): a sip of the herbal flask (50% HP, refilled at bonfires) - the hero's only healing in a fight. */
public final class FlaskKey {
    public static final KeyMapping KEY = new KeyMapping("key.bs2mc.flask", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, EvadeKey.CATEGORY);

    private FlaskKey() {}

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener((RegisterKeyMappingsEvent event) -> event.register(KEY));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            Minecraft mc = Minecraft.getInstance();
            while (KEY.consumeClick())
                if (mc.player != null && mc.screen == null) ClientPacketDistributor.sendToServer(new UseItemPayload(1));
        });
    }
}
