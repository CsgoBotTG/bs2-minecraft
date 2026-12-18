package dev.bs2mc.client;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class TileCacheTest {
    @TempDir Path temp;
    private Path maps, dir, png, meta;
    private static final Set<String> SPRITES = Set.of("t/abc", "map051_2");

    @BeforeEach void setup() throws IOException {
        maps = temp.resolve("maps");
        dir = temp.resolve("pack");
        png = Files.createDirectories(maps.resolve("tiles")).resolve("abc.png");
        meta = png.resolveSibling("abc.png.mcmeta");
        Files.write(png, header(32, 96));
        Files.writeString(meta, "animation");
        Files.write(maps.resolve("Map051_vox2.png"), header(32, 48));
    }

    // The index only needs IHDR. Substituting a resize function keeps this independent of Minecraft's native libraries.
    private static byte[] header(int width, int height) {
        return ByteBuffer.allocate(24).putLong(0x89504e470d0a1a0aL).putLong(0xd49484452L).putInt(width).putInt(height).array();
    }

    private TileCache cache(String detail) throws IOException {
        return new TileCache(maps, dir, SPRITES, detail);
    }

    private static TileCache.Result update(TileCache cache) throws IOException {
        return cache.update((source, out) -> Files.writeString(out, "reduced"));
    }

    @Test void warmStartSkipsHeadersAndWritesAndRecoversMissingOutput() throws IOException {
        TileCache first = cache("auto");
        assertFalse(first.half);
        assertEquals(2, first.headersRead);
        assertEquals(32 * (96 + 48), first.sourcePixels);
        assertEquals(3, update(first).written());
        assertEquals(-1, Files.mismatch(png, dir.resolve("t/abc.png")));
        assertEquals(-1, Files.mismatch(maps.resolve("Map051_vox2.png"), dir.resolve("map051_2.png")));
        TileCache warm = cache("full");
        assertEquals(0, warm.headersRead);
        assertEquals(first.sourcePixels, warm.sourcePixels);
        assertEquals(0, update(warm).written());
        Files.delete(dir.resolve("t/abc.png"));
        assertEquals(1, update(cache("auto")).written());
        Files.writeString(dir.resolve("map051_2.png"), "broken");
        assertEquals(1, update(cache("auto")).written());
        assertEquals(-1, Files.mismatch(maps.resolve("Map051_vox2.png"), dir.resolve("map051_2.png")));
    }

    @Test void olderReplacementAndAnimationLifetimeAreTrackedSeparately() throws IOException {
        update(cache("full"));
        Files.write(png, header(12, 14));
        Files.setLastModifiedTime(png, FileTime.fromMillis(1234567890000L));
        TileCache changed = cache("full");
        assertEquals(1, changed.headersRead);
        assertEquals(12 * 14 + 32 * 48, changed.sourcePixels);
        assertEquals(1, update(changed).written());
        assertEquals(-1, Files.mismatch(png, dir.resolve("t/abc.png")));
        Files.writeString(meta, "different");
        Files.setLastModifiedTime(meta, FileTime.fromMillis(1234567890000L));
        assertEquals(1, update(cache("full")).written());
        assertEquals("different", Files.readString(dir.resolve("t/abc.png.mcmeta")));
        Files.delete(meta);
        assertEquals(1, update(cache("full")).removed());
        assertFalse(Files.exists(dir.resolve("t/abc.png.mcmeta")));
        Files.writeString(meta, "animated");
        assertEquals(1, update(cache("full")).written());
        Files.delete(png);
        TileCache missing = cache("full");
        assertEquals(1, missing.pictures);
        assertEquals(2, update(missing).removed());
        assertEquals(1, update(new TileCache(maps, dir, Set.of(), "full")).removed());
    }

    @Test void switchingMapDirectoriesInvalidatesEvenMatchingStamps() throws IOException {
        update(cache("full"));
        Path other = temp.resolve("other");
        Path replacement = Files.createDirectories(other.resolve("tiles")).resolve("abc.png");
        Files.write(replacement, header(1, 96));
        Files.setLastModifiedTime(replacement, Files.getLastModifiedTime(png));
        TileCache next = new TileCache(other, dir, Set.of("t/abc"), "full");
        assertEquals(96, next.sourcePixels);
        assertEquals(1, update(next).written());
        assertEquals(-1, Files.mismatch(replacement, dir.resolve("t/abc.png")));
        Files.writeString(replacement, "broken");
        assertThrows(IOException.class, () -> new TileCache(other, dir, Set.of("t/abc"), "full"));
    }

    @Test void detailFollowsSourcePixelCountAndConversionDoesNotTouchMetadata() throws IOException {
        Files.write(png, header(8000, 5000));
        TileCache threshold = new TileCache(maps, dir, Set.of("t/abc"), "auto");
        assertFalse(threshold.half);
        update(threshold);
        TileCache big = cache("auto");
        assertTrue(big.half);
        TileCache.Result result = update(big);
        assertEquals(2, result.written());
        assertEquals(big.sourcePixels / 4, result.pixels());
        assertEquals("reduced", Files.readString(dir.resolve("t/abc.png")));
        assertEquals("animation", Files.readString(dir.resolve("t/abc.png.mcmeta")));
        assertEquals(0, update(cache("half")).written());
        assertEquals(2, update(cache("full")).written());
        assertEquals(-1, Files.mismatch(png, dir.resolve("t/abc.png")));
    }

    @Test void badIndexRebuildsAndFailedConversionDoesNotPublish() throws IOException {
        update(cache("full"));
        Path index = dir.resolve("index.bin");
        byte[] before = Files.readAllBytes(index);
        assertThrows(IOException.class, () -> cache("half").update((source, out) -> {
            Files.writeString(out, "partial");
            throw new IOException("interrupted");
        }));
        assertArrayEquals(before, Files.readAllBytes(index));
        assertEquals(1, update(cache("full")).written());
        before[before.length - 1] ^= 1;
        Files.write(index, before);
        assertEquals(3, update(cache("full")).written());
        assertEquals(0, update(cache("full")).written());
    }

    @Test void batchCompletesBeforePublishingAndCannotEscapeThePack() throws IOException {
        var names = new HashSet<String>();
        for (int i = 0; i < 80; i++) {
            names.add("t/" + i);
            Files.write(maps.resolve("tiles/" + i + ".png"), header(1, 3));
        }
        var result = update(new TileCache(maps, dir, names, "half"));
        assertEquals(80, result.written());
        assertEquals(80, result.pixels());
        for (String name : names) assertEquals("reduced", Files.readString(dir.resolve(name + ".png")));
        assertEquals(0, update(new TileCache(maps, dir, names, "half")).written());
        assertThrows(IOException.class, () -> new TileCache(maps, dir, Set.of("t/../../other"), "full"));
    }

    @Test void packedEdgesKeepLinearSamplesInOneTileThroughSupportedMip() {
        for (int edge : new int[] {16, 32}) for (int pad : new int[] {2, 4}) {
            int stride = edge + 2 * pad, size = TileCache.SIDE * stride;
            for (int index = 0; index < TileCache.COUNT; index++) {
                var slot = new TileCache.Slot("sheet", index, edge, pad);
                for (boolean horizontal : new boolean[] {false, true}) {
                    int origin = (horizontal ? index % TileCache.SIDE : index / TileCache.SIDE) * stride;
                    float low = (horizontal ? slot.u(0) : slot.v(0)) * size;
                    float high = (horizontal ? slot.u(1) : slot.v(1)) * size;
                    float middle = (horizontal ? slot.u(.5F) : slot.v(.5F)) * size;
                    assertEquals(origin + stride / 2F, middle, .0001F);
                    for (int scale = 1; scale <= pad * 2; scale *= 2) {
                        assertEquals(0, origin % scale);
                        // Extreme RGSS taps must stay between the first and last texel centres.
                        assertTrue(low - .375F >= origin + scale / 2F - .0001F);
                        assertTrue(high + .375F <= origin + stride - scale / 2F + .0001F);
                    }
                }
            }
        }
    }

    @Test void sheetsPreservePixelsAndInvalidateOnlyAffectedOutputs() throws IOException {
        var names = new HashSet<String>();
        var image = new java.awt.image.BufferedImage(32, 32, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < TileCache.COUNT + 1; i++) {
            String id = "tile" + (1000 + i);
            names.add("t/" + id);
            image.setRGB(0, 0, 0xff000000 | i);
            image.setRGB(31, 31, 0xff123456);
            javax.imageio.ImageIO.write(image, "png", maps.resolve("tiles/" + id + ".png").toFile());
        }
        var first = new TileCache(maps, dir, names, "full");
        var written = first.update((a, b) -> fail(), true);
        assertEquals(2, written.written());
        assertEquals(640 * 640 + 32 * 32, written.pixels());
        var layout = first.layout();
        assertEquals(TileCache.COUNT, layout.size());
        assertFalse(layout.containsKey("t/tile1256.png"));
        Path page = dir.resolve(layout.get("t/tile1000.png").sheet() + ".png");
        var pixels = javax.imageio.ImageIO.read(page.toFile());
        for (int i = 0; i < TileCache.COUNT; i++) {
            var slot = layout.get("t/tile" + (1000 + i) + ".png");
            assertEquals(0xff000000 | i, pixels.getRGB((int)(slot.u(0) * pixels.getWidth()), (int)(slot.v(0) * pixels.getHeight())));
            assertEquals(0xff123456, pixels.getRGB((int)(slot.u(1) * pixels.getWidth()), (int)(slot.v(1) * pixels.getHeight())));
            int x = i % 16 * 40, y = i / 16 * 40;
            assertEquals(0xff000000 | i, pixels.getRGB(x, y));
            assertEquals(0xff123456, pixels.getRGB(x + 39, y + 39));
            assertEquals(0, pixels.getRGB(x + 39, y));
        }
        var warm = new TileCache(maps, dir, names, "full");
        assertEquals(0, warm.headersRead);
        assertEquals(0, warm.update((a, b) -> fail(), true).written());
        assertEquals(layout, warm.layout());
        Files.writeString(page, "broken");
        assertEquals(1, new TileCache(maps, dir, names, "full").update((a, b) -> fail(), true).written());
        Files.setLastModifiedTime(maps.resolve("tiles/tile1020.png"), FileTime.fromMillis(12345678));
        assertEquals(1, new TileCache(maps, dir, names, "full").update((a, b) -> fail(), true).written());

        var half = new TileCache(maps, dir, names, "half");
        assertEquals(2, half.update((a, b) -> Files.writeString(b, "reduced"), true).written());
        var smaller = javax.imageio.ImageIO.read(page.toFile());
        assertEquals(384, smaller.getWidth());
        assertEquals(0x3f123456, smaller.getRGB(383, 383));
        for (int i = 0; i < TileCache.COUNT; i++) {
            int x = i % 16 * 24, y = i / 16 * 24;
            assertEquals(0x3f000000 | i, smaller.getRGB(x, y));
            assertEquals(0x3f123456, smaller.getRGB(x + 23, y + 23));
            assertEquals(0, smaller.getRGB(x, y + 23));
        }

        // A map outside the sheet can change padding without changing detail or membership.
        var large = new HashSet<>(names);
        large.add("map051_2");
        Files.write(maps.resolve("Map051_vox2.png"), header(8000, 5000));
        var compact = new TileCache(maps, dir, large, "half");
        assertEquals(2, compact.update((a, b) -> Files.writeString(b, "reduced"), true).written());
        var slot = compact.layout().get("t/tile1000.png");
        assertEquals(2, slot.pad());
        assertFalse(Files.exists(page));
        var trimmed = javax.imageio.ImageIO.read(dir.resolve(slot.sheet() + ".png").toFile());
        assertEquals(320, trimmed.getWidth());
        assertEquals(0x3f123456, trimmed.getRGB(319, 319));
        assertEquals(0, new TileCache(maps, dir, large, "auto").update((a, b) -> fail(), true).written());
        assertEquals(1, new TileCache(maps, dir, names, "half").update((a, b) -> fail(), true).written());
        assertTrue(Files.exists(page));

        Files.writeString(maps.resolve("tiles/tile1000.png.mcmeta"), "animation");
        var animated = new TileCache(maps, dir, names, "full");
        assertEquals(3, animated.update((a, b) -> fail(), true).written());
        assertFalse(animated.layout().containsKey("t/tile1000.png"));
        assertTrue(Files.exists(dir.resolve("t/tile1000.png.mcmeta")));
        assertFalse(Files.exists(page));
        var loose = new TileCache(maps, dir, names, "full");
        assertEquals(TileCache.COUNT, loose.update((a, b) -> fail(), false).written());
        assertTrue(loose.layout().isEmpty());
    }
}
