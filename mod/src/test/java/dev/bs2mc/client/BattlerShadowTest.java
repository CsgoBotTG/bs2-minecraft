package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class BattlerShadowTest {
    private static final Path DIR = Path.of(System.getProperty("bs2mc.gameDir", ""), "Graphics/Battlers");

    @Test void groundEnemiesStandOnTheirLowestVisiblePixel() throws IOException {
        check("9", 164, 147);
        check("93", 241, 227);
        check("97-1", 133, 132);
        check("101", 176, 163);
        check("148", 135, 133);
    }

    @Test void flyingEnemiesKeepTheirAltitudeWithoutAnUprightShadow() throws IOException {
        check("12", 221, 233);
        check("52", 187, 203);
        check("117", 210, 240);
        check("123-4", 197, 215);
        check("170", 212, 231);
        check("BOSS13", 206, 230);
        check("ブラックウェル", 243, 275);
        check("シビメット ", 274, 285);
        check("シビメット２ ", 274, 285);
    }

    @Test void floorMatteCanTouchBootsClawsAndWeaponsWithoutRemovingThem() throws IOException {
        contact("4", 827, 183);
        contact("7", 854, 225);
        contact("8", 1258, 252);
        contact("45", 987, 307);
        contact("66", 2004, 258);
        contact("80-1", 1408, 205);
        contact("85-1", 3597, 240);
        contact("94", 2289, 274);
        contact("96", 2141, 271);
        contact("97", 2809, 247);
        contact("164", 6192, 263);
        contact("グリフォン２", 4139, 279);
        contact("ハート配下ボス", 2070, 233);
        contact("ハート配下ボス２", 2706, 273);
        contact("ハート配下ボス３", 3958, 280);
        contact("混沌３", 2709, 289);
        contact("混沌４", 2950, 284);
        contact("混沌９", 1620, 293);
        contact("boss18", 1968, 278);
        contact("boss18 (2)", 1953, 278);
        contact("boss (1)", 1925, 224);
        contact("boss (2)", 1919, 224);
    }

    private static void contact(String name, int removed, int expectedEnd) throws IOException {
        Assumptions.assumeTrue(Files.isDirectory(DIR));
        var image = ImageIO.read(DIR.resolve(name + ".png").toFile());
        int w = image.getWidth(), h = image.getHeight();
        int[] original = image.getRGB(0, 0, w, h, null, 0, w);
        int[] work = original.clone();
        var trim = BattlerTextures.prepare(name, w, work, (x, y, rgb) -> work[y * w + x] = rgb);
        int changed = 0;
        for (int i = 0; i < work.length; i++) {
            if (original[i] == work[i] || original[i] >>> 24 == 0) continue;
            assertEquals(0, work[i] >>> 24);
            assertEquals(0, original[i] & 0xFFFFFF);
            assertTrue(original[i] >>> 24 < 194);
            changed++;
        }
        assertEquals(removed, changed, name);
        assertEquals(Math.min(1F, (float) expectedEnd / h), trim.bottom(), name);
        // Same dimensions, different alpha at the base: leave the artist's new silhouette alone.
        original[original.length - 1] ^= 0x7F000000;
        int[] replacement = original.clone();
        BattlerTextures.prepare(name, w, replacement, (x, y, rgb) -> {});
        assertArrayEquals(original, replacement, name);
    }

    @Test void detachedBloodDropsAndReplacementArtworkSurvive() throws IOException {
        check("36", 247, 245);
        var dog = ImageIO.read(DIR.resolve("9.png").toFile());
        int[] pixels = dog.getRGB(0, 0, 168, 190, null, 0, 168);
        pixels[164 * 168] = 0xFF112233;
        int[] output = pixels.clone();
        BattlerTextures.prepare("9", 168, pixels.clone(), (x, y, rgb) -> output[y * 168 + x] = rgb);
        for (int i = 164 * 168; i < output.length; i++) {
            if (pixels[i] >>> 24 != 0) assertEquals(pixels[i], output[i]);
            else assertEquals(0, output[i] >>> 24);
        }
    }

    private static void check(String name, int firstShadowRow, int expectedEnd) throws IOException {
        Assumptions.assumeTrue(Files.isDirectory(DIR));
        var image = ImageIO.read(DIR.resolve(name + ".png").toFile());
        int width = image.getWidth(), height = image.getHeight();
        int[] original = image.getRGB(0, 0, width, height, null, 0, width);
        int[] output = original.clone();
        var trim = BattlerTextures.prepare(name, width, original.clone(), (x, y, rgb) -> output[y * width + x] = rgb);
        assertEquals((float) expectedEnd / height, trim.bottom(), name);
        for (int i = 0; i < output.length; i++) {
            if (i < firstShadowRow * width && original[i] >>> 24 != 0) assertEquals(original[i], output[i], name);
            else assertEquals(0, output[i] >>> 24, name);
        }
    }
}
