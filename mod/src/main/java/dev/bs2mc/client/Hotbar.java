package dev.bs2mc.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.bs2mc.net.MenuPayload;
import dev.bs2mc.net.UseItemPayload;
import java.util.function.Predicate;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** The RPG layer shares the Minecraft selection and never moves vanilla stacks. */
final class Hotbar {
    private static boolean held;
    private Hotbar() {}

    static int binding(int slot) {
        return MenuPayload.hotbar.size() == 9 ? MenuPayload.hotbar.get(slot).binding() : 0;
    }

    static void send(int slot, int value) {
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
            var at = HudLayout.position(HudLayout.Group.BAR, g.guiWidth(), g.guiHeight());
            g.centeredText(font, MenuSkin.fit(font, label, 172), g.guiWidth() / 2,
                    at.y() < 17 ? y + 24 : y - 14, color);
        }
        return true;
    }

    static int assigned(int code) {
        if (code > 0) for (int i = 0; i < 9; i++) if (binding(i) == code) return i;
        return -1;
    }

    static String keyLabel(int i) {
        return keyLabel(Minecraft.getInstance().options.keyHotbarSlots[i]);
    }

    static String keyLabel(KeyMapping binding) {
        if (binding.isUnbound()) return "—";
        var key = binding.getKey();
        if (key.getType() == InputConstants.Type.MOUSE) return "M" + (key.getValue() + 1);
        return binding.getTranslatedKeyMessage().getString();
    }

    static void render(GuiGraphicsExtractor g, int chosen, int width, int height, int target, MenuDrag drag) {
        int left = width / 2 - 90, y = height - 21;
        var font = Minecraft.getInstance().font;
        boolean moving = drag != null && drag.moving();
        g.fill(left - 2, y - 2, left + 181, y + 21, 0xDE101519);
        for (int i = 0; i < 9; i++) {
            int x = left + 20 * i;
            boolean focus = moving ? target == i && drag.item.binding() > 0 && drag.slot != i : chosen != 0 && binding(i) == chosen;
            if (focus) g.fill(x, y - 2, x + 19, y + 20, MenuSkin.GOLD);
            else g.fill(x, y, x + 19, y + 19, i == target ? MenuSkin.BLUE : 0xFF766B55);
            g.fill(x + 1, y + 1, x + 18, y + 18, focus ? 0xFF354D5B : 0xFF171D23);
            if (!draw(g, i, x, y, false, false))
                g.centeredText(font, MenuSkin.fit(font, keyLabel(i), 16), x + 9, y + 5, MenuSkin.DIM);
            if (moving && i == drag.slot) g.fill(x, y, x + 19, y + 19, 0xAF111821);
        }
        int available = left - 12;
        Component primary = Component.translatable(moving && drag.slot >= 0 ? "screen.bs2mc.drop_clear"
                : chosen > 0 ? "screen.bs2mc.drag" : "screen.bs2mc.quick_access");
        if (target >= 0) {
            if (moving && drag.item.binding() > 0) {
                int source = assigned(drag.item.binding());
                if (binding(target) == 0 || target == source) primary = Component.translatable("screen.bs2mc.assigned", keyLabel(target));
                else if (source >= 0) primary = Component.translatable("screen.bs2mc.swap_slots", keyLabel(source), keyLabel(target));
                else primary = Component.translatable("screen.bs2mc.replace_slot", MenuPayload.hotbar.get(target).name());
            } else if (binding(target) != 0) primary = Component.literal(MenuPayload.hotbar.get(target).name());
        }
        var secondary = Component.translatable(moving ? "screen.bs2mc.drag_cancel" : "screen.bs2mc.clear_slot");
        hint(g, primary.getString(), left - 8, y, available, true, moving ? MenuSkin.GOLD : MenuSkin.PAPER);
        hint(g, secondary.getString(), left + 187, y, available, false, MenuSkin.PAPER);
    }

    /** At GUI width 320 each side still has room for two short lines. */
    private static void hint(GuiGraphicsExtractor g, String title, int edge, int y, int width, boolean left, int color) {
        var font = Minecraft.getInstance().font;
        String first = title, second = "";
        if (font.width(title) > width) {
            int split = title.indexOf(" · ");
            if (split > 0) second = title.substring(split + 3);
            else {
                int limit = font.plainSubstrByWidth(title, width).length();
                split = title.lastIndexOf(' ', limit);
                if (split < 1) split = limit;
                second = title.substring(split).stripLeading();
            }
            first = MenuSkin.fit(font, title.substring(0, split), width);
            second = MenuSkin.fit(font, second, width);
        }
        int w = Math.max(font.width(first), font.width(second));
        int x = left ? edge - w : edge;
        g.fill(x - 3, y - 1, x + w + 3, y + 20, 0xAD101519);
        g.text(font, first, left ? edge - font.width(first) : edge, y + (second.isEmpty() ? 6 : 1), color, true);
        if (!second.isEmpty()) g.text(font, second, left ? edge - font.width(second) : edge, y + 11, MenuSkin.BLUE, true);
    }

    static boolean bind(MenuPayload menu, int selected, Predicate<KeyMapping> matches) {
        int value = menu.entries().get(selected).binding();
        if (value <= 0) return false;
        for (int i = 0; i < 9; i++) if (matches.test(Minecraft.getInstance().options.keyHotbarSlots[i])) {
            if (binding(i) != value) send(i, value);
            return true;
        }
        return false;
    }

    static int hit(double x, double y, int w, int h) {
        double left = x - (w / 2 - 90);
        return y >= h - 21 && y < h && left >= 0 && left < 180 ? (int) left / 20 : -1;
    }
}
