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

    // Picture coordinates are in VX screen units before fitting the entire scene to the GUI.
    static float inspectionScale(int width, int height) {
        return Math.min(W / (float) width, H / (float) height);
    }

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

    // Independent from commands 221/222. Finish locally even if the story is interrupted.
    private static final Ramp transferOpacity = new Ramp(0);
    private static int transferColor, transferHold, transferFade;
    private static final Ramp brightness = new Ramp(255);
    private static final Arrival fadeArrival = new Arrival(), transferArrival = new Arrival();
    private static final Ramp[] tone = {new Ramp(0), new Ramp(0), new Ramp(0), new Ramp(0)};
    private static final Ramp flash = new Ramp(0);
    private static int flashColor;
    private static final Map<Integer, Picture> pictures = new TreeMap<>();

    private static int telescope;
    private static boolean portrait;

    private ScreenFx() {}

    private static boolean staged;
    static boolean hideHands() {
        return staged || pan != null || viewingTelescope() || falling() || flyover.active()
                || Minecraft.getInstance().screen instanceof StoryScreen;
    }

    static boolean viewingTelescope() { return telescope != 0; }
    static boolean viewingPortrait() { return portrait; }

    static boolean obscuresLocation() {
        return viewingTelescope() || falling() || flyover.active() || transferOpacity.now > 0 || brightness.now < 254;
    }

    public static boolean cancelTelescope() {
        if (telescope == 0 || Minecraft.getInstance().screen != null) return false;
        net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(
                dev.bs2mc.net.StoryInputPayload.cancelTelescope(telescope));
        return true;
    }

    public static void register(IEventBus modEventBus) {
        ScreenPayload.receiver = p -> Minecraft.getInstance().execute(() -> apply(p));
        modEventBus.addListener((RegisterGuiLayersEvent event) ->
                event.registerAboveAll(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "screen_fx"), ScreenFx::render));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> tick());
        // GLFW_PRESS excludes key repeat, including a key held while accepting e25.
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.InputEvent.Key e) -> {
            if (e.getAction() == org.lwjgl.glfw.GLFW.GLFW_PRESS
                    && e.getKeyEvent().key() == org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE) cancelTelescope();
        });
        // The reticle would cover the speaker at the far end of the corridor.
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre e) -> {
            // The death message is a screen. Keep the newly revived hero's HUD under the blackout.
            if ((brightness.now == 0 || transferOpacity.now == 255) && e.getName().getNamespace().equals(Bs2Mc.MODID)) {
                switch (e.getName().getPath()) {
                    case "states", "quick_skill", "threats" -> e.setCanceled(true);
                }
            }
            if ((viewingTelescope() || pan != null || abyssFall != null || flyover.active())
                    && e.getName().equals(net.neoforged.neoforge.client.gui.VanillaGuiLayers.CROSSHAIR)) e.setCanceled(true);
        });
        // Shake Screen (225): the camera sways side to side (RPG Maker moves the picture; here the view turns)
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles e) -> {
            if (pan != null) pan.apply(e);
            else flyover.apply(e);
            if (shakeLeft <= 0) return;
            double t = (shakeTime + e.getPartialTick()) * (0.15 + shakeSpeed * 0.12);
            float a = (float) (Math.sin(t * Math.PI * 2) * shakePower * 0.35);
            e.setYaw(e.getYaw() + a);
            e.setRoll(e.getRoll() + a * 0.5F);
        });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) -> clear());
    }

    private static void clear() {
        staged = false;
        EvadeKey.scene(false);
        EvadeKey.releaseMirror();
        pan = null;
        endAbyssFall();
        flyover.clear();
        shakeLeft = 0;
        fadeArrival.arm(0);
        transferArrival.arm(0);
        brightness.go(255, 0);
        transferOpacity.go(0, 0);
        transferHold = 0;
        for (Ramp r : tone) r.go(0, 0);
        flash.go(0, 0);
        fogOn = noiseOn = false;
        brainLeft = 0;
        telescope = 0;
        portrait = false;
        pictures.clear();
    }

    // Only VX 224 uses the flash ramp. Preserve black cuts and the independent 223 tint.
    static int flashOpacity(int rgb, int alpha, boolean gentle) {
        int peak = Math.max(rgb >> 16 & 255, Math.max(rgb >> 8 & 255, rgb & 255));
        return gentle ? Math.round(alpha * (1 - 0.9f * peak / 255)) : alpha;
    }

    // T187 uses a sustained white 223 after the three 224 flashes. Reduce the
    // shared white component throughout both ramps, preserving coloured cues.
    static int lightToneOpacity(float red, float green, float blue, boolean gentle) {
        float peak = Math.max(red, Math.max(green, blue));
        float white = Math.max(0, Math.min(red, Math.min(green, blue)));
        return (int) Math.clamp((peak - (gentle ? .75F * white : 0)) * .5F, 0, 160);
    }

    static void apply(ScreenPayload p) {
        switch (p.op()) {
            case "flyover_ready" -> flyover.prepare(p.arg(0));
            case "fade" -> {
                fadeArrival.arm(p.arg(0) == 255 ? p.arg(2) : 0);
                if (fadeArrival.left > 0) brightness.go(0, 0);
                brightness.go(p.arg(0), p.arg(1));
            }
            case "abyss_fall" -> {
                endAbyssFall();
                abyssFall = PrologueFallView.begin(p.arg(0), p.arg(1));
            }
            case "scene" -> {
                staged = p.arg(0) != 0;
                EvadeKey.scene(p.arg(0) == 2);
            }
            case "mirror_entry" -> EvadeKey.enterMirror();
            case "scroll" -> {
                if (p.arg(0) == 43 && p.arg(1) == 10 && p.arg(2) == 8) flyover.nest();
                if (p.arg(0) == 2 && p.arg(1) == 58) {
                    if (p.arg(2) == 2) {
                        EvadeKey.releaseMirror();
                        pan = MirrorPan.begin(p.arg(4));
                    }
                    if (p.arg(2) == 8 && pan != null) pan.back(p.arg(4), p.arg(5));
                }
            }
            case "arrived" -> EvadeKey.arrived(p.args());
            case "transfer" -> {
                EvadeKey.releaseMirror();
                pan = null;
                endAbyssFall();
                transferColor = p.arg(0) == 1 ? 0xFFFFFF : 0;
                transferFade = p.arg(1);
                transferArrival.arm(p.arg(3));
                transferHold = transferFade + p.arg(2);
                transferOpacity.go(255, transferFade);
            }
            case "tone" -> { for (int k = 0; k < 4; k++) tone[k].go(p.arg(k), p.arg(4)); }
            case "flash" -> {
                ClientDiagnostics.rabbitFlash();
                flashColor = (p.arg(0) & 0xFF) << 16 | (p.arg(1) & 0xFF) << 8 | (p.arg(2) & 0xFF);
                flash.now = flashOpacity(flashColor, p.arg(3), Minecraft.getInstance().options.hideLightningFlash().get());
                flash.go(0, p.arg(4));
            }
            case "telescope_end" -> {
                telescope = 0;
                portrait = false;
                pictures.remove(Integer.MAX_VALUE);
            }
            case "pic", "telescope", "portrait" -> {
                int n = p.arg(0), ticks = p.arg(8);
                if (!p.op().equals("pic")) {
                    portrait = p.op().equals("portrait");
                    telescope = p.arg(9);
                    n = Integer.MAX_VALUE;
                }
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
            case "fog" -> fogOn = p.arg(0) != 0;
            case "noise" -> noiseOn = p.arg(0) != 0;
            case "brain" -> brainLeft = Math.max(1, p.arg(0) / 3);
            case "erase" -> pictures.remove(p.arg(0));
            case "clear" -> clear();
            case "skillring" -> QuickSkillHud.set(p);
            case "balloon" -> { heroBalloon = p.arg(0); heroBalloonAt = net.minecraft.util.Util.getMillis(); }
            case "downed" -> {      // lying "при смерти" (dev.bs2mc.story.PartyDeath): the own player crawls
                var me = net.minecraft.client.Minecraft.getInstance().player;
                if (me != null) me.setForcedPose(p.arg(0) != 0 ? net.minecraft.world.entity.Pose.SWIMMING : null);
            }
            default -> {}
        }
    }

    private static MirrorPan pan;
    private static PrologueFallView abyssFall;
    static boolean falling() { return abyssFall != null; }

    private static void endAbyssFall() {
        if (abyssFall == null) return;
        abyssFall.close();
        abyssFall = null;
    }
    private static final FlyoverView flyover = new FlyoverView();
    private static int shakePower, shakeSpeed, shakeLeft, shakeTime;

    // the game's screen effects (ろかん's scripts): the drifting mist - three sheets of System/RichFog, each fading out
    // as the other two come in, drifting a pixel every 5 frames; the film noise; the flash of noise
    private static boolean fogOn, noiseOn;
    static boolean richFogActive() { return fogOn; }
    private static int brainLeft, fogStage;
    private static final float[] fogA = {100, 50, 0};
    private static final float[] fogX = new float[3], fogY = new float[3];
    private static final java.util.Random RND = new java.util.Random();

    private static void tickFog() {
        for (int f = 0; f < 3; f++) {                       // (the script runs at 60 frames: three of them a tick)
            for (int k = 0; k < 3; k++) fogA[k] = Math.max(0, fogA[k] + (k == fogStage ? -2 : 1));
            if (fogA[fogStage] <= 0) {
                fogX[fogStage] = RND.nextInt(W);
                fogY[fogStage] = RND.nextInt(H);
                fogStage = (fogStage + 1) % 3;
            }
        }
        for (int k = 0; k < 3; k++) { fogX[k] += 0.6F; fogY[k] += 0.6F; }
    }

    /** {@code tex} over the game's screen, repeated, its corner moved by (dx, dy) game pixels. */
    private static void tiled(GuiGraphicsExtractor g, Identifier tex, float dx, float dy, int alpha, float scale, float ox, float oy) {
        int[] size = BattlerTextures.size(tex);
        if (size[0] <= 1 || alpha <= 0) return;
        int tw = size[0], th = size[1];
        float sx = -(((dx % tw) + tw) % tw), sy = -(((dy % th) + th) % th);
        for (float y = sy; y < H; y += th)
            for (float x = sx; x < W; x += tw) {
                g.pose().pushMatrix();
                g.pose().translate(ox + x * scale, oy + y * scale);
                g.pose().scale(scale, scale);
                g.blit(RenderPipelines.GUI_TEXTURED, tex, 0, 0, 0, 0, tw, th, tw, th, Math.min(255, alpha) << 24 | 0xFFFFFF);
                g.pose().popMatrix();
            }
    }

    static boolean hasScreenEffects() { return fogOn || noiseOn || brainLeft > 0; }

    private static final java.util.Random film = new java.util.Random();

    // Three VX frames per world tick. Repeated draws of a paused frame and
    // different refresh rates should show the same scratches at the same time.
    static long filmFrame(long tick, float partial) {
        return tick * 3 + Math.clamp((int)(partial * 3), 0, 2);
    }

    private static void renderEffects(GuiGraphicsExtractor g, int gw, int gh, float partial) {
        if (!hasScreenEffects()) return;
        float scale = Math.max(gw / (float) W, gh / (float) H);         // (covering the window: of the screen, not the world)
        float ox = (gw - W * scale) / 2.0F, oy = (gh - H * scale) / 2.0F;
        if (fogOn) {
            Identifier fog = BattlerTextures.system("RichFog");
            for (int k = 0; k < 3; k++) tiled(g, fog, fogX[k], fogY[k], (int) fogA[k], scale, ox, oy);
        }
        if (noiseOn) {
            var level = Minecraft.getInstance().level;
            long frame = filmFrame(level == null ? 0 : level.getGameTime(), partial);
            film.setSeed(frame * 0x9E3779B97F4A7C15L);
            tiled(g, BattlerTextures.system("noise_base"), film.nextInt(W), film.nextInt(H), 70, scale, ox, oy);
            if (film.nextInt(3) == 0) tiled(g, BattlerTextures.system("noise_line"), 0, film.nextInt(H), 120, scale, ox, oy);
            tiled(g, BattlerTextures.system("noise_dot"), film.nextInt(W), film.nextInt(H), 110, scale, ox, oy);
        }
        if (brainLeft > 0) {                                  // the flash: the noise picture over all, shaken
            Identifier tex = BattlerTextures.system("BrainNoise");
            int[] size = BattlerTextures.size(tex);
            if (size[0] > 1) {
                g.pose().pushMatrix();
                g.pose().translate(ox + (RND.nextInt(17) - 8) * scale, oy);
                g.pose().scale(W * scale / size[0], H * scale / size[1]);
                g.blit(RenderPipelines.GUI_TEXTURED, tex, 0, 0, 0, 0, size[0], size[1], size[0], size[1], 230 << 24 | 0xFFFFFF);
                g.pose().popMatrix();
            }
        }
    }

    /** A slow chunk rebuild can show hands and enemies against empty sky. Hold only the
     * client's reveal. The player can interrupt it, and other readers keep their own timing. */
    private static final class Arrival {
        private int map, left;

        void arm(int destination) {
            map = destination;
            left = map > 0 ? 180 : 0; // safety limit for a failed transfer or a missing section
        }

        boolean waiting() {
            if (left == 0) return false;
            var mc = Minecraft.getInstance();
            var player = mc.player;
            if (--left > 0 && player != null && mc.level != null && !player.isSpectator() && player.hurtTime == 0
                    && player.input.getMoveVector().lengthSquared() == 0 && !mc.options.keyJump.isDown()
                    && !mc.options.keyAttack.isDown() && !mc.options.keyUse.isDown()) {
                var layout = ClientMaps.at(player.getBlockX(), player.getBlockZ());
                if (layout == null || layout.mapId() != map || mc.levelRenderer.countRenderedSections() == 0
                        || !mc.levelRenderer.isSectionCompiledAndVisible(player.blockPosition().below())) return true;
            }
            left = 0;
            return false;
        }
    }

    private static void tick() {
        if (pan != null && pan.finished()) pan = null;
        flyover.tick(pan != null || abyssFall != null);
        if (shakeLeft > 0) { shakeLeft--; shakeTime++; }
        if (!fadeArrival.waiting()) brightness.tick();
        if (abyssFall != null && (brightness.now == 0 || !abyssFall.tick())) endAbyssFall();
        transferOpacity.tick();
        if (transferHold > 1) transferHold--;
        else if (transferHold == 1 && !transferArrival.waiting()) {
            transferHold = 0;
            transferOpacity.go(0, transferFade);
        }
        for (Ramp r : tone) r.tick();
        flash.tick();
        if (fogOn) tickFog();
        if (brainLeft > 0) brainLeft--;
        for (Picture p : pictures.values()) {
            p.x.tick(); p.y.tick(); p.zx.tick(); p.zy.tick(); p.opacity.tick();
        }
    }

    /** The hero's balloon (213 on the player): which one (0 none) and when it came - drawn at the top of the screen. */
    private static int heroBalloon;
    private static long heroBalloonAt;

    private static void render(GuiGraphicsExtractor g, net.minecraft.client.DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        int gw = g.guiWidth(), gh = g.guiHeight();
        if (heroBalloon > 0) {
            // the game's balloon over the hero: 8 frames of 8 at 60 a second, the last one held a little (76 frames)
            long ms = net.minecraft.util.Util.getMillis() - heroBalloonAt;
            if (ms > 76 * 1000 / 60) heroBalloon = 0;
            else {
                Identifier tex = BattlerTextures.system("Balloon");
                int[] size = BattlerTextures.size(tex);
                if (size[0] > 1) {
                    int frame = (int) Math.min(7, ms * 60 / 1000 / 8);
                    var pose = g.pose();
                    pose.pushMatrix();
                    pose.translate(gw / 2F - 32, gh * 0.22F - 32);
                    pose.scale(2F, 2F);
                    g.blit(RenderPipelines.GUI_TEXTURED, tex, 0, 0, frame * 32, (heroBalloon - 1) * 32, 32, 32, size[0], size[1], 0xFFFFFFFF);
                    pose.popMatrix();
                }
            }
        }
        // the tint: RPG Maker adds the tone to every pixel; here a veil - dark for a negative tone, light for a positive
        float r = tone[0].now, gr = tone[1].now, b = tone[2].now, avg = (r + gr + b) / 3.0F;
        if (Math.abs(avg) > 1 || Math.abs(r - gr) > 1 || Math.abs(gr - b) > 1) {
            if (avg < 0) {
                // (the VR mod multiplies by 1 + tone/255 over a world lit all over; Minecraft's is darker already - a
                // lighter veil, never more than 3/4 dark)
                int a = (int) Math.min(190, -avg * 0.7F);
                int cr = (int) Math.clamp(r - avg, 0, 255), cg = (int) Math.clamp(gr - avg, 0, 255), cb = (int) Math.clamp(b - avg, 0, 255);
                g.fill(0, 0, gw, gh, a << 24 | cr << 16 | cg << 8 | cb);
            } else {
                int a = lightToneOpacity(r, gr, b, Minecraft.getInstance().options.hideLightningFlash().get());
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
                if (size[0] <= 1) {
                    if (telescope != 0 && p == pictures.get(Integer.MAX_VALUE)) {
                        var missing = net.minecraft.network.chat.Component.translatable(
                                portrait ? "hud.bs2mc.portrait_missing" : "hud.bs2mc.moon_missing");
                        int half = mc.font.width(missing) / 2 + 5;
                        g.fill(gw / 2 - half, gh / 2 - 7, gw / 2 + half, gh / 2 + 7, 0xD7100D14);
                        g.centeredText(mc.font, missing, gw / 2, gh / 2 - 4, 0xFFE8DCC0);
                    }
                    continue;
                }
                float w = size[0] * p.zx.now / 100.0F, h = size[1] * p.zy.now / 100.0F;
                float x = p.x.now - (p.origin == 1 ? w / 2.0F : 0), y = p.y.now - (p.origin == 1 ? h / 2.0F : 0);
                // Keep the entire inspected picture visible, even with a non-640x480 translation asset.
                if (telescope != 0 && p == pictures.get(Integer.MAX_VALUE)) {
                    g.fill(0, 0, gw, gh, 0xFF000000);
                    float fit = inspectionScale(size[0], size[1]);
                    w = size[0] * fit;
                    h = size[1] * fit;
                    x = (W - w) / 2;
                    y = (H - h) / 2;
                }
                g.pose().pushMatrix();
                g.pose().translate(ox + x * scale, oy + y * scale);
                g.pose().scale(w * scale / size[0], h * scale / size[1]);
                g.blit(RenderPipelines.GUI_TEXTURED, tex, 0, 0, 0, 0, size[0], size[1], size[0], size[1], alpha << 24 | 0xFFFFFF);
                g.pose().popMatrix();
            }
        }
        renderEffects(g, gw, gh, delta.getGameTimeDeltaPartialTick(false));
        if (telescope != 0) {
            var font = Minecraft.getInstance().font;
            var hint = portrait
                    ? net.minecraft.network.chat.Component.translatable("hud.bs2mc.portrait_exit", TalkKey.KEY.getTranslatedKeyMessage())
                    : net.minecraft.network.chat.Component.translatable("hud.bs2mc.telescope_exit");
            int x = (gw - font.width(hint)) / 2, y = gh - font.lineHeight - 34;
            g.fill(x - 4, y - 3, gw - x + 4, y + font.lineHeight + 3, 0xC0000000);
            g.text(font, hint, x, y, 0xFFE8DCC0, true);
        }
        // the flash, then the fade over everything
        if (flash.now > 1) g.fill(0, 0, gw, gh, (int) Math.clamp(flash.now, 0, 255) << 24 | flashColor);
        if (transferOpacity.now > 0) g.fill(0, 0, gw, gh, (int) transferOpacity.now << 24 | transferColor);
        if (abyssFall != null) g.fill(0, 0, gw, gh, abyssFall.opacity(delta.getGameTimeDeltaPartialTick(true)) << 24);
        if (brightness.now < 254) g.fill(0, 0, gw, gh, (255 - (int) Math.clamp(brightness.now, 0, 255)) << 24);
    }
}
