package dev.bs2mc.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

/** A1 water and waterfall cycles from voxelize-map.mjs. Three square frames, in lockstep. */
final class TileLoops {
    static final int EDGE = 16, PAD = 8, FRAMES = 3;
    private static final byte[] METADATA = "{\"animation\":{\"frametime\":10}}".getBytes(StandardCharsets.US_ASCII);

    private TileLoops() {}

    // SpriteContents applies a per-image coverage correction to cutouts. Keep these separate.
    static boolean accepts(Path png, long metadataSize) throws IOException {
        if (metadataSize != METADATA.length
                || !Arrays.equals(METADATA, Files.readAllBytes(png.resolveSibling(png.getFileName() + ".mcmeta")))) return false;
        try (var img = NativeImage.read(Files.readAllBytes(png))) {
            return !img.computeTransparency().hasTransparent();
        }
    }

    /** The caller only groups half-size packs limited to mip 3. Mirroring the outer eight pixels
     * reproduces clamp-to-edge at every mip level, including the corners of a frame. */
    static void write(Path maps, List<String> tiles, Path out) throws IOException {
        int stride = EDGE + 2 * PAD;
        int size = stride * TileCache.SIDE;
        try (var strip = new NativeImage(EDGE, EDGE * FRAMES, false);
             var sheet = new NativeImage(size, size * FRAMES, false)) {
            for (int i = 0; i < tiles.size(); i++) {
                Path png = maps.resolve(TileCache.sourceName(tiles.get(i)));
                try (var img = NativeImage.read(Files.readAllBytes(png))) {
                    if (img.getWidth() != EDGE * 2 || img.getHeight() != EDGE * FRAMES * 2)
                        throw new IOException("Tile changed: " + png);
                    TilePack.downsample(img, strip, 0, 0, EDGE, EDGE * FRAMES);
                }
                int x = i % TileCache.SIDE * stride + PAD;
                for (int f = 0; f < FRAMES; f++) {
                    int y = f * size + i / TileCache.SIDE * stride + PAD;
                    strip.copyRect(sheet, 0, f * EDGE, x, y, EDGE, EDGE, false, false);
                    sheet.copyRect(x, y, -PAD, 0, PAD, EDGE, true, false);
                    sheet.copyRect(x + EDGE - PAD, y, PAD, 0, PAD, EDGE, true, false);
                    sheet.copyRect(x - PAD, y, 0, -PAD, stride, PAD, false, true);
                    sheet.copyRect(x - PAD, y + EDGE - PAD, 0, PAD, stride, PAD, false, true);
                }
            }
            sheet.writeToFile(out);
        }
        Files.write(out.resolveSibling(out.getFileName() + ".mcmeta"), METADATA);
    }
}
