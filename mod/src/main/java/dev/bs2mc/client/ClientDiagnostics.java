package dev.bs2mc.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import dev.bs2mc.diagnostics.PerformanceLog;
import dev.bs2mc.entity.Bs2Enemy;
import dev.bs2mc.map.MapWorld;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.lang.management.ThreadMXBean;
import java.time.Instant;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ScreenshotEvent;
import net.neoforged.neoforge.client.event.TextureAtlasStitchedEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.GameShuttingDownEvent;
import org.slf4j.Logger;

final class ClientDiagnostics {
    static final boolean ENABLED = PerformanceLog.ENABLED;
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final long GAME_STALL = TimeUnit.SECONDS.toNanos(2);
    private static final long LOAD_STALL = TimeUnit.SECONDS.toNanos(10);
    private static final long REPORT_INTERVAL = TimeUnit.SECONDS.toNanos(30);
    private static final long FRAME_SAMPLE = TimeUnit.SECONDS.toNanos(5);
    private static final Identifier BLOCK_ATLAS = Identifier.withDefaultNamespace("textures/atlas/blocks.png");

    private enum Stage {
        STARTUP, RELOAD, LOADING_WORLD, PLAYING, PAUSED, MINIMIZED, UNFOCUSED, IDLE;

        boolean watched() {
            return this == STARTUP || this == RELOAD || this == LOADING_WORLD || this == PLAYING;
        }
    }

    private static boolean menuSeen, loadingSeen, worldSeen, gpuSeen;
    private static long loadingUptime, sampleStart, previousFrame, longestFrame;
    private static long completeFrames, totalSlowFrames, worstFrame;
    private static int screenshotNumber;
    private static int frames, under17Ms, under34Ms, slowFrames, rabbitForm, currentMap;
    private static volatile Stage stage = Stage.STARTUP;
    private static volatile long lastFrame, renderThreadId, serverThreadId;
    private static volatile boolean inRender, loadingBattler;
    private static volatile long lastRabbitFlash = -1;

    private ClientDiagnostics() {}

    static void register(IEventBus modBus) {
        if (!ENABLED) return;
        var runtime = ManagementFactory.getRuntimeMXBean();
        LOGGER.info("BS2 diagnostics: JVM started at {}, mod client uptime={} ms",
                Instant.ofEpochMilli(runtime.getStartTime()), runtime.getUptime());
        PerformanceLog.record("client_init", "");
        lastFrame = System.nanoTime();
        Thread watchdog = Thread.ofPlatform().daemon().name("BS2 frame watchdog").start(ClientDiagnostics::watch);
        modBus.addListener(ClientDiagnostics::atlasStitched);
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((RenderFrameEvent.Pre event) -> beginFrame());
        bus.addListener((RenderFrameEvent.Post event) -> endFrame());
        bus.addListener((ClientTickEvent.Post event) -> checkLocationAndRabbit());
        bus.addListener(ClientDiagnostics::screenshot);
        bus.addListener((GameShuttingDownEvent event) -> {
            watchdog.interrupt();
            PerformanceLog.record("client_summary", "title_seen=%s world_seen=%s gameplay_frames=%d slow_frames=%d worst_ms=%d",
                    menuSeen, worldSeen, completeFrames, totalSlowFrames, millis(worstFrame));
        });
    }

