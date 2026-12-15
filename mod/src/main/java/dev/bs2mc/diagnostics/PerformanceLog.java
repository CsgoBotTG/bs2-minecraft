package dev.bs2mc.diagnostics;

import com.sun.management.OperatingSystemMXBean;
import java.io.BufferedWriter;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.Comparator;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

/** Only explicitly selected diagnostics go here. Never copy general log messages or exception text. */
public final class PerformanceLog {
    public static final boolean ENABLED = Boolean.getBoolean("bs2mc.clientDiagnostics");
    private static final long MAX_BYTES = 1024 * 1024;
    private static final int SUMMARY_RESERVE = 1024;
    private static final int KEEP_RUNS = 8;
    private static final Pattern NAME = Pattern.compile("bs2-performance-[0-9]{13}-[0-9a-f]{12}\\.log");
    private static volatile PerformanceLog instance;

    private record Entry(String line, boolean summary) {}

    private final Path file;
    private final ArrayBlockingQueue<Entry> pending = new ArrayBlockingQueue<>(256);
    private final AtomicInteger dropped = new AtomicInteger();
    private final AtomicInteger resourceIssues = new AtomicInteger();
    private final Thread writer;
    private volatile boolean closing;

    private PerformanceLog(Path file) {
        this.file = file;
        writer = Thread.ofPlatform().daemon().name("BS2 performance writer").unstarted(this::write);
    }

    public static synchronized void start(Path directory, String modVersion, String minecraft, String neoForge) {
        if (!ENABLED || instance != null) return;
        String name = System.getProperty("bs2mc.performanceFile", "");
        boolean fromGradle = NAME.matcher(name).matches();
        if (!fromGradle) {
            String id = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
            name = "bs2-performance-" + System.currentTimeMillis() + "-" + id + ".log";
        }
        PerformanceLog log = new PerformanceLog(directory.resolve(name));
        instance = log;
        log.writer.start();
        Runtime.getRuntime().addShutdownHook(new Thread(log::close, "BS2 performance shutdown"));

        var runtime = ManagementFactory.getRuntimeMXBean();
        var os = ManagementFactory.getOperatingSystemMXBean();
        long physicalBytes = os instanceof OperatingSystemMXBean bean ? bean.getTotalMemorySize() : -1;
        long availableBytes = os instanceof OperatingSystemMXBean bean ? bean.getFreeMemorySize() : -1;
        String source = fromGradle ? "gradle" : Boolean.getBoolean("bs2mc.diagnosticsFromGradle") ? "gradle_jvm_only" : "launcher";
        log.event("jvm", "source=%s started=%s java=%s mod=%s minecraft=%s neoforge=%s os=%s arch=%s cpus=%d ramMiB=%d availableMiB=%d maxHeapMiB=%d",
                source, Instant.ofEpochMilli(runtime.getStartTime()),
                safe(System.getProperty("java.version")), safe(modVersion), safe(minecraft), safe(neoForge),
                safe(os.getName()), safe(os.getArch()), os.getAvailableProcessors(), mib(physicalBytes), mib(availableBytes),
                mib(Runtime.getRuntime().maxMemory()));
    }

    public static boolean active() {
        return instance != null;
    }

    /** Fields are supplied by the caller and must contain only known identifiers or numeric data. */
    public static void record(String event, String details, Object... args) {
        PerformanceLog log = instance;
        if (log != null && !log.closing) log.event(event, details, args);
    }

    public static void resourceIssue(String event, String category, String key) {
        PerformanceLog log = instance;
        if (log != null && !log.closing && log.resourceIssues.incrementAndGet() <= 64) {
            log.event(event, "category=%s key=%08x", safe(category), key.hashCode());
        }
    }

    public static long mib(long bytes) {
        return bytes < 0 ? -1 : bytes / (1024 * 1024);
    }

    /** Only Minecraft's automatic timestamp and the fixed DevShot labels may enter a shareable log. */
    public static String screenshotTag(String filename) {
        if (filename.matches("(?:[0-9]{4}-[0-9]{2}-[0-9]{2}_[0-9]{2}\\.[0-9]{2}\\.[0-9]{2}(?:_[0-9]{1,6})?"
                + "|bs2mc_(?:front|side|step_[0-9]{1,6}))\\.png")) return filename.substring(0, filename.length() - 4);
        return "custom";
    }

    private static String safe(String value) {
        if (value == null) return "unknown";
        return value.replaceAll("[^A-Za-z0-9 ._()+/-]", "_");
    }

    private void event(String event, String details, Object... args) {
        long elapsed = ManagementFactory.getRuntimeMXBean().getUptime();
        String suffix = details.isEmpty() ? "" : " " + String.format(java.util.Locale.ROOT, details, args);
        boolean summary = event.equals("client_summary") || event.equals("jvm_exit");
        Entry entry = new Entry(Instant.now() + " jvm_ms=" + elapsed + " " + event + suffix, summary);
        if (!pending.offer(entry)) dropped.incrementAndGet();
    }

    private void write() {
        try {
            Files.createDirectories(file.getParent());
            long bytes = Files.exists(file) ? Files.size(file) : 0;
            try (BufferedWriter output = Files.newBufferedWriter(file, StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
                prune();
                boolean capReached = false;
                while (!closing || !pending.isEmpty()) {
                    Entry entry = pending.poll(200, TimeUnit.MILLISECONDS);
                    if (entry == null) continue;
                    int length = entry.line().getBytes(StandardCharsets.UTF_8).length + 1;
                    if (!entry.summary() && (capReached || bytes + length > MAX_BYTES - SUMMARY_RESERVE)) {
                        if (!capReached) {
                            String mark = Instant.now() + " log_limit reached\n";
                            output.write(mark);
                            output.flush();
                            bytes += mark.getBytes(StandardCharsets.UTF_8).length;
                            capReached = true;
                        }
                        continue;
                    }
                    if (bytes + length > MAX_BYTES) continue;
                    output.write(entry.line());
                    output.write('\n');
                    output.flush();
                    bytes += length;
                }
            }
        } catch (IOException | SecurityException e) {
            System.getLogger(PerformanceLog.class.getName()).log(System.Logger.Level.WARNING,
                    "BS2 performance log could not be written (" + e.getClass().getSimpleName() + ")");
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        }
    }

    private void prune() {
        long cutoff = System.currentTimeMillis() - TimeUnit.HOURS.toMillis(2);
        try (var files = Files.list(file.getParent())) {
            for (Path old : files.filter(path -> NAME.matcher(path.getFileName().toString()).matches())
                    .sorted(Comparator.reverseOrder()).skip(KEEP_RUNS).toList()) {
                // A concurrent client may still have the file open. Leave recent runs alone.
                if (Files.getLastModifiedTime(old).toMillis() < cutoff) Files.deleteIfExists(old);
            }
        } catch (IOException | SecurityException ignored) {
            // Diagnostics must stay usable even if an old file cannot be removed.
        }
    }

    private void close() {
        event("jvm_exit", "dropped_events=%d resource_issues=%d suppressed_resource_issues=%d",
                dropped.get(), resourceIssues.get(), Math.max(0, resourceIssues.get() - 64));
        closing = true;
        try {
            writer.join(2000);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        }
    }
}
