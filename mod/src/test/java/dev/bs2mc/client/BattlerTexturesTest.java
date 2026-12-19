package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class BattlerTexturesTest {
    private static BattlerTextures.Trim prepare(String name, int width, int[] pixels) {
        return BattlerTextures.prepare(name, width, pixels, (x, y, rgb) -> pixels[y * width + x] = rgb);
    }

    @Test void linearFilteringPicksUpTheEdgeColourWithoutExtendingItsOpacity() {
        int[] pixels = new int[25];
        pixels[6] = 0x00FFFFFF;
        pixels[12] = 0xFF603018;
        pixels[14] = 0x55000000;
        prepare("test", 5, pixels);
        assertEquals(0x00603018, pixels[6]); // diagonal sample, no white fringe
        assertEquals(0x00482412, pixels[13]); // 3:1 weighting
        assertEquals(0xFF603018, pixels[12]);
        assertEquals(0x55000000, pixels[14]);
        assertEquals(0, pixels[0]); // never propagate beyond one texel
        assertEquals(0, pixels[15]); // no wrapping to the next scanline
    }

    @Test void trimFollowsTheShaderThresholdAndIncludesAFootprintForTheLinearSampler() {
        int[] pixels = {0x19000000, 0, 0, 0x1A232323, 0, 0, 0};
        var trim = prepare("11", 1, pixels);
        assertEquals(2 / 7F, trim.top());
        assertEquals(5 / 7F, trim.bottom());
        assertEquals(1, trim.rise());
        assertEquals(new BattlerTextures.Trim(0, 1, 1), prepare("empty", 2, new int[8]));
        assertEquals(new BattlerTextures.Trim(0, 1, 1), prepare("full", 1, new int[]{-1, 0, -1}));
    }

    @Test void originalGentlemenKeepMatchingHatAndFootPositionsWithOrWithoutTheUmbrella() throws IOException {
        var hat = original("10");
        var umbrella = original("11");
        assertEquals(23 / 200F, hat.top());
        assertEquals(1 / 200F, umbrella.top());
        assertEquals(1, hat.bottom());
        assertEquals(hat.bottom(), umbrella.bottom());
        assertTrue(umbrella.rise() > hat.rise());
        assertEquals(hat.rise() / (hat.bottom() - hat.top()),
                umbrella.rise() / (umbrella.bottom() - umbrella.top()), 0.00001F);
    }

    @Test void originalRatEarsAndKidnapperShadowsStayInsideTheTrim() throws IOException {
        assertEquals(new BattlerTextures.Trim(7 / 195F, 192 / 195F, 1), original("15"));
        assertEquals(new BattlerTextures.Trim(3 / 288F, 1, 1), original("人攫い"));
    }

    @Test void patrolBackRecognisesTheFullTurnInTheDatabase() {
        for (int hue : new int[]{0, 360}) {
            assertTrue(PatrolBack.supported("10", 125, 200, hue));
            assertTrue(PatrolBack.supported("11", 125, 200, hue));
            assertTrue(PatrolBack.supported("15", 187, 195, hue));
        }
        assertFalse(PatrolBack.supported("15", 187, 195, 180));
        assertFalse(PatrolBack.supported("10", 200, 125, 360));
        assertFalse(PatrolBack.supported("12", 125, 200, 360));
        assertEquals(0x89000000, PatrolBack.shade("15", 99, 22, 0x89CCCCCC) & 0xFF000000);
        assertEquals(0xFFA08070, PatrolBack.shade("10", 10, 60, 0xFFA08070));
    }

    @Test void giantKeepsItsClubSpikesAndBothFeetWhenTurning() throws IOException {
        var path = Path.of(System.getProperty("bs2mc.gameDir", ""), "Graphics/Battlers/8.png");
        Assumptions.assumeTrue(Files.isRegularFile(path));
        var giant = ImageIO.read(path.toFile());
        int[] pixels = giant.getRGB(0, 0, 192, 256, null, 0, 192);
        var pivot = BattlerTextures.pivot("8", 192, pixels);
        assertTrue(pivot > .43F && pivot < .49F);
        prepare("8", 192, pixels);
        assertEquals(pivot, BattlerTextures.pivot("8", 192, pixels));
        for (int[] pt : new int[][]{{77, 18}, {131, 73}, {161, 121}}) {
            int x = pt[0], y = pt[1], pixel = giant.getRGB(x, y);
            assertTrue(pixel >>> 24 > 0);
            assertEquals(pixel, PatrolBack.shade("8", x, y, pixel));
        }
        int eye = giant.getRGB(105, 72);
        assertNotEquals(eye, PatrolBack.shade("8", 105, 72, eye));
    }

    @Test void originalPatrolReversesKeepTheWholeSilhouette() throws IOException {
        Path dir = Path.of(System.getProperty("bs2mc.gameDir", ""), "Graphics/Battlers");
        Assumptions.assumeTrue(Files.isDirectory(dir));
        for (String name : new String[]{"1", "8", "9", "10", "11", "15"}) {
            var image = ImageIO.read(dir.resolve(name + ".png").toFile());
            assertTrue(PatrolBack.supported(name, image.getWidth(), image.getHeight(), 360));
            assertTrue(PatrolBack.matches(name, image::getRGB), name);
            assertFalse(PatrolBack.matches(name, (x, y) -> 0xFF112233));
            int changed = 0;
            for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) {
                int pixel = image.getRGB(x, y);
                int back = PatrolBack.shade(name, x, y, pixel);
                assertEquals(pixel >>> 24, back >>> 24);
                if (pixel != back) changed++;
            }
            assertTrue(changed > 500, name);
        }
    }

    private static BattlerTextures.Trim original(String name) throws IOException {
        Path dir = Path.of(System.getProperty("bs2mc.gameDir", ""), "Graphics/Battlers");
        Assumptions.assumeTrue(Files.isDirectory(dir));
        var image = ImageIO.read(dir.resolve(name + ".png").toFile());
        int w = image.getWidth(), h = image.getHeight();
        int[] pixels = image.getRGB(0, 0, w, h, null, 0, w);
        int[] before = pixels.clone();
        var trim = prepare(name, w, pixels);
        for (int i = 0; i < pixels.length; i++) {
            if ((before[i] >>> 24) != 0) assertEquals(before[i], pixels[i]);
            else assertEquals(0, pixels[i] >>> 24);
        }
        return trim;
    }
}
