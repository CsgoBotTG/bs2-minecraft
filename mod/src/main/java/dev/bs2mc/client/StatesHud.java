package dev.bs2mc.client;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.item.KnightSwordItem;
import dev.bs2mc.net.MenuPayload;
import dev.bs2mc.net.StatesPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.TutorialToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.event.ToastAddEvent;

/**
 * The game's states on the player (poison 54 s, bleeding...), listed in the top left corner of the screen. A GUI layer
 * is one more thing Minecraft draws over the world every frame, after its own HUD.
 */
public final class StatesHud {
    private StatesHud() {}

    private static final int PANEL_TOP_FROM_BOTTOM = 40;
    private static final int LABEL_OFFSET = 14;

    public static void register(IEventBus modEventBus) {
        NeoForge.EVENT_BUS.addListener(StatesHud::chat);
        NeoForge.EVENT_BUS.addListener(StatesHud::replaceVanilla);
        // Keep Minecraft's movement lesson out of the story. Never change the tutorial setting.
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.Clone event) -> {
            // The first movement hint can already be visible in the overworld before transfer.
            if (event.getNewPlayer().level().dimension() != dev.bs2mc.map.MapWorld.WONDERLAND) return;
            var hint = Minecraft.getInstance().getToastManager().getToast(TutorialToast.class, Toast.NO_TOKEN);
            if (hint != null) hint.hide();
        });
        NeoForge.EVENT_BUS.addListener((ToastAddEvent event) -> {
            if (!(event.getToast() instanceof TutorialToast)) return;
            var mc = Minecraft.getInstance();
            if (mc.level != null && mc.level.dimension() == dev.bs2mc.map.MapWorld.WONDERLAND)
                event.setCanceled(true);
        });
        modEventBus.addListener((RegisterGuiLayersEvent event) ->
                event.registerAboveAll(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "states"), StatesHud::render));
    }

    private static boolean showHero(Minecraft mc) {
        return mc.screen == null && mc.player != null && !mc.player.isSpectator() && mc.level != null
                && mc.level.dimension() == dev.bs2mc.map.MapWorld.WONDERLAND;
    }

    static boolean customBar(Minecraft mc) {
        return mc.player != null && !mc.player.isCreative() && !mc.player.isSpectator()
                && mc.level != null && mc.level.dimension() == dev.bs2mc.map.MapWorld.WONDERLAND
                && dev.bs2mc.net.HeroPayload.shown != null;
    }

    private static void replaceVanilla(RenderGuiLayerEvent.Pre event) {
        var mc = Minecraft.getInstance();
        if (!customBar(mc)) return;
        Identifier name = event.getName();
        if (mc.screen instanceof StoryScreen && name.equals(VanillaGuiLayers.CROSSHAIR)) event.setCanceled(true);
        // The guard item always calls itself a knight's sword, even for an unarmed hero.
        if (name.equals(VanillaGuiLayers.SELECTED_ITEM_NAME) && MenuPayload.weaponIcon >= 0
                && mc.player.getMainHandItem().getItem() instanceof KnightSwordItem) event.setCanceled(true);
        if (name.equals(VanillaGuiLayers.HOTBAR) || name.equals(VanillaGuiLayers.PLAYER_HEALTH)
                || name.equals(VanillaGuiLayers.ARMOR_LEVEL) || name.equals(VanillaGuiLayers.FOOD_LEVEL)
                || name.equals(VanillaGuiLayers.EXPERIENCE_LEVEL)
                || name.equals(VanillaGuiLayers.CONTEXTUAL_INFO_BAR_BACKGROUND)
                || name.equals(VanillaGuiLayers.CONTEXTUAL_INFO_BAR)) event.setCanceled(true);
    }

    // At a high GUI scale move both text panels above the item row.
    static int lift(int width) { return width < 448 ? 26 : 0; }

    /** Keep the actual nine inventory positions. Offhand equipment gets a separate, smaller frame. */
    static void hotbar(GuiGraphicsExtractor g, Minecraft mc) {
        var inv = mc.player.getInventory();
        int left = g.guiWidth() / 2 - 90, y = g.guiHeight() - 23;
        g.fill(left - 2, y - 2, left + 182, y + 22, 0xDE0B090E);
        for (int i = 0; i < 9; i++) {
            int x = left + i * 20;
            var stack = inv.getItem(i);
            boolean selected = i == inv.getSelectedSlot();
            int weapon = stack.getItem() instanceof KnightSwordItem ? MenuPayload.weaponIcon : -1;
            boolean empty = stack.isEmpty() || weapon == 0;
            int edge = selected ? 0xFFDEC38B : (empty ? 0xFF453A35 : 0xFF816B52);
            g.fill(x, y, x + 19, y + 19, edge);
            g.fill(x + 1, y + 1, x + 18, y + 18, selected ? 0xFF482428 : 0xFF17131A);
            if (selected) {
                g.fill(x + 4, y - 2, x + 15, y, 0xFF8A3036);
                g.fill(x + 8, y - 3, x + 11, y, 0xFFFFECC2);
                int ready = Math.round(mc.player.getAttackStrengthScale(0) * 17);
                if (ready < 17) {
                    g.fill(x + 1, y + 18, x + 18, y + 19, 0xFF46202A);
                    g.fill(x + 1, y + 18, x + 1 + ready, y + 19, 0xFFF1B765);
                }
            }
            if (Hotbar.draw(g, i, x, y, selected, mc.screen == null)) {
                if (!empty && MenuScreen.icon(g, weapon, x, y, 8) == 0) {
                    g.pose().pushMatrix();
                    g.pose().translate(x, y);
                    g.pose().scale(0.5F, 0.5F);
                    g.item(stack, 0, 0, i + 1);
                    g.pose().popMatrix();
                }
            } else if (!empty) {
                if (MenuScreen.icon(g, weapon, x + 2, y + 2, 16) == 0) g.item(stack, x + 2, y + 2, i + 1);
                g.itemDecorations(mc.font, stack, x + 2, y + 2);
            } else {
                String label = mc.options.keyHotbarSlots[i].getTranslatedKeyMessage().getString();
                if (mc.font.width(label) <= 15)
                    g.text(mc.font, label, x + (20 - mc.font.width(label)) / 2, y + 6,
                            selected ? 0xFFEACD96 : 0xFF806F62, false);
            }
        }
        var off = mc.player.getOffhandItem();
        if (!off.isEmpty() || MenuPayload.offhandIcon > 0) {
            int x = left + 185;
            g.fill(x, y, x + 19, y + 19, 0xFF80694B);
            g.fill(x + 1, y + 1, x + 18, y + 18, 0xFF17131A);
            if (off.isEmpty()) MenuScreen.icon(g, MenuPayload.offhandIcon, x + 2, y + 2, 16);
            else {
                g.item(off, x + 2, y + 2);
                g.itemDecorations(mc.font, off, x + 2, y + 2);
            }
        }
    }

    private static void chat(CustomizeGuiOverlayEvent.Chat event) {
        Minecraft mc = Minecraft.getInstance();
        if (!showHero(mc) || mc.options.hideGui || dev.bs2mc.net.HeroPayload.shown == null) return;
        // Gui.extractChat divides the event offset by chat scale before translating the background chat.
        double scale = mc.gui.getChat().getScale();
        event.setPosY(chatY(event.getGuiGraphics().guiHeight(), event.getPosY(), scale)
                - (int) Math.ceil(lift(event.getGuiGraphics().guiWidth()) * scale));
    }

    static int chatY(int height, int current, double scale) {
        int vanilla = height - 40;
        int gap = PANEL_TOP_FROM_BOTTOM + LABEL_OFFSET + 4 - 40;
        return Math.min(current, vanilla - (int) Math.ceil(gap * scale));
    }

    private static void render(GuiGraphicsExtractor g, net.minecraft.client.DeltaTracker delta) {
        if (ScreenFx.viewingTelescope()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.screen instanceof StoryScreen || mc.screen instanceof ScaledMenu || mc.screen instanceof HudLayout) return;
        HudLayout.push(g, HudLayout.Group.STATUS);
        status(g, mc, false);
        g.pose().popMatrix();
        if (mc.screen == null && customBar(mc)) {
            HudLayout.push(g, HudLayout.Group.BAR);
            hotbar(g, mc);
            g.pose().popMatrix();
        }
        if (showHero(mc)) {
            HudLayout.push(g, HudLayout.Group.HEALTH);
            hero(g, mc);
            g.pose().popMatrix();
        }
    }

    private static Component statusText(StatesPayload.Entry e) {
        return e.seconds() >= 0 ? Component.translatable("hud.bs2mc.state_seconds", e.name(), e.seconds())
                : Component.literal(e.name());
    }

    /** At the lower or right edge, make room for the whole stack, including newly applied states. */
    static HudLayout.Box statusBox() {
        var list = StatesPayload.shown;
        if (list.isEmpty()) return new HudLayout.Box(4, 4, 102, 24);
        var font = Minecraft.getInstance().font;
        int width = 102;
        for (var entry : list) width = Math.max(width, font.width(statusText(entry)) + 6);
        return new HudLayout.Box(4, 4, width, 11 + list.size()*(font.lineHeight+4));
    }

    static void status(GuiGraphicsExtractor g, Minecraft mc, boolean preview) {
        var list = StatesPayload.shown;
        var font = mc.font;
        int y = 6;
        // the stamina bar (VR: green, red while winded), hidden when full out of a fight
        var st = dev.bs2mc.net.StaminaPayload.shown;
        if (preview || st.show() && !mc.player.isCreative() && !mc.player.isSpectator()) {
            int w = 100, fillW = Math.round(w * Math.clamp(st.stamina(), 0F, 1F));
            g.fill(4, 4, 6 + w, 11, 0x90000000);
            g.fill(5, 5, 5 + fillW, 10, st.winded() ? 0xFFC04030 : 0xFF50C050);
            y = 16;
        }

        if (preview && list.isEmpty()) {
            g.text(font, net.minecraft.network.chat.Component.translatable("hud.bs2mc.layout.2"), 6, y, MenuSkin.PAPER, true);
            return;
        }
        for (StatesPayload.Entry e : list) {
            var line = statusText(e);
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
    static void hero(GuiGraphicsExtractor g, Minecraft mc) {
        var h = dev.bs2mc.net.HeroPayload.shown;
        if (h == null || mc.player == null) return;
        var font = mc.font;
        int hp = Math.round(mc.player.getHealth() / Math.max(1, mc.player.getMaxHealth()) * h.mhp());
        int w = 120, x = 6, y = g.guiHeight() - PANEL_TOP_FROM_BOTTOM - lift(g.guiWidth());
        g.fill(x - 2, y - 2, x + w + 2, y + 34, 0xD7100D14);
        g.fill(x - 2, y - 3, x + w + 2, y - 2, 0xFF96774E);
        g.text(font, net.minecraft.network.chat.Component.translatable("hud.bs2mc.hero_level", h.level()), x, y, 0xFFE8D8B0, true);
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
