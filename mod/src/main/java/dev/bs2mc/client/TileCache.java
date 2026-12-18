package dev.bs2mc.client;

import dev.bs2mc.data.Pictures;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** An index of PNG dimensions and file stamps. Minecraft still reads the pack itself to stitch the atlas. */
final class TileCache {
    private static final String VERSION = "BS2 tiles 1";
    private static final Pattern NAME = Pattern.compile("t/[a-z0-9_]+|map[0-9]{3}_[0-9]");

    @FunctionalInterface
    interface Resize {
        void half(Path from, Path to) throws IOException;
    }

    private record Stamp(long size, long modified) {
        Stamp(BasicFileAttributes attr) {
            this(attr.size(), attr.lastModifiedTime().to(TimeUnit.NANOSECONDS));
        }
    }

    private record Entry(Stamp source, Stamp output, int width, int height) {
        boolean png() { return width != 0; }

        long pixels(boolean half) {
            if (!png()) return 0;
            return half ? (long) Math.max(1, width / 2) * Math.max(1, height / 2) : (long) width * height;
        }
    }

    private record Index(boolean half, Map<String, Entry> files) {}
    private record Job(String name, List<String> tiles) {}
    private static final long AUTO_HALF_PIXELS = 40_000_000L;
    static int edge(boolean half) { return half ? 16 : 32; }

    record Slot(String sheet, int index, int edge, int pad) {
        float u(float local) { return coordinate(index % SIDE, local); }
        float v(float local) { return coordinate(index / SIDE, local); }

        private float coordinate(int cell, float local) {
            int stride = edge + 2 * pad;
            // terrain.fsh samples up to 3/8 px outside the fragment with RGSS. Keep the
            // quarter-tile joins exact, including reversed UVs on the backs of free quads.
            float pixel = Math.clamp(local * edge, 0.375F, edge - 0.375F);
            return (cell * stride + pad + pixel) / (SIDE * stride);
        }
    }
    static final int SIDE = 16;
    static final int COUNT = SIDE * SIDE;
    private final Map<String, Slot> slots = new HashMap<>();

    Map<String, Slot> layout() { return Map.copyOf(slots); }

    private String outputName(String name) {
        Slot slot = slots.get(name);
        return slot == null ? name : slot.sheet + ".png";
    }
    record Result(long pixels, int written, int removed, int workers, long writeMs, long cleanupMs) {}

    private final Path maps;
    private final Path dir;
    private final Path index;
    private final Map<String, Entry> wanted = new HashMap<>();
    private final Map<String, Stamp> existing = new HashMap<>();
    private final Index previous;
    final long scanMs, headersMs;
    final boolean half;
    private final int pad;
    final long sourcePixels;
    final int pictures, headersRead;

    TileCache(Path maps, Path dir, Set<String> sprites, String detail) throws IOException {
        long start = System.nanoTime();
        this.maps = Files.isDirectory(maps) ? maps.toRealPath() : maps.toAbsolutePath().normalize();
        this.dir = dir;
        index = dir.resolve("index.bin");
        Files.createDirectories(dir.resolve("t"));
        previous = readIndex();
        Map<String, Stamp> sources = new HashMap<>();
        scan(this.maps, "", sources);
        scan(this.maps.resolve("tiles"), "tiles/", sources);
        scan(dir, "", existing);
        scan(dir.resolve("t"), "t/", existing);
        long scanned = System.nanoTime();
        int count = 0, headers = 0;
        long pixels = 0;
        for (String sprite : sprites) {
            if (!NAME.matcher(sprite).matches()) throw new IOException("Invalid .vox sprite: " + sprite);
            String name = sprite + ".png";
            String key = sourceName(name);
            Stamp source = sources.get(key);
            if (source == null) continue;
            Entry entry = previous.files.get(name);
            if (entry == null || !entry.source.equals(source)) {
                Path png = this.maps.resolve(key);
                try (var in = Files.newInputStream(png)) {
                    int[] size = Pictures.pngSize(in.readNBytes(24));
                    if (size == null || size[0] <= 0 || size[1] <= 0) throw new IOException("Invalid PNG: " + png);
                    entry = new Entry(source, existing.get(name), size[0], size[1]);
                    headers++;
                }
            }
            count++;
            pixels += entry.pixels(false);
            wanted.put(name, entry);
            Stamp meta = sources.get(key + ".mcmeta");
            if (meta != null) {
                String side = name + ".mcmeta";
                wanted.put(side, new Entry(meta, existing.get(side), 0, 0));
            }
        }
        sourcePixels = pixels;
        pictures = count;
        headersRead = headers;
        half = detail.equalsIgnoreCase("half") || (!detail.equalsIgnoreCase("full") && sourcePixels > AUTO_HALF_PIXELS);
        // mapgen/common.js repeats the edge of each tile. Four pixels protect mip 3.
        // On large half-detail packs limit this to mip 2 to avoid doubling the block atlas.
        pad = half && sourcePixels > AUTO_HALF_PIXELS ? 2 : 4;
        scanMs = (scanned - start) / 1_000_000;
        headersMs = (System.nanoTime() - scanned) / 1_000_000;
    }

