package dev.bs2mc.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.bs2mc.Bs2Mc;
import dev.bs2mc.net.MenuPickPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/**
 * The quick spell (dev.bs2mc.rpg.Skills#quick), as a souls game's attuned spell: tap Z to use it, X goes to the next one (the
 * skills menu V sets it too). Shown right of the hotbar: its name, MP cost, cool-down; grey when it cannot be used now.
 */
public final class QuickSkillHud {
    public static final KeyMapping CAST = new KeyMapping("key.bs2mc.cast", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, EvadeKey.CATEGORY);
    public static final KeyMapping NEXT = new KeyMapping("key.bs2mc.next_skill", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, EvadeKey.CATEGORY);

    private static String name = "";
    private static int cost, coolTenths;
    private static boolean ok, armed;
    private static final SkillGesture gesture = new SkillGesture();
    private static long changedAt;

    private QuickSkillHud() {}

    /** From the server (ScreenPayload "quickskill"): cost, cool-down tenths, usable, armed on the weapon; the name. */
    static void set(String n, int c, int cd, boolean usable, boolean on) {
        if (!java.util.Objects.equals(name, n)) changedAt = System.currentTimeMillis();
        name = n; cost = c; coolTenths = cd; ok = usable; armed = on;
    }

    private static boolean active(Minecraft mc) {
        return mc.player != null && mc.player.isAlive() && !mc.player.isSpectator()
                && mc.screen == null && mc.isWindowActive();
    }

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener((RegisterKeyMappingsEvent event) -> { event.register(CAST); event.register(NEXT); });
        modEventBus.addListener((RegisterGuiLayersEvent event) ->
                event.registerAboveAll(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "quick_skill"), QuickSkillHud::render));
        NeoForge.EVENT_BUS.addListener((InputEvent.MouseScrollingEvent e) -> {
            Minecraft mc = Minecraft.getInstance();
            if (!CAST.isDown() || !active(mc)) return;
            if (e.getScrollDeltaY() == 0) return;
            e.setCanceled(true);
            int step = gesture.scroll(e.getScrollDeltaY(), net.minecraft.util.Util.getMillis());
            if (step != 0) ClientPacketDistributor.sendToServer(new MenuPickPayload("skillnext", step));
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            Minecraft mc = Minecraft.getInstance();
            boolean active = active(mc);
            boolean clicked = false;
            while (CAST.consumeClick()) clicked = true;
            long now = net.minecraft.util.Util.getMillis();
            if (!active) {
                gesture.cancel();
            } else {
                if (clicked) gesture.press(now);
                if (!CAST.isDown() && gesture.release(now))
                    ClientPacketDistributor.sendToServer(new MenuPickPayload("skillcast", 0));
            }
            while (NEXT.consumeClick())
                if (active) ClientPacketDistributor.sendToServer(new MenuPickPayload("skillnext", mc.hasShiftDown() ? -1 : 1));
        });
    }

    private static void render(GuiGraphicsExtractor g, net.minecraft.client.DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (name.isEmpty() || mc.screen != null || mc.player == null || mc.player.isSpectator() || mc.options.hideGui || mc.level == null
                || mc.level.dimension() != dev.bs2mc.map.MapWorld.WONDERLAND) return;
        var font = mc.font;
        int w = 104, h = 24;
        int x = g.guiWidth() - w - 5, y = g.guiHeight() - h - 5 - StatesHud.lift(g.guiWidth());
        g.fill(x, y, x + w, y + h, 0xD7100D14);
        g.fill(x, y, x + w, y + 1, armed ? 0xFFE0B040 : 0xFF96774E);
        g.fill(x, y + h - 1, x + w, y + h, 0xFF3A0808);
        int color = ok ? (armed ? 0xFFF0D070 : 0xFFE8DCC8) : 0xFF807870;
        g.text(font, Component.literal(font.plainSubstrByWidth(name, w - 8)), x + 4, y + 3, color, true);
        String info = (cost > 0 ? cost + " MP" : "")
                + (coolTenths > 0 ? (cost > 0 ? "  " : "") + String.format("%.1fs", coolTenths / 10.0) : "");
        String keys = "[" + CAST.getTranslatedKeyMessage().getString() + "] [" + NEXT.getTranslatedKeyMessage().getString() + "]";
        g.text(font, Component.literal(info), x + 4, y + 13, ok ? 0xFF7090E0 : 0xFF706870, true);
        if (gesture.held() || (changedAt > 0 && System.currentTimeMillis() - changedAt < 1500)) {
            int labelWidth = Math.min(160, font.width(name));
            g.text(font, Component.literal(font.plainSubstrByWidth(name, labelWidth)), g.guiWidth() / 2 - labelWidth / 2,
                    g.guiHeight() / 2 + 25, 0xFFE8DCC8, true);
        }
        g.text(font, Component.literal(keys), x + w - 4 - font.width(keys), y + 13, 0xFF908070, true);
        if (coolTenths > 0) g.fill(x, y + h - 2, x + Math.min(w, coolTenths * w / 60), y + h - 1, 0xFF4060C0);
    }
}
