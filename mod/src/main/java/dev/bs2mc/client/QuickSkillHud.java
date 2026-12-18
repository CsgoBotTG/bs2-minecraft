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

/** Local wheel preview. Commit one ID on release, never cast a neighbour from a newer loadout. */
public final class QuickSkillHud {
    public static final KeyMapping CAST = new KeyMapping("key.bs2mc.cast", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, EvadeKey.CATEGORY);
    private static final KeyMapping LAYOUT = new KeyMapping("key.bs2mc.layout", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F8, EvadeKey.CATEGORY);
    public static final KeyMapping NEXT = new KeyMapping("key.bs2mc.next_skill", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, EvadeKey.CATEGORY);

    private static final int PAPER = 0xffe6dac5, GOLD = 0xffedc774, DIM = 0xff938981;
    private static final int PER_PAGE = 8;
    private record Art(int id, String name, int icon, int mp, int cd, int flags) {
        boolean ready() { return (flags & 1) != 0; }
        boolean armed() { return (flags & 2) != 0; }
        String info() {
            if (armed()) return Component.translatable("screen.bs2mc.skills_blade").getString();
            if (cd > 0) return String.format("%.1fs", cd / 10.0);
            return mp + " MP";
        }
    }

    private static final SkillGesture gesture = new SkillGesture();
    private static java.util.List<Art> arts = java.util.List.of();
    private static int revision, active, preview;
    private static long changedAt;
    private static boolean canceled;

    private QuickSkillHud() {}

    static void set(dev.bs2mc.net.ScreenPayload packet) {
        int version = packet.arg(0);
        if (revision != version) cancelSelection();
        revision = version;
        String[] names = packet.name().split("\n", -1);
        var next = new java.util.ArrayList<Art>();
        int selected = 0;
        for (int k = 2; k + 4 < packet.args().size() && next.size() < names.length; k += 5) {
            if (packet.arg(k) == packet.arg(1)) selected = next.size();
            next.add(new Art(packet.arg(k), names[next.size()], packet.arg(k+1), packet.arg(k+2), packet.arg(k+3), packet.arg(k+4)));
        }
        arts = java.util.List.copyOf(next);
        active = selected;
        if (!gesture.held() || preview >= arts.size()) preview = active;
    }

    static boolean edit(dev.bs2mc.net.MenuPayload menu, int index, int direction) {
        if (!menu.window().equals("skills") || !menu.footer().startsWith("↕ ") || index < 2) return false;
        String prefix = direction == 0 ? "" : direction < 0 ? "up:" : "down:";
        ClientPacketDistributor.sendToServer(new MenuPickPayload(prefix + menu.kind(), index));
        return true;
    }

    static boolean cancelSelection() {
        boolean held = gesture.held();
        gesture.cancel();
        preview = active;
        canceled = CAST.isDown();
        return held;
    }

    private static boolean active(Minecraft mc) {
        return mc.player != null && mc.player.isAlive() && !mc.player.isSpectator()
                && mc.level != null && mc.level.dimension() == dev.bs2mc.map.MapWorld.WONDERLAND
                && mc.screen == null && mc.isWindowActive();
    }

    private static void send(boolean cast) {
        if (arts.isEmpty()) return;
        active = preview;
        changedAt = net.minecraft.util.Util.getMillis();
        ClientPacketDistributor.sendToServer(new MenuPickPayload((cast ? "artcast#" : "artpick#") + revision, arts.get(active).id));
    }

