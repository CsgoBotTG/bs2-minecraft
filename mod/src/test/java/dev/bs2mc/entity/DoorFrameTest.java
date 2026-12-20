package dev.bs2mc.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class DoorFrameTest {
    private static final Vec3 NORTH = new Vec3(0, 0, -1);

    @Test void onlyMeasuredVariantsAreRepositioned() {
        assertNull(DoorFrame.of("!Door1", 3));
        assertNull(DoorFrame.of("!_doors", 1));
        assertEquals(30 / 16F, DoorFrame.of("!_doors", 2).drop(1));
        assertEquals(29 / 16F, DoorFrame.of("!_doors", 5).drop(1));
        assertEquals(29 / 16F, DoorFrame.of("!_doors", 3).drop(1));
        // The last faint row of variant 4 is discarded by entityCutout.
        assertEquals(28 / 16F, DoorFrame.of("!_doors", 4).drop(1));
    }

    @Test void fromOwnCellAndObliquelyTheRayMustReachTheDrawing() {
        for (var door : DoorFrame.values()) {
            var base = new Vec3(83, 64, 20.04);
            assertEquals(0.26, door.hit(base.add(0, 1.62, 0.26), NORTH, base, 1, 2, 3.6), 1e-6);
            var eye = base.add(0, 1.62, 0.96);
            assertEquals(0.96, door.hit(eye, NORTH, base, 1, 2, 3.6), 1e-6);
            assertEquals(-1, door.hit(eye, new Vec3(0, -1, 0), base, 1, 2, 3.6));
            assertEquals(-1, door.hit(eye.add(0, 0, 3), NORTH, base, 1, 2, 3.6));
            assertEquals(-1, door.hit(eye.add(0, 3, 0), NORTH, base, 1, 2, 3.6));
            assertEquals(-1, door.hit(base.add(door.width(1) / 2 + 0.01, 1, 0.26), NORTH, base, 1, 2, 3.6));
            var diagonal = new Vec3(-0.6, 0, -0.8);
            assertEquals(2.5, door.hit(base.add(2, 1, 2), diagonal, base, 1, 2, 3.6), 1e-6);
            assertEquals(door == DoorFrame.COLLEGE ? 2.5 : -1,
                    door.hit(base.add(3, 1, 2), diagonal, base, 1, 2, 3.6), 1e-6);
            assertEquals(-1, door.hit(base.add(4.1, 1, 2), diagonal, base, 1, 2, 3.6));
            assertEquals(door == DoorFrame.ARCH ? 1 : -1, door.hit(base.add(0, 0.02, 1), NORTH, base, 1, 2, 3.6));
        }
    }

    @Test void everyPoseMatchesTheCutoutAtTheThreshold() throws IOException {
        var path = Path.of(System.getProperty("bs2mc.gameDir", ""), "Graphics/Characters/!_doors.png");
        Assumptions.assumeTrue(Files.isRegularFile(path));
        var sheet = ImageIO.read(path.toFile());
        for (int index : new int[]{0, 2, 3, 4, 5}) {
            var door = DoorFrame.of("!_doors", index);
            for (int pose = 0; pose < 12; pose++) {
                int col = index % 4 * 3 + pose % 3, row = index / 4 * 4 + pose / 3;
                for (int y = 0; y < 96; y++) for (int x = 0; x < 96; x++) {
                    var eye = new Vec3((x + 0.5 - 48) / 16 + door.shift(1),
                            (95.5 - y) / 16 - door.drop(1), 2);
                    boolean hit = door.hit(eye, NORTH, Vec3.ZERO, 1, 2 + pose / 3 * 2, 3.6) > 0;
                    boolean drawn = (sheet.getRGB(col * 96 + x, row * 96 + y) >>> 24) >= 26;
                    if (drawn != hit) fail("index " + index + " pose " + pose + " pixel " + x + "," + y);
                }
            }
        }
    }
}
