package dev.bs2mc.client;

import dev.bs2mc.data.GameFiles;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class PanoramaTransitionTest {
    @Test void seaMeetsSkyAtEyeLevelAndFogSamplesTheSameLine() {
        // First water rows in the stock pictures for maps 353, 356 and 113.
        boundary("Ocean1", 544, 244);
        boundary("Ocean2", 544, 248);
        boundary("Ocean3", 640, 283);
    }

    private static void boundary(String name, int size, int water) {
        var source = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < size; y++) for (int x = 0; x < size; x++)
            source.setRGB(x, y, y < water ? 0xCCCCCC : 0x222222);
        var image = PanoramaImage.bake(name, source);
        int equator = image.pixels().length / 2;
        assertEquals(0xFFCCCCCC, image.pixels()[equator - 1], name);
        assertEquals(0xFF222222, image.pixels()[equator], name);
        assertEquals(0xFF777777, image.fog(), name);
    }

    @Test void neighbouringMapsReuseOnlyTheSameParallax() throws IOException {
        var root = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isRegularFile(root.resolve("Data/System.rvdata2")));
        var game = GameFiles.open(root, null);
        String cave = PanoramaImage.name(game, 124);
        assertEquals("Cave3", cave);
        var next = PanoramaImage.select(game, 125, cave);
        assertEquals(cave, next.name());
        assertNull(next.image());
        assertNull(PanoramaImage.select(game, 66, cave));
        var street = PanoramaImage.select(game, 353, cave);
        if (game.find("Graphics/Parallaxes", "Ocean1", ".png", ".jpg", ".jpeg") == null) {
            assertNull(street);
        } else {
            assertEquals("Ocean1", street.name());
            assertNotNull(street.image());
        }
    }
}
