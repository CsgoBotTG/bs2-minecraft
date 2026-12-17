package dev.bs2mc.client;

import dev.bs2mc.net.MenuPayload;
import dev.bs2mc.net.UseItemPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** The RPG layer shares the Minecraft selection and never moves vanilla stacks. */
final class Hotbar {
    private static boolean held;
    private static int drag;
    private Hotbar() {}

    private static int binding(int slot) {
        return MenuPayload.hotbar.size() == 9 ? MenuPayload.hotbar.get(slot).binding() : 0;
    }

    private static void send(int slot, int value) {
        ClientPacketDistributor.sendToServer(new UseItemPayload(slot, binding(slot), value));
    }

    static void use(Minecraft mc) {
        if (mc.screen != null || !StatesHud.customBar(mc)) return;
        int slot = mc.player.getInventory().getSelectedSlot();
        if (binding(slot) > 0) send(slot, -1);
    }

    static void release(Minecraft mc) {
        if (!mc.options.keyUse.isDown()) held = false;
    }

    static void interact(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        if (!event.isUseItem() || mc.screen != null || !StatesHud.customBar(mc)) return;
        // Keep guard, allies, offhand and world interactions. The explicit use key remains available.
        if (!mc.player.getMainHandItem().isEmpty() || !mc.player.getOffhandItem().isEmpty()
                || dev.bs2mc.net.StoryHintPayload.shown
                || mc.crosshairPickEntity instanceof net.minecraft.world.entity.player.Player
                || binding(mc.player.getInventory().getSelectedSlot()) == 0) return;
        if (mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit
                && mc.level.getBlockState(hit.getBlockPos()).getBlock() instanceof dev.bs2mc.block.BonfireBlock) return;
        event.setCanceled(true);
        event.setSwingHand(false);
        if (!held && event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND) {
            held = true;
            use(mc);
        }
    }

    static boolean draw(GuiGraphicsExtractor g, int slot, int x, int y, boolean selected, boolean world) {
        if (binding(slot) == 0) return false;
        var item = MenuPayload.hotbar.get(slot);
        var mc = Minecraft.getInstance();
        var font = mc.font;
        int color = !item.enabled() ? 0xFFA9928B : item.binding() % 4 == 3 ? 0xFFAAD7FF : 0xFFFFE6B9;
        if (MenuScreen.icon(g, item.icon(), x + 1, y + 1, 16) == 0)
            g.text(font, font.plainSubstrByWidth(item.name(), 14), x + 2, y + 2, color, false);
        if (!item.enabled()) g.fill(x + 1, y + 1, x + 18, y + 18, 0x99000000);
        g.text(font, item.right(), x + 18 - font.width(item.right()), y + 10, color, true);
        if (selected && world) {
            String label = "[" + FlaskKey.KEY.getTranslatedKeyMessage().getString() + "] " + item.name()
                    + (item.binding() % 4 == 3 ? " · " + item.right() + " MP" : "");
            g.centeredText(font, font.plainSubstrByWidth(label, 172), g.guiWidth() / 2, y - 14, color);
        }
        return true;
    }

    static void render(GuiGraphicsExtractor g, MenuPayload menu, int selected, int width, int height) {
        int left = width / 2 - 90, y = height - 21;
        int chosen = entry(menu, selected);
        for (int i = 0; i < 9; i++) {
            int x = left + 20 * i;
            g.fill(x, y, x + 19, y + 19, chosen != 0 && binding(i) == chosen ? 0xFFFFDF97 : 0xFF78634C);
            g.fill(x + 1, y + 1, x + 18, y + 18, 0xFF17131A);
            if (!draw(g, i, x, y, false, false))
                g.centeredText(Minecraft.getInstance().font, Integer.toString(i + 1), x + 9, y + 5, 0xFFAF9676);
        }
    }

    private static int entry(MenuPayload menu, int index) {
        return index >= 0 && index < menu.entries().size() ? menu.entries().get(index).binding() : 0;
    }

    static boolean key(MenuPayload menu, int selected, KeyEvent event) {
        int value = entry(menu, selected);
        if (value == 0) return false;
        for (int i = 0; i < 9; i++) if (Minecraft.getInstance().options.keyHotbarSlots[i].matches(event)) {
            send(i, value);
            return true;
        }
        return false;
    }

    private static int hit(MouseButtonEvent e, int w, int h) {
        double left = e.x() - (w / 2 - 90);
        return e.y() >= h - 21 && left >= 0 && left < 180 ? (int) left / 20 : -1;
    }

    static boolean click(MouseButtonEvent event, int w, int h) {
        int slot = hit(event, w, h);
        drag = 0;
        if (slot < 0) return false;
        if (event.button() == 1) send(slot, 0);
        else if (event.button() == 0) drag = binding(slot);
        return true;
    }

    static boolean drop(MenuPayload menu, int selected, MouseButtonEvent event, int w, int h) {
        int slot = hit(event, w, h);
        int value = drag > 0 ? drag : entry(menu, selected);
        drag = 0;
        if (event.button() != 0 || slot < 0 || value == 0) return false;
        send(slot, value);
        return true;
    }
}
