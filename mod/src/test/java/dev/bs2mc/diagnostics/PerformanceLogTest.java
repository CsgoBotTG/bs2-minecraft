package dev.bs2mc.diagnostics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PerformanceLogTest {
    @TempDir Path logs;

    @Test
    void screenshotTagsKeepOnlyAutomaticNames() {
        for (String tag : new String[]{"2026-12-15_08.51.23", "2026-12-15_08.51.23_2", "bs2mc_step_39", "bs2mc_front", "bs2mc_side"})
            assertEquals(tag, PerformanceLog.screenshotTag(tag + ".png"));
        for (String other : new String[]{"my-profile.png", "bs2mc_step_39\nleak.png", "/home/user/bs2mc_front.png",
                "2026-12-15_08x51x23.png", "2026-12-15_08.51.23_alice.png", "bs2mc_step_39.png.bak"})
            assertEquals("custom", PerformanceLog.screenshotTag(other));
    }

    @Test
    void appendsJvmAndRestrictedResourceDetailsToTheGradleRun() throws Exception {
        Path file = logs.resolve("bs2-performance-1797270000000-0123456789ab.log");
        Files.writeString(file, "gradle_settings\n");

        Process process = launch(file.getFileName().toString(), false);
        try {
            assertTrue(process.waitFor(10, TimeUnit.SECONDS));
            assertEquals(0, process.exitValue());
        } finally {
            process.destroyForcibly();
        }

        String content = Files.readString(file);
        assertTrue(content.startsWith("gradle_settings\n"));
        assertTrue(content.contains("jvm source=gradle"));
        assertTrue(content.contains("jvm_exit dropped_events=0 resource_issues=80 suppressed_resource_issues=16"));
        assertEquals(64, content.lines().filter(line -> line.contains(" missing_audio ")).count());
        assertFalse(content.contains("local-profile"));
    }

    @Test
    void keepsTheFinalSummaryWhenTheLogReachesItsLimit() throws Exception {
        Path file = logs.resolve("bs2-performance-1797270000000-0123456789ab.log");
        Files.writeString(file, "x".repeat(1024 * 1024 - 1024) + "\n");

        Process process = launch(file.getFileName().toString(), false);
        try {
            assertTrue(process.waitFor(10, TimeUnit.SECONDS));
            assertEquals(0, process.exitValue());
        } finally {
            process.destroyForcibly();
        }

        assertTrue(Files.size(file) <= 1024 * 1024);
        String content = Files.readString(file);
        assertTrue(content.contains("log_limit reached"));
        assertTrue(content.contains("jvm_exit"));
        assertFalse(content.contains(" missing_audio "));
    }

    @Test
    void completedWritesSurviveForcedJvmExit() throws Exception {
        Process process = launch("../outside.log", true);
        Path file;
        try {
            long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
            file = null;
            while (file == null && process.isAlive() && System.nanoTime() < deadline) {
                try (var candidates = Files.list(logs)) {
                    for (Path candidate : candidates.toList()) {
                        if (Files.readString(candidate).contains("frame_stall elapsed_ms=3000")) file = candidate;
                    }
                }
                if (file == null) Thread.sleep(25);
            }
            assertTrue(file != null, "watchdog entry did not reach disk before forced exit");
        } finally {
            process.destroyForcibly();
            assertTrue(process.waitFor(5, TimeUnit.SECONDS));
        }

        assertTrue(file.getFileName().toString().startsWith("bs2-performance-"));
        assertTrue(Files.readString(file).contains("jvm source=launcher"));
        assertTrue(Files.readString(file).contains("frame_stall elapsed_ms=3000"));
        assertFalse(Files.readString(file).contains("jvm_exit"));
    }

    private Process launch(String runFile, boolean hang) throws Exception {
        Path java = Path.of(System.getProperty("java.home"), "bin", "java");
        Path mainClasses = Path.of(PerformanceLog.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        Path testClasses = Path.of(Fixture.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        return new ProcessBuilder(java.toString(), "-Dbs2mc.clientDiagnostics=true", "-Dbs2mc.performanceFile=" + runFile,
                "-cp", mainClasses + File.pathSeparator + testClasses, Fixture.class.getName(), logs.toString(),
                Boolean.toString(hang)).inheritIO().start();
    }

    public static class Fixture {
        public static void main(String[] args) throws InterruptedException {
            PerformanceLog.start(Path.of(args[0]), "test", "26.1.2", "26.1.2.130");
            if (Boolean.parseBoolean(args[1])) {
                PerformanceLog.record("frame_stall", "elapsed_ms=%d", 3000);
                Thread.sleep(30_000);
                return;
            }
            for (int i = 0; i < 80; i++) {
                PerformanceLog.resourceIssue("missing_audio", "bgm", "C:/local-profile/track-" + i);
            }
        }
    }
}
