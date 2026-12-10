package dev.bs2mc.client;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.net.ScreenPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;

import java.util.Map;
import java.util.TreeMap;

/**
 * What the story does to the screen (RPG Maker's screen commands): fading to black and back, a tint (tone), a flash,
 * and the pictures (Graphics/Pictures - scenes, CG) laid over the world as on the game's 640 x 480 screen, scaled to
 * fit the window. Under the message window, over the HUD. A picture of an adult scene is not drawn for a player who
 * chose not to see those (config: hideAdultScenes).
 */
public final class ScreenFx {
    /** The game's screen (script "EX WINDOW": resize_screen(640, 480)). */
    private static final int W = 640, H = 480;

    /** A value that goes to a target over some ticks. */
    private static final class Ramp {
        float now, from, to;
        int left, total;

        Ramp(float v) { now = from = to = v; }

        void go(float target, int ticks) {
            from = now;
            to = target;
            total = left = Math.max(0, ticks);
            if (left == 0) now = to;
        }

        void tick() {
            if (left <= 0) return;
            left--;
            now = to + (from - to) * left / (float) total;
        }
    }

    private static final class Picture {
        String name;
        boolean adult;
        int origin;
        final Ramp x = new Ramp(0), y = new Ramp(0), zx = new Ramp(100), zy = new Ramp(100), opacity = new Ramp(255);
    }

    private static final Ramp brightness = new Ramp(255);
    private static final Ramp[] tone = {new Ramp(0), new Ramp(0), new Ramp(0), new Ramp(0)};
    private static final Ramp flash = new Ramp(0);
    private static int flashColor;
    private static final Map<Integer, Picture> pictures = new TreeMap<>();

    private ScreenFx() {}

    public static void register(IEventBus modEventBus) {
        ScreenPayload.receiver = p -> Minecraft.getInstance().execute(() -> apply(p));
        modEventBus.addListener((RegisterGuiLayersEvent event) ->
                event.registerAboveAll(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "screen_fx"), ScreenFx::render));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> tick());
        // Shake Screen (225): the camera sways side to side (RPG Maker moves the picture; here the view turns)
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles e) -> {
            if (shakeLeft <= 0) return;
            double t = (shakeTime + e.getPartialTick()) * (0.15 + shakeSpeed * 0.12);
            float a = (float) (Math.sin(t * Math.PI * 2) * shakePower * 0.35);
            e.setYaw(e.getYaw() + a);
            e.setRoll(e.getRoll() + a * 0.5F);
        });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) -> clear());
    }

    private static void clear() {
        shakeLeft = 0;
        brightness.go(255, 0);
        for (Ramp r : tone) r.go(0, 0);
        flash.go(0, 0);
        pictures.clear();
    }

    private static void apply(ScreenPayload p) {
        switch (p.op()) {
            case "fade" -> brightness.go(p.arg(0), p.arg(1));
            case "tone" -> { for (int k = 0; k < 4; k++) tone[k].go(p.arg(k), p.arg(4)); }
            case "flash" -> {
                flashColor = (p.arg(0) & 0xFF) << 16 | (p.arg(1) & 0xFF) << 8 | (p.arg(2) & 0xFF);
                flash.now = p.arg(3);
                flash.go(0, p.arg(4));
            }
            case "pic" -> {
                int n = p.arg(0), ticks = p.arg(8);
                Picture pic = pictures.get(n);
                if (!p.name().isEmpty()) {                       // shown anew: there at once
                    pic = new Picture();
                    pic.name = p.name();
                    pictures.put(n, pic);
                    ticks = 0;
                }
                if (pic == null) return;                         // (moving one not shown)
                pic.adult = p.adult() || (p.name().isEmpty() && pic.adult);
                pic.origin = p.arg(1);
                pic.x.go(p.arg(2), ticks);
                pic.y.go(p.arg(3), ticks);
                pic.zx.go(p.arg(4), ticks);
                pic.zy.go(p.arg(5), ticks);
                pic.opacity.go(p.arg(6), ticks);
            }
            case "shake" -> { shakePower = p.arg(0); shakeSpeed = p.arg(1); shakeLeft = p.arg(2); shakeTime = 0; }
            case "erase" -> pictures.remove(p.arg(0));
            case "clear" -> clear();
            default -> {}
        }
    }

    private static int shakePower, shakeSpeed, shakeLeft, shakeTime;

    private static void tick() {
        if (shakeLeft > 0) { shakeLeft--; shakeTime++; }
        brightness.tick();
        for (Ramp r : tone) r.tick();
        flash.tick();
        for (Picture p : pictures.values()) {
            p.x.tick(); p.y.tick(); p.zx.tick(); p.zy.tick(); p.opacity.tick();
        }
    }

    private static void render(GuiGraphicsExtractor g, net.minecraft.client.DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        int gw = g.guiWidth(), gh = g.guiHeight();
        // the tint: RPG Maker adds the tone to every pixel; here a veil - dark for a negative tone, light for a positive
        float r = tone[0].now, gr = tone[1].now, b = tone[2].now, avg = (r + gr + b) / 3.0F;
        if (Math.abs(avg) > 1 || Math.abs(r - gr) > 1 || Math.abs(gr - b) > 1) {
            if (avg < 0) {
                int a = (int) Math.min(220, -avg * 0.85F);
                int cr = (int) Math.clamp(r - avg, 0, 255), cg = (int) Math.clamp(gr - avg, 0, 255), cb = (int) Math.clamp(b - avg, 0, 255);
                g.fill(0, 0, gw, gh, a << 24 | cr << 16 | cg << 8 | cb);
            } else {
                int a = (int) Math.min(160, Math.max(Math.max(r, gr), b) * 0.5F);
                g.fill(0, 0, gw, gh, a << 24 | (int) Math.clamp(r, 0, 255) << 16 | (int) Math.clamp(gr, 0, 255) << 8 | (int) Math.clamp(b, 0, 255));
            }
        }
        // the pictures, in their numbers' order, on the game's screen fitted into the window
        if (!pictures.isEmpty()) {
            float scale = Math.min(gw / (float) W, gh / (float) H);
            float ox = (gw - W * scale) / 2.0F, oy = (gh - H * scale) / 2.0F;
            boolean hideAdult = Bs2ClientConfig.HIDE_ADULT.get();
            for (Picture p : pictures.values()) {
                if (p.adult && hideAdult) continue;
                int alpha = (int) Math.clamp(p.opacity.now, 0, 255);
                if (alpha == 0) continue;
                Identifier tex = BattlerTextures.picture(p.name);
                int[] size = BattlerTextures.size(tex);
                if (size[0] <= 1) continue;
                float w = size[0] * p.zx.now / 100.0F, h = size[1] * p.zy.now / 100.0F;
                float x = p.x.now - (p.origin == 1 ? w / 2.0F : 0), y = p.y.now - (p.origin == 1 ? h / 2.0F : 0);
                g.pose().pushMatrix();
                g.pose().translate(ox + x * scale, oy + y * scale);
                g.pose().scale(w * scale / size[0], h * scale / size[1]);
                g.blit(RenderPipelines.GUI_TEXTURED, tex, 0, 0, 0, 0, size[0], size[1], size[0], size[1], alpha << 24 | 0xFFFFFF);
                g.pose().popMatrix();
            }
        }
        // the flash, then the fade over everything
        if (flash.now > 1) g.fill(0, 0, gw, gh, (int) Math.clamp(flash.now, 0, 255) << 24 | flashColor);
        if (brightness.now < 254) g.fill(0, 0, gw, gh, (255 - (int) Math.clamp(brightness.now, 0, 255)) << 24);
    }
}
