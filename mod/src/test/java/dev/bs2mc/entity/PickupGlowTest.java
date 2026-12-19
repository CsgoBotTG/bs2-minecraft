package dev.bs2mc.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class PickupGlowTest {
    private static final Vec3 EYE = new Vec3(0, 1.8, 0), ITEM = new Vec3(0, 0, 2);

    private static Vec3 look(double yaw, double pitch) {
        double a = Math.toRadians(yaw), b = Math.toRadians(pitch);
        return new Vec3(-Math.sin(a) * Math.cos(b), -Math.sin(b), Math.cos(a) * Math.cos(b));
    }

    @Test void maskUnitesTurnedFramesAfterBottomAlignmentAndIgnoresOtherCells() {
        var image = new BufferedImage(384, 256, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(6 * 32 + 16, 4 * 32 + 3, 0x28FFFFFF);
        image.setRGB(5 * 32 + 16, 4 * 32 + 5, -1);
        image.setRGB(8 * 32 + 16, 4 * 32 + 10, -1);
        assertNull(PickupGlow.measure(image, 0));
        image.setRGB(6 * 32 + 16, 4 * 32 + 22, -1);
        image.setRGB(6 * 32 + 16, 7 * 32 + 11, -1);
        image.setRGB(6 * 32 + 16, 7 * 32 + 26, -1);
        var mask = PickupGlow.measure(image, 0);
        assertTrue(mask.hit(EYE, look(0, 41), ITEM, 1, 4) > 0);
        assertTrue(mask.hit(EYE, look(0, 23), ITEM, 1, 4) > 0);
        assertEquals(-1, mask.hit(EYE, look(0, 32), ITEM, 1, 4));
        assertEquals(-1, mask.hit(EYE, look(0, 23), ITEM, 1, 2));
        assertEquals(-1, mask.hit(EYE, look(180, 23), ITEM, 1, 4));
        assertTrue(mask.hit(EYE, look(0, 90), Vec3.ZERO, 1, 4) > 0);
        assertEquals(-1, mask.hit(EYE, look(0, 90), ITEM, 1, 4));
        assertEquals(-1, mask.hit(EYE, look(0, 0), Vec3.ZERO, 1, 4));
    }

    @Test void actualSparkleHasNoStandingHeightPromptOrEmptyCorner() throws Exception {
        Path file = Path.of(System.getProperty("bs2mc.gameDir", ""), "RTP", "Graphics", "Characters", "!Flame.png");
        Assumptions.assumeTrue(Files.isRegularFile(file));
        var mask = PickupGlow.measure(ImageIO.read(file.toFile()), 0);
        assertNotNull(mask);
        for (double pitch : new double[]{-7, 0, 2, 52})
            assertEquals(-1, mask.hit(EYE, look(0, pitch), ITEM, 1, 4));
        for (double pitch : new double[]{25, 27, 31})
            assertTrue(mask.hit(EYE, look(0, pitch), ITEM, 1, 4) > 0);
        for (double yaw : new double[]{-22, 22})
            assertEquals(-1, mask.hit(EYE, look(yaw, 27), ITEM, 1, 4));
        assertEquals(-1, mask.hit(EYE, look(0, 27), ITEM, 0.4F, 4));
    }
}
