package dev.bs2mc.client;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.HashSet;
import java.util.Set;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class TileLoopsTest {
    private static final String CYCLE = "{\"animation\":{\"frametime\":10}}";
    private static final TileCache.Resize LOOSE = (source, dest) -> Files.writeString(dest, "loose");

    private static int pixel(int i, int frame, int x, int y) {
        return 0xff000000 | i << 16 | (frame * 32 + x) << 8 | y;
    }

    private static void write(Path file, int i, boolean cutout) throws IOException {
        var image = new BufferedImage(32, 96, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 96; y++) for (int x = 0; x < 32; x++)
            image.setRGB(x, y, pixel(i, y / 32, x / 2, y / 2 % 16));
        if (cutout) image.setRGB(0, 0, 0);
        ImageIO.write(image, "png", file.toFile());
        Files.setLastModifiedTime(file, FileTime.fromMillis(cutout ? 1234567000000L : 1234567890000L));
    }

    private static void header(Path file, int w, int h) throws IOException {
        Files.write(file, ByteBuffer.allocate(24).putLong(0x89504e470d0a1a0aL)
                .putLong(0xd49484452L).putInt(w).putInt(h).array());
        Files.setLastModifiedTime(file, FileTime.fromMillis(h * 1000L));
    }

    @Test void smallPackCopiesStripsWithoutDecodingTheirPixels(@TempDir Path temp) throws IOException {
        Path maps = temp.resolve("maps"), pack = temp.resolve("pack");
        Path png = Files.createDirectories(maps.resolve("tiles")).resolve("a.png");
        // A header suffices for the cache. Only Minecraft will decode the copied image.
        header(png, 32, 96);
        Files.writeString(png.resolveSibling("a.png.mcmeta"), CYCLE);
        var cache = new TileCache(maps, pack, Set.of("t/a"), "auto");
        assertEquals(2, cache.update(LOOSE, true).written());
        assertEquals(-1, Files.mismatch(png, pack.resolve("t/a.png")));
    }

    @Test void packsOnlyMatchingCyclesAndPreservesThreeFramesAcrossReloads(@TempDir Path temp) throws IOException {
        Path maps = temp.resolve("maps"), pack = temp.resolve("pack");
        Path tiles = Files.createDirectories(maps.resolve("tiles"));
        Path large = maps.resolve("Map161_vox2.png");
        header(large, 8000, 5008); // half size 4000 x 2504, so the atlas uses at most mip 3
        Set<String> names = new HashSet<>();
        names.add("map161_2");
        for (int i = 0; i < TileCache.COUNT; i++) {
            String id = "tile" + (1000 + i);
            names.add("t/" + id);
            write(tiles.resolve(id + ".png"), i, false);
            Files.writeString(tiles.resolve(id + ".png.mcmeta"), CYCLE);
        }
        var first = new TileCache(maps, pack, names, "auto");
        var result = first.update(LOOSE, true);
        assertEquals(3, result.written());
        assertEquals(4000 * 2504 + 3 * 512 * 512, result.pixels());
        var layout = first.layout();
        assertEquals(TileCache.COUNT, layout.size());
        String sheet = layout.get("t/tile1000.png").sheet();
        var png = ImageIO.read(pack.resolve(sheet + ".png").toFile());
        var meta = pack.resolve(sheet + ".png.mcmeta");
        assertEquals(CYCLE, Files.readString(meta));
        assertEquals(512, png.getWidth());
        assertEquals(1536, png.getHeight());
        for (int i = 0; i < TileCache.COUNT; i++) {
            var slot = layout.get("t/tile" + (1000 + i) + ".png");
            assertTrue(slot.animated());
            int x = i % 16 * 32 + 8, y = i / 16 * 32 + 8;
            assertEquals(x, slot.u(0) * 512);
            assertEquals(y + 16, slot.v(1) * 512);
            for (int frame = 0; frame < 3; frame++) {
                int row = y + frame * 512;
                assertEquals(pixel(i, frame, 0, 0), png.getRGB(x, row));
                assertEquals(pixel(i, frame, 15, 15), png.getRGB(x + 15, row + 15));
                assertEquals(pixel(i, frame, 7, 8), png.getRGB(x - 8, row + 23));
                assertEquals(pixel(i, frame, 8, 7), png.getRGB(x + 23, row - 8));
            }
        }
        var warm = new TileCache(maps, pack, names, "auto");
        assertEquals(0, warm.headersRead);
        assertEquals(0, warm.update(LOOSE, true).written());
        assertEquals(layout, warm.layout());
        Files.delete(meta);
        assertEquals(2, new TileCache(maps, pack, names, "half").update(LOOSE, true).written());
        assertEquals(CYCLE, Files.readString(meta));

        Path custom = tiles.resolve("tile1000.png.mcmeta");
        Files.writeString(custom, CYCLE.replace("10", "11"));
        Files.setLastModifiedTime(custom, FileTime.fromMillis(1234567890000L));
        var changed = new TileCache(maps, pack, names, "half");
        changed.update(LOOSE, true);
        assertTrue(changed.layout().isEmpty());
        assertFalse(Files.exists(meta));
        assertEquals(Files.readString(custom), Files.readString(pack.resolve("t/tile1000.png.mcmeta")));
        Files.writeString(custom, CYCLE);
        write(tiles.resolve("tile1001.png"), 1, true);
        var cutout = new TileCache(maps, pack, names, "half");
        cutout.update(LOOSE, true);
        assertTrue(cutout.layout().isEmpty());
        write(tiles.resolve("tile1001.png"), 1, false);
        header(large, 8000, 5024); // mip 4 can now be sampled
        var mip4 = new TileCache(maps, pack, names, "half");
        mip4.update(LOOSE, true);
        assertTrue(mip4.layout().isEmpty());
        header(large, 8000, 5008);
        var anisotropic = new TileCache(maps, pack, names, "half");
        anisotropic.update(LOOSE, true, false);
        assertTrue(anisotropic.layout().isEmpty());
        var restored = new TileCache(maps, pack, names, "half");
        restored.update(LOOSE, true);
        assertEquals(layout, restored.layout());

        var loose = new TileCache(maps, pack, names, "half");
        var unpacked = loose.update(LOOSE, false);
        assertEquals(2 * TileCache.COUNT, unpacked.written());
        assertEquals(2, unpacked.removed());
        assertTrue(loose.layout().isEmpty());
        assertFalse(Files.exists(meta));
        assertEquals(CYCLE, Files.readString(pack.resolve("t/tile1000.png.mcmeta")));
    }
}
