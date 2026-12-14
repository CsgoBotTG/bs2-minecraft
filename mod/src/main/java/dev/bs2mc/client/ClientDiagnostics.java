package dev.bs2mc.client;

import com.mojang.logging.LogUtils;
import dev.bs2mc.entity.Bs2Enemy;
import dev.bs2mc.map.MapWorld;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.time.Instant;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.GameShuttingDownEvent;
import org.slf4j.Logger;

/** Opt-in playtest diagnostics. A daemon can sample the render thread even if it never finishes its frame. */
final class ClientDiagnostics {
    static final boolean ENABLED = Boolean.getBoolean("bs2mc.clientDiagnostics");
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final long STALL = TimeUnit.SECONDS.toNanos(2);
    private static final long REPORT_INTERVAL = TimeUnit.SECONDS.toNanos(30);
    private static final long POLL_MS = 250;

    private static boolean menuSeen, loadingSeen, worldSeen, watching;
    private static long loadingUptime;
    private static Thread watchdog;
    private static int rabbitForm;
    private static volatile long lastFrame;
    private static volatile boolean inRender;
    private static volatile Thread integratedServer;
    private static volatile String battlerLoad;
    private static volatile long lastRabbitFlash = -1;

    private ClientDiagnostics() {}

    static void register() {
        if (!ENABLED) return;
        var runtime = ManagementFactory.getRuntimeMXBean();
        LOGGER.info("BS2 diagnostics: JVM started at {}, mod client uptime={} ms",
                Instant.ofEpochMilli(runtime.getStartTime()), runtime.getUptime());
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((RenderFrameEvent.Pre event) -> beginFrame());
        bus.addListener((RenderFrameEvent.Post event) -> endFrame());
        bus.addListener((ClientTickEvent.Post event) -> checkRabbitForm());
        bus.addListener((GameShuttingDownEvent event) -> {
            if (watchdog != null) watchdog.interrupt();
        });
    }

    private static long uptime() {
        return ManagementFactory.getRuntimeMXBean().getUptime();
    }

    private static void beginFrame() {
        Minecraft mc = Minecraft.getInstance();
        watching = mc.level != null && mc.player != null && mc.level.dimension() == MapWorld.WONDERLAND
                && mc.isWindowActive() && !mc.getWindow().isMinimized() && !mc.isPaused() && mc.getOverlay() == null;
        if (!watching) {
            lastFrame = 0;
            return;
        }
        var server = mc.getSingleplayerServer();
        integratedServer = server == null ? null : server.getRunningThread();
        inRender = true;
        if (lastFrame == 0) lastFrame = System.nanoTime();
        if (watchdog == null) {
            Thread renderThread = Thread.currentThread();
            watchdog = new Thread(() -> watch(renderThread), "BS2 frame watchdog");
            watchdog.setDaemon(true);
            watchdog.start();
        }
    }

    private static void endFrame() {
        inRender = false;
        if (watching) lastFrame = System.nanoTime();
        if (menuSeen && loadingSeen && worldSeen) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.getOverlay() != null) return;
        if (!menuSeen && mc.screen instanceof TitleScreen) {
            menuSeen = true;
            LOGGER.info("BS2 diagnostics: first title frame at JVM uptime={} ms", uptime());
        }
        if (!loadingSeen && mc.screen instanceof LevelLoadingScreen) {
            loadingSeen = true;
            loadingUptime = uptime();
            LOGGER.info("BS2 diagnostics: first world loading screen at JVM uptime={} ms", loadingUptime);
        }
        if (!worldSeen && mc.level != null && mc.player != null && mc.screen == null) {
            worldSeen = true;
            long now = uptime();
            LOGGER.info("BS2 diagnostics: first playable world frame at JVM uptime={} ms, since loading screen={} ms",
                    now, loadingSeen ? now - loadingUptime : "unknown");
        }
    }

    private static boolean onRabbitMap(Minecraft mc) {
        if (mc.level == null || mc.player == null || mc.level.dimension() != MapWorld.WONDERLAND) return false;
        var layout = ClientMaps.at(mc.player.getBlockX(), mc.player.getBlockZ());
        return layout != null && layout.mapId() == 52;
    }

    private static void checkRabbitForm() {
        Minecraft mc = Minecraft.getInstance();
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
        }
        rabbitForm = form;
    }

    static void rabbitFlash() {
        if (ENABLED && onRabbitMap(Minecraft.getInstance())) lastRabbitFlash = uptime();
    }

    static void battlerLoadStarted(String name) {
        battlerLoad = name;
        LOGGER.info("BS2 diagnostics: loading battler {} at JVM uptime={} ms", name, uptime());
    }

    static void battlerLoadFinished(String name, long started) {
        battlerLoad = null;
        LOGGER.info("BS2 diagnostics: battler {} load ended in {} ms at JVM uptime={} ms",
                name, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started), uptime());
    }

    private static void watch(Thread renderThread) {
        long reportedFrame = 0;
        long lastReport = 0;
        boolean reported = false;
        try {
            while (true) {
                Thread.sleep(POLL_MS);
                long frame = lastFrame;
                long now = System.nanoTime();
                if (reportedFrame != 0 && frame != reportedFrame) {
                    if (frame != 0) LOGGER.info("BS2 diagnostics: frames resumed at JVM uptime={} ms", uptime());
                    reportedFrame = 0;
                }
                if (frame == 0 || frame == reportedFrame || now - frame < STALL) continue;
                if (reported && now - lastReport < REPORT_INTERVAL) continue;

                // Frame events bracket GameRenderer.render; presentation, ticking and extraction are outside.
                String stage = inRender ? "inside render frame events" : "between render frame events";
                String texture = battlerLoad;
                long flash = lastRabbitFlash;
                Thread server = integratedServer;
                long[] ids = server == null
                        ? new long[] {renderThread.threadId()}
                        : new long[] {renderThread.threadId(), server.threadId()};
                ThreadInfo[] stacks = ManagementFactory.getThreadMXBean().getThreadInfo(ids, 32);
                if (frame != lastFrame) continue;
                reportedFrame = frame;
                lastReport = now;
                reported = true;
                StringBuilder dump = new StringBuilder();
                for (ThreadInfo stack : stacks) {
                    if (stack == null) continue;
                    dump.append("\n\"").append(stack.getThreadName()).append("\" ").append(stack.getThreadState());
                    for (StackTraceElement line : stack.getStackTrace()) dump.append("\n  at ").append(line);
                }
                LOGGER.warn("BS2 diagnostics: no completed frame for {} ms at JVM uptime={} ms, stage={}, "
                                + "battler load={}, last map 52 flash JVM uptime={}{}",
                        TimeUnit.NANOSECONDS.toMillis(now - frame), uptime(), stage,
                        texture == null ? "none" : texture, flash < 0 ? "unknown" : flash + " ms", dump);
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        }
    }
}
