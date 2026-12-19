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