    // NeoForge posts this after GPU readback, before PNG I/O. Never copy pixels or arbitrary filenames.
    private static void screenshot(ScreenshotEvent event) {
        String tag = PerformanceLog.screenshotTag(event.getScreenshotFile().getName());
        int width = event.getImage().getWidth(), height = event.getImage().getHeight();
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            var player = mc.player;
            if (player == null || mc.level == null || mc.level.dimension() != MapWorld.WONDERLAND) return;
            var map = ClientMaps.at(player.getBlockX(), player.getBlockZ());
            if (map == null) return;
            int id = ++screenshotNumber;
            int x = map.cellX(player.getBlockX()), y = map.cellY(player.getBlockZ());
            var server = mc.getSingleplayerServer();
            // The render camera includes cutscene angles and interpolation. Keep the interaction ray on the player.
            var camera = mc.gameRenderer.getMainCamera();
            var pos = camera.position();
            String view = camera.isInitialized() && camera.entity() != null && camera.entity().level() == mc.level
                    ? String.format(java.util.Locale.ROOT, "camera=%.2f,%.2f,%.2f camera_yaw=%.1f camera_pitch=%.1f",
                            pos.x - map.ox(), pos.y - map.oy(), pos.z - map.oz(), camera.yRot(), camera.xRot())
                    : "camera=unknown";
            PerformanceLog.record("shot", "id=%d tag=%s size=%dx%d stage=%s fps=%d map=%d cell=%d,%d "
                            + "pos=%.2f,%.2f,%.2f yaw=%.1f pitch=%.1f host=%s %s",
                    id, tag, width, height, stage, mc.getFps(), map.mapId(), x, y,
                    player.getX() - map.ox(), player.getY() - map.oy(), player.getZ() - map.oz(),
                    player.getYRot(), player.getXRot(), server != null, view);
            if (server == null) return;
            var uuid = player.getUUID();
            var eye = player.getEyePosition();
            var look = player.getViewVector(1.0F);
            int mapId = map.mapId();
            server.execute(() -> dev.bs2mc.story.StoryRunner.recordShotTarget(
                    server.getPlayerList().getPlayer(uuid), id, mapId, x, y, eye, look));
        });
    }

    private static long uptime() {
        return ManagementFactory.getRuntimeMXBean().getUptime();
    }

    private static long millis(long nanos) {
        return TimeUnit.NANOSECONDS.toMillis(nanos);
    }

    private static void atlasStitched(TextureAtlasStitchedEvent event) {
        var atlas = event.getAtlas();
        if (!BLOCK_ATLAS.equals(atlas.location())) return;
        var texture = atlas.getTexture();
        PerformanceLog.record("block_atlas_ready", "width=%d height=%d mip_levels=%d sprites=%d",
                texture.getWidth(0), texture.getHeight(0), texture.getMipLevels(), atlas.getTextures().size());
        if (!gpuSeen) {
            var device = RenderSystem.getDevice();
            PerformanceLog.record("graphics", "backend=%s renderer=%s version=%s maximum_texture=%d vram_mib=unknown", hardware(device.getBackendName()),
                    hardware(device.getRenderer()), hardware(device.getVersion()), atlas.maxSupportedTextureSize());
            gpuSeen = true;
        }
    }

    private static String hardware(String value) {
        if (value == null) return "unknown";
        return value.substring(0, Math.min(value.length(), 100)).replaceAll("[^A-Za-z0-9 ._()+/-]", "_");
    }

    private static void beginFrame() {
        Minecraft mc = Minecraft.getInstance();
        if (renderThreadId == 0) renderThreadId = Thread.currentThread().threadId();
        var server = mc.getSingleplayerServer();
        serverThreadId = server == null ? 0 : server.getRunningThread().threadId();
        Stage next;
        if (mc.getWindow().isMinimized()) {
            next = Stage.MINIMIZED;
        } else if (mc.getOverlay() != null) {
            next = Stage.RELOAD;
        } else if (mc.screen instanceof LevelLoadingScreen) {
            next = Stage.LOADING_WORLD;
        } else if (mc.level == null && !menuSeen) {
            next = Stage.STARTUP;
        } else if (mc.level != null && mc.player != null && mc.level.dimension() == MapWorld.WONDERLAND) {
            if (mc.isPaused()) next = Stage.PAUSED;
            else next = mc.isWindowActive() ? Stage.PLAYING : Stage.UNFOCUSED;
        } else {
            next = Stage.IDLE;
        }
        if (stage != next) {
            stage = next;
            lastFrame = next.watched() ? System.nanoTime() : 0;
            PerformanceLog.record("client_stage", "stage=%s", next);
        }
        inRender = true;
    }

    private static void endFrame() {
        long now = System.nanoTime();
        inRender = false;
        if (stage.watched()) lastFrame = now;
        if (stage == Stage.PLAYING) {
            sampleFrames(now);
        } else {
            previousFrame = 0;
            sampleStart = 0;
        }
        if (menuSeen && loadingSeen && worldSeen) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.getOverlay() != null) return;
        if (!menuSeen && mc.screen instanceof TitleScreen) {
            menuSeen = true;
            LOGGER.info("BS2 diagnostics: first title frame at JVM uptime={} ms", uptime());
            PerformanceLog.record("title_ready", "");
        }
        if (!loadingSeen && mc.screen instanceof LevelLoadingScreen) {
            loadingSeen = true;
            loadingUptime = uptime();
            LOGGER.info("BS2 diagnostics: first world loading screen at JVM uptime={} ms", loadingUptime);
            PerformanceLog.record("world_loading", "");
        }
        if (!worldSeen && mc.level != null && mc.player != null && mc.screen == null) {
            worldSeen = true;
            LOGGER.info("BS2 diagnostics: first playable world frame at JVM uptime={} ms, since loading screen={} ms",
                    uptime(), loadingSeen ? uptime() - loadingUptime : "unknown");
            PerformanceLog.record("world_ready", "since_loading_ms=%d", loadingSeen ? uptime() - loadingUptime : -1);
        }
    }

    private static void sampleFrames(long now) {
        if (sampleStart == 0) resetFrameSample(now);
        if (previousFrame != 0) {
            long length = now - previousFrame;
            longestFrame = Math.max(longestFrame, length);
            worstFrame = Math.max(worstFrame, length);
            long ms = millis(length);
            if (ms < 17) under17Ms++;
            else if (ms < 34) under34Ms++;
            else if (ms >= 50) {
                slowFrames++;
                totalSlowFrames++;
            }
            frames++;
            completeFrames++;
        }
        previousFrame = now;
        if (now - sampleStart < FRAME_SAMPLE) return;
        Runtime runtime = Runtime.getRuntime();
        long collections = 0, gcMs = 0;
        for (var collector : ManagementFactory.getGarbageCollectorMXBeans()) {
            collections += Math.max(0, collector.getCollectionCount());
            gcMs += Math.max(0, collector.getCollectionTime());
        }
        int between34And49Ms = frames - under17Ms - under34Ms - slowFrames;
        PerformanceLog.record("frames",
                "map=%d fps=%.1f frame_0_16ms=%d frame_17_33ms=%d frame_34_49ms=%d slow_50ms=%d longest_ms=%d heap_mib=%d gc_count=%d gc_ms=%d",
                currentMap, frames * 1_000_000_000.0 / (now - sampleStart), under17Ms, under34Ms, between34And49Ms, slowFrames,
                millis(longestFrame), PerformanceLog.mib(runtime.totalMemory() - runtime.freeMemory()), collections, gcMs);
        resetFrameSample(now);
    }

    private static void resetFrameSample(long now) {
        sampleStart = now;
        frames = 0;
        under17Ms = 0;
        under34Ms = 0;
        slowFrames = 0;
        longestFrame = 0;
    }

    private static boolean onRabbitMap(Minecraft mc) {
        return mc.level != null && mc.player != null && mc.level.dimension() == MapWorld.WONDERLAND && currentMap == 52;
    }

    private static void checkLocationAndRabbit() {
        Minecraft mc = Minecraft.getInstance();
        var layout = mc.level != null && mc.player != null && mc.level.dimension() == MapWorld.WONDERLAND
                ? ClientMaps.at(mc.player.getBlockX(), mc.player.getBlockZ()) : null;
        int map = layout == null ? 0 : layout.mapId();
        if (map != currentMap) {
            PerformanceLog.record("client_map", "from=%d to=%d", currentMap, map);
            currentMap = map;
        }
        if (!onRabbitMap(mc)) {
            rabbitForm = 0;
            lastRabbitFlash = -1;
            return;
        }
        int form = 0;
        for (Bs2Enemy enemy : mc.level.getEntitiesOfClass(Bs2Enemy.class, mc.player.getBoundingBox().inflate(40))) {
            if (enemy.isAlive() && (enemy.enemyId() == 185 || enemy.enemyId() == 184)) {
                form = enemy.enemyId();
                break;
            }
        }
        if (form != 0 && form != rabbitForm) {
            LOGGER.info("BS2 diagnostics: map 52 client observed enemy E{}, level tick={}, JVM uptime={} ms",
                    form, mc.level.getGameTime(), uptime());
            PerformanceLog.record("boss_form_client", "map=52 enemy=%d tick=%d", form, mc.level.getGameTime());
        }
        rabbitForm = form;
    }

    static void rabbitFlash() {
        if (ENABLED && onRabbitMap(Minecraft.getInstance())) {
            lastRabbitFlash = uptime();
            PerformanceLog.record("boss_flash", "map=52");
        }
    }

    static void battlerLoadStarted(String name) {
        loadingBattler = true;
        LOGGER.info("BS2 diagnostics: loading battler {} at JVM uptime={} ms", name, uptime());
        PerformanceLog.record("battler_texture_begin", "key=%08x", name.hashCode());
    }

    static void battlerLoadFinished(String name, long started) {
        loadingBattler = false;
        long elapsed = millis(System.nanoTime() - started);
        LOGGER.info("BS2 diagnostics: battler {} load ended in {} ms at JVM uptime={} ms", name, elapsed, uptime());
        PerformanceLog.record("battler_texture_end", "key=%08x elapsed_ms=%d", name.hashCode(), elapsed);
    }

    private static void watch() {
        long reportedFrame = 0;
        long lastReport = 0;
        try {
            while (true) {
                Thread.sleep(250);
                long frame = lastFrame;
                long now = System.nanoTime();
                if (reportedFrame != 0 && frame != reportedFrame) {
                    if (frame != 0) {
                        LOGGER.info("BS2 diagnostics: frames resumed at JVM uptime={} ms", uptime());
                        PerformanceLog.record("frames_resumed", "stage=%s", stage);
                    }
                    reportedFrame = 0;
                }
                Stage observedStage = stage;
                long threshold = observedStage == Stage.PLAYING ? GAME_STALL : LOAD_STALL;
                if (frame == 0 || frame == reportedFrame || now - frame < threshold) continue;
                if (lastReport != 0 && now - lastReport < REPORT_INTERVAL) continue;
                boolean insideRender = inRender;
                boolean readingTexture = loadingBattler;
                long flash = lastRabbitFlash;
                String stacks = stacks();
                if (frame != lastFrame || observedStage != stage) continue;
                reportedFrame = frame;
                lastReport = now;
                PerformanceLog.record("frame_stall", "elapsed_ms=%d stage=%s in_render=%s reading_battler=%s last_flash_jvm_ms=%d%s",
                        millis(now - frame), observedStage, insideRender, readingTexture, flash, stacks);
                LOGGER.warn("BS2 diagnostics: no completed frame for {} ms at JVM uptime={} ms, stage={}, in_render={}, "
                                + "loading battler={}, last map 52 flash JVM uptime={}{}",
                        millis(now - frame), uptime(), observedStage, insideRender, readingTexture, flash, stacks);
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        }
    }

    private static String stacks() {
        var threads = ManagementFactory.getThreadMXBean();
        long render = renderThreadId;
        if (render == 0) {
            // The first render event may itself be blocked on resource initialization.
            for (var thread : threads.getThreadInfo(threads.getAllThreadIds(), 0)) {
                if (thread != null && "Render thread".equals(thread.getThreadName())) {
                    render = thread.getThreadId();
                    break;
                }
            }
        }
        StringBuilder out = new StringBuilder();
        appendStack(out, threads, render, "render");
        appendStack(out, threads, serverThreadId, "integrated_server");
        return out.toString();
    }

    private static void appendStack(StringBuilder out, ThreadMXBean threads, long id, String role) {
        if (id == 0) return;
        ThreadInfo stack = threads.getThreadInfo(id, 32);
        if (stack == null) return;
        out.append("\n  ").append(role).append(" ").append(stack.getThreadState());
        for (StackTraceElement line : stack.getStackTrace()) {
            out.append("\n    ").append(line.getClassName()).append(".").append(line.getMethodName())
                    .append(":").append(line.getLineNumber());
        }
    }
}
