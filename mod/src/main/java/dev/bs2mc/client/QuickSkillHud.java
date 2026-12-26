package dev.bs2mc.client;

import static dev.bs2mc.client.MenuSkin.*;

import com.mojang.blaze3d.platform.InputConstants;
import dev.bs2mc.Bs2Mc;
import dev.bs2mc.net.HeroPayload;
import dev.bs2mc.net.MenuPickPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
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

    static final int PER_PAGE = 8;
    private record Art(int id, String name, int icon, int mp, int cd, int flags) {
        boolean ready() { return (flags & 1) != 0; }
        boolean armed() { return (flags & 2) != 0; }
        String info(boolean compact) {
            if (armed()) return Component.translatable("screen.bs2mc.skills_blade").getString();
            if (cd > 0) return Component.translatable("hud.bs2mc.state_seconds", "", cd / 10 + "." + cd % 10).getString().strip();
            var hero = HeroPayload.shown;
            if (!compact && !ready() && hero != null && hero.mp() < mp) return hero.mp() + " / " + mp + " MP";
            return mp + " MP";
        }
    }

    private static final SkillGesture gesture = new SkillGesture();
    private static java.util.List<Art> arts = java.util.List.of();
    private static int revision, active, preview;
    private static long changedAt;
    private static boolean canceled;

    private QuickSkillHud() {}

    static boolean ringVisible() {
        return !arts.isEmpty() && gesture.visible(net.minecraft.util.Util.getMillis());
    }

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
        int edge = selected || art.armed() ? GOLD : 0xFF827662;
        g.fill(x-r-2, y-r-2, x+r+2, y+r+2, edge);
        g.fill(x-r-1, y-r-1, x+r+1, y+r+1, selected ? 0xFF354D5B : 0xFF151D24);
        if (MenuScreen.icon(g, art.icon, x-r, y-r, size) == 0) {
            var font = Minecraft.getInstance().font;
            String fallback = Hotbar.keyLabel(CAST);
            g.centeredText(font, font.plainSubstrByWidth(fallback, size), x, y-4, PAPER);
        }
        if (!art.ready()) g.fill(x-r, y-r, x+r, y+r, 0x9F10151B);
        if (selected) {
            for (int dx : new int[]{x-r-3, x+r-1}) {
                g.fill(dx, y-r-3, dx+4, y-r-2, GOLD);
                g.fill(dx, y+r+2, dx+4, y+r+3, GOLD);
            }
        }
    }

    /** Fill the full annulus on each scanline, including the shallow slopes at twelve and six. */
    static void dial(GuiGraphicsExtractor g, int x, int y, int radius) {
        for (int i = -radius; i <= radius; i++) {
            int sq = radius*radius - i*i;
            int edge = (int) Math.sqrt(sq);
            int inside = sq < 2*radius-1 ? -1 : (int) Math.sqrt(sq - 2*radius + 1);
            int row = y + i;
            if (inside < 0) {
                g.fill(x-edge, row, x+edge+1, row+1, BRASS);
                continue;
            }
            int shade = 13 * (radius-i) / (radius*2);
            g.fill(x-inside, row, x+inside+1, row+1, 0xD411171D + shade*0x010101);
            g.fill(x-edge, row, x-inside, row+1, BRASS);
            g.fill(x+inside+1, row, x+edge+1, row+1, BRASS);
        }
        for (int k = 0; k < PER_PAGE; k++) {
            double angle = 2 * Math.PI * k / PER_PAGE;
            int px = x + (int) Math.round(Math.sin(angle)*radius);
            int py = y - (int) Math.round(Math.cos(angle)*radius);
            g.fill(px-2, py, px+3, py+1, BRASS);
            g.fill(px, py-2, px+1, py+3, BRASS);
            g.fill(px-1, py-1, px+2, py+2, GOLD);
        }
    }

    /** Clear the top/bottom sectors, including the second page and multi-line armed caption. */
    record WheelText(int names, int details, int top) {
        static WheelText layout(int r, int count, boolean pages, int names, int details) {
            int first = -r + (pages ? 25 : 14);
            int bottom = r - 14;
            // On a partial page of five or seven the last line can land between two lower icons.
            while (bottom > 0 && rowWidth(r, count, bottom - 9) < 30) bottom--;
            int capacity = (bottom - first - 1) / 10;
            int m = Math.min(2, details), n = Math.min(Math.min(3, names), capacity - m);
            int top = Math.clamp(-5 * (m + n), first, bottom - 10 * (m + n) - 1);
            return new WheelText(n, m, top);
        }

        /** The usable width varies by row, especially beside the diagonal icons on a full page. */
        static int rowWidth(int r, int count, int dy) {
            int far = Math.max(Math.abs(dy), Math.abs(dy + 9));
            int half = (int) Math.sqrt(Math.max(0, r*r - far*far)) - 2;
            for (int i = 0; i < count; i++) {
                double angle = 2 * Math.PI * i / count;
                int iy = -(int) Math.round(Math.cos(angle) * r);
                if (dy < iy + 13 && dy + 9 > iy - 13)
                    half = Math.min(half, Math.abs((int)Math.round(Math.sin(angle)*r)) - 13);
            }
            return Math.max(0, 2 * half);
        }
    }

    private static void wheel(GuiGraphicsExtractor g, Art art) {
        var font = Minecraft.getInstance().font;
        var bounds = HudLayout.base(HudLayout.Group.RING, g.guiWidth(), g.guiHeight());
        int radius = bounds.width()/2 - 14;
        int x = bounds.x() + bounds.width()/2;
        int y = bounds.y() + bounds.height()/2;
        dial(g, x, y, radius);
        int page = preview / PER_PAGE, start = page * PER_PAGE;
        int count = Math.min(PER_PAGE, arts.size()-start);
        if (count == 0) icon(g, x, y - radius, art, 18, true);
        for (int i = 0; i < count; i++) {
            double angle = 2 * Math.PI * i / count;
            int ix = x + (int)Math.round(Math.sin(angle)*radius);
            int iy = y - (int)Math.round(Math.cos(angle)*radius);
            boolean selected = start+i == preview;
            icon(g, ix, iy, arts.get(start+i), 18, selected);
            // Some pairs of weapon arts share an icon. Match the numbering in the art editor.
            if (arts.size() > 1) {
                String number = Integer.toString(start+i+1);
                g.fill(ix-10, iy+1, ix-8+font.width(number), iy+10, selected ? GOLD : 0xEC101519);
                g.text(font, number, ix-9, iy+2, selected ? 0xFF171D23 : PAPER, !selected);
            }
        }
        // With only top and bottom occupied, let longer names use the free sides of the dial.
        int width = 2 * radius - (count <= 2 ? 12 : 32);
        var lines = font.split(Component.literal(art.name), width);
        var detail = font.split(Component.literal(art.info(false)), width);
        int pages = Math.ceilDiv(arts.size(), PER_PAGE);
        var layout = WheelText.layout(radius, count, pages > 1, lines.size(), detail.size());
        if (pages > 1) g.centeredText(font, (page+1) + "/" + pages, x, y-radius+14, BLUE);
        for (int i = 0; i < layout.names + layout.details; i++) {
            boolean name = i < layout.names;
            var line = name ? lines.get(i) : detail.get(i-layout.names);
            if (i == layout.names - 1 && lines.size() > layout.names)
                line = FormattedCharSequence.composite(line, Component.literal("…").getVisualOrderText());
            int dy = layout.top + i*10 + (name ? 0 : 2);
            int room = WheelText.rowWidth(radius, count, dy);
            float scale = Math.min(1F, (float) room / Math.max(1, font.width(line)));
            int color = name ? (art.ready() ? PAPER : DIM) : (art.ready() || art.armed() ? GOLD : LOSS);
            var pose = g.pose();
            pose.pushMatrix();
            pose.translate(x, y + dy);
            pose.scale(scale, scale);
            g.centeredText(font, line, 0, 0, color);
            pose.popMatrix();
        }
    }

    static void layoutPreview(GuiGraphicsExtractor g, boolean ring) {
        Art art = arts.isEmpty() ? new Art(0, Component.translatable("hud.bs2mc.layout.3").getString(), 0, 0, 0, 1)
                : arts.get(preview);
        if (ring) wheel(g, art);
        else compact(g, art);
    }

    private static void compact(GuiGraphicsExtractor g, Art art) {
        int x = g.guiWidth()/2-32, y = g.guiHeight()/2;
        icon(g, x, y, art, 12, false);
        var font = Minecraft.getInstance().font;
        String text = art.armed() ? "⚔" : art.info(true);
        float scale = Math.min(0.75F, 28F / Math.max(1, font.width(text)));
        int half = Math.round(font.width(text) * scale / 2) + 2;
        g.fill(x-half, y+8, x+half, y+18, 0xCE11171D);
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(x, y+10);
        pose.scale(scale, scale);
        g.centeredText(font, text, 0, 0, art.armed() ? GOLD : art.ready() ? PAPER : LOSS);
        pose.popMatrix();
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
        HudLayout.push(g, HudLayout.Group.ART);
        compact(g, art);
        g.pose().popMatrix();
        if (now - changedAt < 1200 && changedAt != 0) {
            var at = HudLayout.position(HudLayout.Group.ART, g.guiWidth(), g.guiHeight());
            String key = "[" + Hotbar.keyLabel(CAST) + "] ";
            String name = fit(mc.font, key + art.name, Math.min(150, g.guiWidth()/2 - 22));
            var label = HudLayout.skillLabel(at, mc.font.width(name), g.guiWidth(), g.guiHeight());
            g.fill(label.x(), label.y(), label.x() + label.width(), label.y() + label.height(), 0xD611171D);
            g.text(mc.font, name, label.x() + 3, label.y() + 2, PAPER, true);
        }
    }
}