    public static void scroll(double delta) {
        if (arts.isEmpty() || canceled) return;
        int step = gesture.scroll(delta, net.minecraft.util.Util.getMillis());
        preview = Math.floorMod(preview + step, arts.size());
    }

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener((RegisterKeyMappingsEvent event) -> { event.register(CAST); event.register(NEXT); event.register(LAYOUT); });
        modEventBus.addListener((RegisterGuiLayersEvent event) ->
                event.registerAboveAll(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "quick_skill"), QuickSkillHud::render));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) -> {
            cancelSelection();
            active = preview = revision = 0;
            arts = java.util.List.of();
            changedAt = 0;
        });
        NeoForge.EVENT_BUS.addListener((InputEvent.MouseScrollingEvent e) -> {
            Minecraft mc = Minecraft.getInstance();
            if (!CAST.isDown() || !active(mc) || e.getScrollDeltaY() == 0) return;
            e.setCanceled(true);
            scroll(e.getScrollDeltaY());
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            Minecraft mc = Minecraft.getInstance();
            while (LAYOUT.consumeClick()) if (active(mc)) mc.setScreen(new HudLayout());
            boolean eligible = active(mc) && !arts.isEmpty();
            boolean clicked = false;
            while (CAST.consumeClick()) clicked = true;
            long now = net.minecraft.util.Util.getMillis();
            // Consume a keyboard step before release, including Z + X in a single tick.
            if (eligible && !canceled && (clicked || CAST.isDown())) gesture.press(now);
            while (NEXT.consumeClick()) if (eligible && !canceled) {
                int step = mc.hasShiftDown() ? -1 : 1;
                if (gesture.held()) scroll(-step);
                else if (arts.size() > 1) {
                    preview = Math.floorMod(active + step, arts.size());
                    send(false);
                }
            }
            if (!eligible) cancelSelection();
            else if (!canceled) {
                if (!CAST.isDown() && gesture.held()) {
                    if (gesture.release(now)) send(true);
                    else if (active != preview) send(false);
                }
            }
            if (!CAST.isDown()) canceled = false;
        });
    }

    private static void icon(GuiGraphicsExtractor g, int x, int y, Art art, int size, boolean selected) {
        int r = size / 2;
        int edge = selected || art.armed() ? GOLD : 0xff766047;
        g.fill(x-r-2, y-r-2, x+r+2, y+r+2, edge);
        g.fill(x-r-1, y-r-1, x+r+1, y+r+1, 0xff181319);
        var texture = BattlerTextures.system("IconSet");
        var dim = BattlerTextures.size(texture);
        int cols = dim[0] / 24;
        if (art.icon > 0 && cols > 0 && art.icon < cols * (dim[1] / 24)) {
            g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, texture, x-r, y-r,
                    (art.icon % cols) * 24, (art.icon / cols) * 24, size, size, 24, 24, dim[0], dim[1]);
        } else {
            g.centeredText(Minecraft.getInstance().font, CAST.getTranslatedKeyMessage(), x, y-4, PAPER);
        }
        if (!art.ready()) g.fill(x-r, y-r, x+r, y+r, 0x9f100f14);
        if (selected) g.fill(x-r-2, y+r+2, x+r+2, y+r+4, GOLD);
    }

    private static void wheel(GuiGraphicsExtractor g, Art art) {
        var font = Minecraft.getInstance().font;
        int radius = Math.clamp(g.guiWidth() / 8, 41, 58);
        int x = Math.max(radius+14, g.guiWidth()/2 - radius - 44);
        int y = HudLayout.ringY(g.guiWidth(), g.guiHeight(), radius);
        for (int i = -radius; i <= radius; i++) {
            int dx = (int) Math.sqrt(radius*radius-i*i);
            g.fill(x-dx, y+i, x+dx+1, y+i+1, 0xca100d14);
            g.fill(x-dx, y+i, x-dx+1, y+i+1, 0xff947953);
            g.fill(x+dx, y+i, x+dx+1, y+i+1, 0xff947953);
        }
        int page = preview / PER_PAGE, start = page * PER_PAGE;
        int count = Math.min(PER_PAGE, arts.size()-start);
        for (int i = 0; i < count; i++) {
            double angle = 2 * Math.PI * i / count;
            int ix = x + (int)Math.round(Math.sin(angle)*radius);
            int iy = y - (int)Math.round(Math.cos(angle)*radius);
            icon(g, ix, iy, arts.get(start+i), 18, start+i == preview);
        }
        int width = 2*radius - 32;
        var lines = font.split(Component.literal(art.name), width);
        int n = Math.min(3, lines.size());
        for (int i = 0; i < n; i++)
            g.centeredText(font, lines.get(i), x, y-10*n/2-5+i*10, art.ready() ? PAPER : DIM);
        g.centeredText(font, font.plainSubstrByWidth(art.info(), width), x, y+5*n-2, art.ready() ? GOLD : 0xffff9084);
        if (arts.size() > PER_PAGE) g.centeredText(font, (page+1) + " / " + ((arts.size()+7)/8), x, y-radius+14, GOLD);
    }

    private static void render(GuiGraphicsExtractor g, net.minecraft.client.DeltaTracker delta) {
        if (ScreenFx.viewingTelescope()) return;
        Minecraft mc = Minecraft.getInstance();
        if (arts.isEmpty() || mc.screen != null || mc.player == null || mc.player.isSpectator() || mc.options.hideGui || mc.level == null
                || mc.level.dimension() != dev.bs2mc.map.MapWorld.WONDERLAND) return;
        var art = arts.get(preview);
        long now = net.minecraft.util.Util.getMillis();
        if (gesture.visible(now)) {
            HudLayout.push(g, HudLayout.Group.RING);
            wheel(g, art);
            g.pose().popMatrix();
            return;
        }
        int x = g.guiWidth()/2-32, y = g.guiHeight()/2;
        HudLayout.push(g, HudLayout.Group.ART);
        icon(g, x, y, art, 12, false);
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(x, y+10);
        pose.scale(0.75F, 0.75F);
        g.centeredText(mc.font, art.info(), 0, 0, art.armed() ? GOLD : art.ready() ? PAPER : 0xffff9084);
        pose.popMatrix();
        pose.popMatrix();
        if (now - changedAt < 1200 && changedAt != 0) {
            // Reserve the area below the crosshair for incoming strikes.
            int right = g.guiWidth() / 2 - 12;
            String name = mc.font.plainSubstrByWidth(art.name, Math.min(150, right - 6));
            int left = right - mc.font.width(name);
            g.fill(left - 3, y - 25, right + 3, y - 12, 0xcb100d14);
            g.text(mc.font, name, left, y - 23, PAPER, true);
        }
    }
}