    /** Source names differ from the pack's lower-case resource paths. */
    static String sourceName(String name) {
        return name.startsWith("t/") ? "tiles/" + name.substring(2) : "Map" + name.substring(3, 6) + "_vox" + name.substring(7);
    }

    // On Windows a directory listing already supplies size and last-write time. Don't stat each file again.
    private static void scan(Path root, String prefix, Map<String, Stamp> stamps) throws IOException {
        if (!Files.isDirectory(root)) return;
        Files.walkFileTree(root.toRealPath(), Set.of(), 1, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attr) {
                String name = file.getFileName().toString();
                if (attr.isRegularFile() && (name.endsWith(".png") || name.endsWith(".png.mcmeta")))
                    stamps.put(prefix + name, new Stamp(attr));
                return FileVisitResult.CONTINUE;
            }
        });
    }

    /** Only complete square sheets. Leave animation strips, large pictures and the tail alone. */
    private void groupTiles(List<Job> jobs) {
        var names = wanted.entrySet().stream()
                .filter(e -> e.getKey().startsWith("t/") && e.getValue().width == 32 && e.getValue().height == 32
                        && !wanted.containsKey(e.getKey() + ".mcmeta"))
                .map(Map.Entry::getKey).sorted().toList();
        for (int i = 0; i + COUNT <= names.size(); i += COUNT) {
            var members = names.subList(i, i + COUNT);
            // The order is part of the key: a newly installed map can shift every UV on this sheet.
            String sheet = "sheet_p" + pad + "_" + java.util.UUID.nameUUIDFromBytes(
                    String.join("\n", members).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            String file = sheet + ".png";
            Stamp stamp = existing.remove(file);
            boolean dirty = stamp == null || previous.half != half;
            for (int j = 0; j < COUNT; j++) {
                String name = members.get(j);
                slots.put(name, new Slot(sheet, j, edge(half), pad));
                Entry e = wanted.get(name);
                dirty |= !e.equals(previous.files.get(name)) || !java.util.Objects.equals(e.output, stamp);
            }
            if (dirty) jobs.add(new Job(file, members));
        }
    }

    Result update(Resize resize) throws IOException {
        return update(resize, !Boolean.getBoolean("bs2mc.looseTiles"));
    }

    Result update(Resize resize, boolean pack) throws IOException {
        long start = System.nanoTime();
        long pixels = 0;
        List<Job> jobs = new ArrayList<>();
        if (pack) groupTiles(jobs);
        for (var pair : wanted.entrySet()) {
            String name = pair.getKey();
            Entry e = pair.getValue();
            pixels += e.pixels(half);
            Slot slot = slots.get(name);
            if (slot != null) {
                int stride = slot.edge + 2 * pad;
                pixels += stride * stride - slot.edge * slot.edge;
                continue;
            }
            Stamp stamp = existing.remove(name);
            if ((!e.png() || previous.half == half) && e.equals(previous.files.get(name))
                    && e.output.equals(stamp)) continue;
            jobs.add(new Job(name, List.of()));
        }
        // Each sheet job already decodes COUNT tiles, even if only a few sheets changed.
        boolean parallel = jobs.size() >= 64 || jobs.stream().anyMatch(job -> !job.tiles.isEmpty());
        int workers = Math.min(jobs.size(), parallel ? Math.min(4, Runtime.getRuntime().availableProcessors()) : 1);
        if (workers == 1) copy(jobs, 0, 1, resize);
        if (workers > 1) copyParallel(jobs, workers, resize);
        long written = System.nanoTime();
        for (String stale : existing.keySet()) Files.deleteIfExists(dir.resolve(stale));
        Path mark = dir.resolve("detail.txt");
        String detail = half ? "half" : "full";
        if (!Files.exists(mark) || !Files.readString(mark).equals(detail)) Files.writeString(mark, detail);
        if (!jobs.isEmpty() || previous.files.size() != wanted.size() || previous.half != half)
            writeIndex(jobs);
        return new Result(pixels, jobs.size(), existing.size(), workers, (written - start) / 1_000_000,
                (System.nanoTime() - written) / 1_000_000);
    }

    // Only the changed pictures need decoding. Each worker owns its image; no GPU or world access.
    private void copyParallel(List<Job> jobs, int workers, Resize resize) throws IOException {
        try (var pool = Executors.newFixedThreadPool(workers)) {
            List<Future<Void>> tasks = new ArrayList<>();
            for (int i = 0; i < workers; i++) {
                int offset = i;
                tasks.add(pool.submit(() -> {
                    copy(jobs, offset, workers, resize);
                    return null;
                }));
            }
            for (var task : tasks) task.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted preparing tile pack", e);
        } catch (ExecutionException e) {
            throw new IOException("Failed preparing tile pack", e.getCause());
        }
    }

    private void copy(List<Job> jobs, int offset, int workers, Resize resize) throws IOException {
        for (int i = offset; i < jobs.size(); i += workers) {
            Job job = jobs.get(i);
            Path out = dir.resolve(job.name);
            if (!job.tiles.isEmpty()) {
                TilePack.writeSheet(maps, job.tiles, half, pad, out);
                continue;
            }
            Path from = maps.resolve(sourceName(job.name));
            if (half && wanted.get(job.name).png()) resize.half(from, out);
            else Files.copy(from, out, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private Index readIndex() {
        Index empty = new Index(false, Map.of());
        if (!Files.isRegularFile(index)) return empty;
        try (var file = Files.newInputStream(index);
             var in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(file, 65536)))) {
            if (!VERSION.equals(in.readUTF()) || !maps.toString().equals(in.readUTF())) return empty;
            boolean reduced = in.readBoolean();
            Map<String, Entry> files = new HashMap<>();
            while (in.readBoolean()) {
                String key = in.readUTF();
                files.put(key, new Entry(new Stamp(in.readLong(), in.readLong()), new Stamp(in.readLong(), in.readLong()),
                        in.readInt(), in.readInt()));
            }
            // Read to EOF to validate the gzip checksum before trusting the index.
            if (in.read() == -1) return new Index(reduced, files);
        } catch (IOException ignored) {
            // A stale or incomplete cache is rebuilt from the exported files.
        }
        return empty;
    }

    private void writeIndex(List<Job> jobs) throws IOException {
        Map<String, Stamp> outputs = new HashMap<>();
        if (jobs.size() > wanted.size() / 4) {
            scan(dir, "", outputs);
            scan(dir.resolve("t"), "t/", outputs);
        } else {
            for (Job job : jobs)
                outputs.put(job.name, new Stamp(Files.readAttributes(dir.resolve(job.name), BasicFileAttributes.class)));
        }
        Path tmp = Files.createTempFile(dir, "index-", ".tmp");
        try {
            try (var stream = Files.newOutputStream(tmp);
                 var out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(stream, 65536)))) {
                out.writeUTF(VERSION);
                out.writeUTF(maps.toString());
                out.writeBoolean(half);
                for (var pair : wanted.entrySet()) {
                    String name = pair.getKey();
                    Entry file = pair.getValue();
                    Stamp stamp = outputs.getOrDefault(outputName(name), file.output);
                    if (stamp == null) throw new IOException("Tile pack file missing: " + name);
                    out.writeBoolean(true);
                    out.writeUTF(name);
                    out.writeLong(file.source.size);
                    out.writeLong(file.source.modified);
                    out.writeLong(stamp.size);
                    out.writeLong(stamp.modified);
                    out.writeInt(file.width);
                    out.writeInt(file.height);
                }
                out.writeBoolean(false);
            }
            try {
                Files.move(tmp, index, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, index, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
