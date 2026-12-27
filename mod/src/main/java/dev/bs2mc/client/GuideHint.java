package dev.bs2mc.client;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.net.GuidePayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.common.NeoForge;

/** At 320 logical pixels the vanilla action bar overlaps the hero panel. Only move yard hints. */
final class GuideHint {
    private static Component message;
    private static int expires;

    static void register(IEventBus bus) {
        NeoForge.EVENT_BUS.addListener(GuideHint::receive);
        bus.addListener((RegisterGuiLayersEvent e) -> e.registerAboveAll(
                Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "guide_hint"), GuideHint::draw));
    }

    static void clear() { message = null; }

    private static void receive(ClientChatReceivedEvent.System event) {
        var mc = Minecraft.getInstance();
        Component next = event.getMessage();
        if (!event.isOverlay() || GuidePayload.latest == null || mc.player == null
                || !(next.getContents() instanceof TranslatableContents text)
                || !text.getKey().startsWith("guide.bs2mc.yard.")) return;
        event.setCanceled(true);
        if (!next.equals(message)) mc.getNarrator().saySystemQueued(next);
        message = next;
        expires = mc.player.tickCount + 50;
    }

    private static void draw(GuiGraphicsExtractor g, DeltaTracker delta) {
        var mc = Minecraft.getInstance();
        if (message == null || mc.player == null || GuidePayload.latest == null) return;
        if (mc.player.tickCount >= expires) {
            clear();
            return;
        }
        if (mc.screen != null || mc.options.hideGui) return;
        int mid = g.guiWidth() / 2;
        var lines = mc.font.split(message, Math.min(300, g.guiWidth() - 28));
        int half = lines.stream().mapToInt(mc.font::width).max().orElse(0) / 2 + 7;
        int y = 22;
        g.fill(mid - half, y - 5, mid + half, y + lines.size() * mc.font.lineHeight + 4, 0xC0181719);
        g.fill(mid - half, y - 5, mid - half + 2, y + lines.size() * mc.font.lineHeight + 4, 0xFFE0BB73);
        for (var line : lines) {
            g.centeredText(mc.font, line, mid, y, 0xFFF7EBD5);
            y += mc.font.lineHeight;
        }
    }
}
