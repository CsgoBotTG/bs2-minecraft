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
    private static final String VERSION = "BS2 tiles 2";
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

    private record Entry(Stamp source, Stamp output, int width, int height, boolean loop) {
        boolean png() { return width != 0; }

        long pixels(boolean half) {
            if (!png()) return 0;
            return half ? (long) Math.max(1, width / 2) * Math.max(1, height / 2) : (long) width * height;
        }
    }

    private record Index(boolean half, Map<String, Entry> files, boolean legacy) {}
    private record Job(String name, List<String> tiles, boolean animated) {}
    private static final long AUTO_HALF_PIXELS = 40_000_000L;
    static int edge(boolean half) { return half ? 16 : 32; }

    record Slot(String sheet, int index, int edge, int pad, boolean animated) {
        Slot(String sheet, int index, int edge, int pad) { this(sheet, index, edge, pad, false); }
        float u(float local) { return coordinate(index % SIDE, local); }
        float v(float local) { return coordinate(index / SIDE, local); }

        private float coordinate(int cell, float local) {
            int stride = edge + 2 * pad;
            // terrain.fsh samples up to 3/8 px outside the fragment with RGSS. Keep the
            // quarter-tile joins exact, including reversed UVs on the backs of free quads.
            // Mirror-padded loops already reproduce a loose sprite's full sampling footprint.
            float pixel = animated ? local * edge : Math.clamp(local * edge, 0.375F, edge - 0.375F);
            return (cell * stride + pad + pixel) / (SIDE * stride);
        }
    }
    static final int SIDE = 16;
    static final int COUNT = SIDE * SIDE;
    private final Map<String, Slot> slots = new HashMap<>();

    Map<String, Slot> layout() { return Map.copyOf(slots); }

    private Slot slot(String name) {
        return slots.get(name.endsWith(".mcmeta") ? name.substring(0, name.length() - 7) : name);
    }

    private String outputName(String name) {
        Slot slot = slot(name);
        if (slot == null) return name;
        return slot.sheet + (name.endsWith(".mcmeta") ? ".png.mcmeta" : ".png");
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
        var inspectStrips = new ArrayList<String>();
        for (String sprite : sprites) {
            if (!NAME.matcher(sprite).matches()) throw new IOException("Invalid .vox sprite: " + sprite);
            String name = sprite + ".png";
            String key = sourceName(name);
            Stamp source = sources.get(key);
            if (source == null) continue;
            Entry entry = previous.files.get(name);
            String side = name + ".mcmeta";
            Stamp meta = sources.get(key + ".mcmeta");
            Entry oldMeta = previous.files.get(side);
            boolean inspect = entry == null || !entry.source.equals(source);
            if (inspect) {
                Path png = this.maps.resolve(key);
                try (var in = Files.newInputStream(png)) {
                    int[] size = Pictures.pngSize(in.readNBytes(24));
                    if (size == null || size[0] <= 0 || size[1] <= 0) throw new IOException("Invalid PNG: " + png);
                    entry = new Entry(source, existing.get(name), size[0], size[1], false);
                    headers++;
                }
            }
            if (entry.width == 32 && entry.height == 96 && name.startsWith("t/")) {
                if (meta == null) {
                    if (entry.loop) entry = new Entry(source, entry.output, 32, 96, false);
                } else if (inspect || previous.legacy || !previous.half || oldMeta == null || !meta.equals(oldMeta.source)) {
                    inspectStrips.add(name);
                }
            }
            count++;
            pixels += entry.pixels(false);
            wanted.put(name, entry);
            if (meta != null) wanted.put(side, new Entry(meta, oldMeta == null ? existing.get(side) : oldMeta.output, 0, 0, false));
        }
        sourcePixels = pixels;
        pictures = count;
        headersRead = headers;
        half = detail.equalsIgnoreCase("half") || (!detail.equalsIgnoreCase("full") && sourcePixels > AUTO_HALF_PIXELS);
        // Full-detail packs copy strips verbatim. Keep their cold scan header-only.
        if (half) for (String name : inspectStrips) {
            Entry strip = wanted.get(name);
            long bytes = wanted.get(name + ".mcmeta").source.size;
            boolean loop = TileLoops.accepts(this.maps.resolve(sourceName(name)), bytes);
            wanted.put(name, new Entry(strip.source, strip.output, 32, 96, loop));
        }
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

    /** Only complete square sheets. Leave large pictures and the tail alone. */
    private void groupTiles(List<Job> jobs, boolean loops) {
        var names = wanted.entrySet().stream()
                .filter(e -> e.getKey().startsWith("t/") && e.getValue().width == 32 && e.getValue().height == 32
                        && !wanted.containsKey(e.getKey() + ".mcmeta"))
                .map(Map.Entry::getKey).sorted().toList();
        group(jobs, names, false);
        // A map picture not divisible by 16 limits SpriteLoader to mip 3 or below.
        if (loops && half && sourcePixels > AUTO_HALF_PIXELS && wanted.entrySet().stream().anyMatch(e ->
                e.getKey().startsWith("map") && e.getValue().png()
                && ((e.getValue().width / 2 | e.getValue().height / 2) & 15) != 0)) {
            var strips = wanted.entrySet().stream().filter(e -> e.getValue().loop).map(Map.Entry::getKey).sorted().toList();
            group(jobs, strips, true);
        }
    }

    private void group(List<Job> jobs, List<String> names, boolean animated) {
        int border = animated ? TileLoops.PAD : pad;
        for (int i = 0; i + COUNT <= names.size(); i += COUNT) {
            var members = names.subList(i, i + COUNT);
            // The order is part of the key: a newly installed map can shift every UV on this sheet.
            String sheet = (animated ? "loop_" : "sheet_p" + pad + "_") + java.util.UUID.nameUUIDFromBytes(
                    String.join("\n", members).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            String file = sheet + ".png";
            Stamp stamp = existing.remove(file);
            Stamp meta = animated ? existing.remove(file + ".mcmeta") : null;
            boolean dirty = stamp == null || previous.half != half || animated && meta == null;
            for (int j = 0; j < COUNT; j++) {
                String name = members.get(j);
                slots.put(name, new Slot(sheet, j, edge(half), border, animated));
                dirty |= changed(name, stamp);
                if (animated) dirty |= changed(name + ".mcmeta", meta);
            }
            if (dirty) jobs.add(new Job(file, members, animated));
        }
    }

    Result update(Resize resize) throws IOException {
        return update(resize, !Boolean.getBoolean("bs2mc.looseTiles"));
    }

    private boolean changed(String name, Stamp stamp) {
        Entry e = wanted.get(name);
        Entry old = previous.files.get(name);
        return stamp == null || old == null || !e.source.equals(old.source) || !stamp.equals(old.output);
    }

    Result update(Resize resize, boolean pack) throws IOException {
        return update(resize, pack, true);
    }

    Result update(Resize resize, boolean pack, boolean loops) throws IOException {
        long start = System.nanoTime();
        long pixels = 0;
        List<Job> jobs = new ArrayList<>();
        if (pack) groupTiles(jobs, loops);
        for (var pair : wanted.entrySet()) {
            String name = pair.getKey();
            Entry e = pair.getValue();
            pixels += e.pixels(half);
            Slot slot = slot(name);
            if (slot != null) {
                if (!e.png()) continue;
                int stride = slot.edge + 2 * slot.pad;
                pixels += (stride * stride - slot.edge * slot.edge) * (slot.animated ? TileLoops.FRAMES : 1);
                continue;
            }
            Stamp stamp = existing.remove(name);
            if ((!e.png() || previous.half == half) && !changed(name, stamp)) continue;
            jobs.add(new Job(name, List.of(), false));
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
        if (!jobs.isEmpty() || previous.legacy || previous.files.size() != wanted.size() || previous.half != half)
            writeIndex(jobs);
        int writes = jobs.size() + (int) jobs.stream().filter(Job::animated).count();
        return new Result(pixels, writes, existing.size(), workers, (written - start) / 1_000_000,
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
                if (job.animated) TileLoops.write(maps, job.tiles, out);
                else TilePack.writeSheet(maps, job.tiles, half, pad, out);
                continue;
            }
            Path from = maps.resolve(sourceName(job.name));
            if (half && wanted.get(job.name).png()) resize.half(from, out);
            else Files.copy(from, out, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private Index readIndex() {
        Index empty = new Index(false, Map.of(), false);
        if (!Files.isRegularFile(index)) return empty;
        try (var file = Files.newInputStream(index);
             var in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(file, 65536)))) {
            String version = in.readUTF();
            // Reuse existing PNG stamps on upgrade. Only 32 x 96 strips need classification.
            boolean old = "BS2 tiles 1".equals(version);
            if ((!old && !VERSION.equals(version)) || !maps.toString().equals(in.readUTF())) return empty;
            boolean reduced = in.readBoolean();
            Map<String, Entry> files = new HashMap<>();
            while (in.readBoolean()) {
                String key = in.readUTF();
                Entry e = new Entry(new Stamp(in.readLong(), in.readLong()), new Stamp(in.readLong(), in.readLong()),
                        in.readInt(), in.readInt(), !old && in.readBoolean());
                files.put(key, e);
            }
            // Read to EOF to validate the gzip checksum before trusting the index.
            if (in.read() == -1) return new Index(reduced, files, old);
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
            for (Job job : jobs) {
                outputs.put(job.name, new Stamp(Files.readAttributes(dir.resolve(job.name), BasicFileAttributes.class)));
                if (job.animated) {
                    String meta = job.name + ".mcmeta";
                    outputs.put(meta, new Stamp(Files.readAttributes(dir.resolve(meta), BasicFileAttributes.class)));
                }
            }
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
                    out.writeBoolean(file.loop);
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
