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

    private static int color(MenuPayload.Entry item) {
        return !item.enabled() ? 0xFFA9928B : item.binding() % 4 == 3 ? 0xFFAAD7FF : 0xFFFFE6B9;
    }

    static boolean draw(GuiGraphicsExtractor g, int slot, int x, int y) {
        if (binding(slot) == 0) return false;
        var item = MenuPayload.hotbar.get(slot);
        var font = Minecraft.getInstance().font;
        int color = color(item);
        if (MenuScreen.icon(g, item.icon(), x + 1, y + 1, 16) == 0)
            g.text(font, font.plainSubstrByWidth(item.name(), 14), x + 2, y + 2, color, false);
        if (!item.enabled()) g.fill(x + 1, y + 1, x + 18, y + 18, 0x99000000);
        int digits = font.width(item.right());
        if (digits > 0) {
            float scale = Math.min(1F, 16F / digits);
            var pose = g.pose();
            pose.pushMatrix();
            pose.translate(x + 18, y + 18);
            pose.scale(scale, scale);
            g.fill(-digits - 1, -8, 0, 0, 0xA1101519);
            g.text(font, item.right(), -digits, -8, color, true);
            pose.popMatrix();
        }
        return true;
    }

    /** Place in viewport coordinates after the bar transform, keeping key and cost on long names. */
    static void selectedLabel(GuiGraphicsExtractor g, int slot) {
        if (binding(slot) == 0) return;
        var item = MenuPayload.hotbar.get(slot);
        var font = Minecraft.getInstance().font;
        String key = "[" + MenuSkin.fit(font, keyLabel(FlaskKey.KEY), 42) + "] ";
        String cost = item.binding() % 4 == 3 ? " · " + item.right() + " MP" : "";
        int width = g.guiWidth(), height = g.guiHeight();
        var bar = HudLayout.position(HudLayout.Group.BAR, width, height);
        var hero = HudLayout.position(HudLayout.Group.HEALTH, width, height);
        float scale = bar.width() / 206F;
        int text = Math.min(172, font.width(key + item.name() + cost));
        var box = HudLayout.barLabel(bar, hero, (int) Math.ceil((text + 8) * scale),
                (int) Math.ceil(13 * scale), width, height);
        int room = (int) (box.width() / scale) - 8;
        String name = MenuSkin.fit(font, item.name(), room - font.width(key + cost));
        g.fill(box.x(), box.y(), box.right(), box.bottom(), 0xD611171D);
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(box.x(), box.y());
        pose.scale(scale, scale);
        g.text(font, key, 4, 2, MenuSkin.GOLD, true);
        g.text(font, name + cost, 4 + font.width(key), 2, color(item), true);
        pose.popMatrix();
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

    static HudLayout.Box slots(int width, int height) {
        return new HudLayout.Box(width / 2 - 90, height - 23, 180, 23);
    }

    static void render(GuiGraphicsExtractor g, int chosen, int width, int height, int target, MenuDrag drag) {
        var slots = slots(width, height);
        int left = slots.x(), y = slots.y() + 2;
        var font = Minecraft.getInstance().font;
        boolean moving = drag != null && drag.moving();
        g.fill(left - 2, y - 2, left + 181, y + 21, 0xDE101519);
        for (int i = 0; i < 9; i++) {
            int x = left + 20 * i;
            boolean focus = moving ? target == i && drag.item.binding() > 0 && drag.slot != i : chosen != 0 && binding(i) == chosen;
            if (focus) g.fill(x, y - 2, x + 19, y + 20, MenuSkin.GOLD);
            else g.fill(x, y, x + 19, y + 19, i == target ? MenuSkin.BLUE : 0xFF766B55);
            g.fill(x + 1, y + 1, x + 18, y + 18, focus ? 0xFF354D5B : 0xFF171D23);
            if (!draw(g, i, x, y))
                g.centeredText(font, MenuSkin.fit(font, keyLabel(i), 16), x + 9, y + 5, MenuSkin.DIM);
            if (moving && i == drag.slot) g.fill(x, y, x + 19, y + 19, 0xAF111821);
        }
        int available = left - 12;
        Component primary = moving && drag.slot >= 0
                ? Component.translatable("screen.bs2mc.assigned", keyLabel(drag.slot))
                : Component.translatable(chosen > 0 ? "screen.bs2mc.drag" : "screen.bs2mc.quick_access");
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
        var slots = slots(w, h);
        return slots.contains(x, y) ? (int) (x - slots.x()) / 20 : -1;
    }
}
