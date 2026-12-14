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
 * The quick spell (dev.bs2mc.rpg.Skills#quick), as a souls game's attuned spell: Z uses it, X goes to the next one (the
 * skills menu V sets it too). Shown right of the hotbar: its name, MP cost, cool-down; grey when it cannot be used now.
 */
public final class QuickSkillHud {
    public static final KeyMapping CAST = new KeyMapping("key.bs2mc.cast", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, EvadeKey.CATEGORY);
    public static final KeyMapping NEXT = new KeyMapping("key.bs2mc.next_skill", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, EvadeKey.CATEGORY);

    private static String name = "";
    private static int cost, coolTenths;
    private static boolean ok, armed;
    private static boolean castHeld, scrolled;
    private static long changedAt;
    private static double scrollRemainder;

    private QuickSkillHud() {}

    /** From the server (ScreenPayload "quickskill"): cost, cool-down tenths, usable, armed on the weapon; the name. */
    static void set(String n, int c, int cd, boolean usable, boolean on) {
        if (!java.util.Objects.equals(name, n)) changedAt = System.currentTimeMillis();
        name = n; cost = c; coolTenths = cd; ok = usable; armed = on;
    }

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener((RegisterKeyMappingsEvent event) -> { event.register(CAST); event.register(NEXT); });
        modEventBus.addListener((RegisterGuiLayersEvent event) ->
                event.registerAboveAll(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "quick_skill"), QuickSkillHud::render));
        NeoForge.EVENT_BUS.addListener((InputEvent.MouseScrollingEvent e) -> {
            Minecraft mc = Minecraft.getInstance();
            if (!CAST.isDown() || mc.screen != null || mc.player == null || !mc.isWindowActive()) return;
            if (e.getScrollDeltaY() == 0) return;
            e.setCanceled(true);
            if (!castHeld) scrollRemainder = 0;
            castHeld = true;
            scrolled = true;
            scrollRemainder += e.getScrollDeltaY();
            int steps = (int) scrollRemainder;
            if (steps != 0) {
                scrollRemainder -= steps;
                for (int i = 0; i < Math.min(20, Math.abs(steps)); i++)
                    ClientPacketDistributor.sendToServer(new MenuPickPayload("skillnext", steps > 0 ? -1 : 1));
            }
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            Minecraft mc = Minecraft.getInstance();
            boolean active = mc.player != null && mc.screen == null && mc.isWindowActive();
            boolean clicked = false;
            while (CAST.consumeClick()) clicked = true;
            boolean down = active && CAST.isDown();
            if (!active) {
                castHeld = false; scrolled = false; scrollRemainder = 0;
            } else if (clicked && !castHeld) {
                castHeld = true; scrolled = false; scrollRemainder = 0;
            }
            if (!down && castHeld) {
                castHeld = false;
                if (!scrolled) ClientPacketDistributor.sendToServer(new MenuPickPayload("skillcast", 0));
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
        if (castHeld || (changedAt > 0 && System.currentTimeMillis() - changedAt < 1500)) {
            int labelWidth = Math.min(160, font.width(name));
            g.text(font, Component.literal(font.plainSubstrByWidth(name, labelWidth)), g.guiWidth() / 2 - labelWidth / 2,
                    g.guiHeight() / 2 + 25, 0xFFE8DCC8, true);
        }
        g.text(font, Component.literal(keys), x + w - 4 - font.width(keys), y + 13, 0xFF908070, true);
        if (coolTenths > 0) g.fill(x, y + h - 2, x + Math.min(w, coolTenths * w / 60), y + h - 1, 0xFF4060C0);
    }
}
