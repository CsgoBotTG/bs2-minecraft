package dev.bs2mc.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.bs2mc.map.MapWorld;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Suppress vanilla swap shortcuts in Wonderland without changing bindings or moving inventory stacks. */
final class OffhandSwap {
    private OffhandSwap() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Pre event) -> {
            var mc = Minecraft.getInstance();
            if (inWonderland(mc)) {
                // Drain all queued presses before Minecraft.handleKeybinds sends a swap packet.
                while (mc.options.keySwapOffhand.consumeClick()) {}
            }
        });
        NeoForge.EVENT_BUS.addListener((ScreenEvent.KeyPressed.Pre event) -> {
            var mc = Minecraft.getInstance();
            if (canSwapSlot(mc, event) && mc.options.keySwapOffhand.isActiveAndMatches(InputConstants.getKey(event.getKeyEvent())))
                event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((ScreenEvent.MouseButtonPressed.Pre event) -> {
            var mc = Minecraft.getInstance();
            if (canSwapSlot(mc, event) && mc.options.keySwapOffhand.matchesMouse(event.getMouseButtonEvent()))
                event.setCanceled(true);
        });
    }

    private static boolean inWonderland(Minecraft mc) {
        return mc.player != null && mc.level != null && mc.level.dimension() == MapWorld.WONDERLAND;
    }

    private static boolean canSwapSlot(Minecraft mc, ScreenEvent event) {
        return inWonderland(mc) && event.getScreen() instanceof AbstractContainerScreen<?> screen
                && screen.getHoveredSlot() != null && screen.getMenu().getCarried().isEmpty();
    }
}
