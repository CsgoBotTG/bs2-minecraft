package dev.bs2mc.entity;

import static dev.bs2mc.entity.MapEventEntity.*;
import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.story.StoryData;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class FloorDrawingTest {
    private static final String BLOOD = "死体・血・サイン";
    private static final Vec3 BASE = new Vec3(37, 20, 87); // 1/e30
    private static final Vec3 EYE = BASE.add(0, 1.62 * 1.6, 2);

    @Test void pageOverridesThePlacementOnlyForFloorArt() {
        assertEquals(LYING, FloorDrawing.mode(BLOOD, BILLBOARD, 0, false, false, true));
        assertEquals(LYING, FloorDrawing.mode("!Flame", BILLBOARD, 0, false, false, false));
        assertEquals(LYING, FloorDrawing.mode("Damage2", LYING, 1, false, false, true));
        assertEquals(PLANE, FloorDrawing.mode("!Door3", PLANE, 0, true, false, false));
        assertEquals(BILLBOARD, FloorDrawing.mode(BLOOD, BILLBOARD, 0, false, true, true));
        assertEquals(BILLBOARD, FloorDrawing.mode("Actor1", BILLBOARD, 0, false, false, false));
    }

    private static double note(Vec3 eye, Vec3 aim) {
        return FloorDrawing.hit(eye, aim.subtract(eye).normalize(), BASE, 0, 1, true, null, 3.6);
    }

    @Test void aimAtBloodAndNotTheWallAboveOrTheTransparentCorners() {
        assertTrue(note(EYE, BASE.add(0, FloorDrawing.LIFT, 0.5)) > 0);
        assertEquals(-1, note(EYE, BASE.add(0, 0.5, -1)));
        assertEquals(-1, note(EYE, BASE.add(0.65, FloorDrawing.LIFT, -0.25)));
        assertEquals(-1, note(EYE, BASE.add(-0.9, FloorDrawing.LIFT, 1)));
        assertEquals(-1, note(EYE.add(0, 0, 2), BASE));
        Vec3 standing = EYE.add(0, 0, -2);
        assertTrue(note(standing, BASE) > 0);
        assertEquals(-1, note(standing, BASE.add(1.2, 0, 0))); // looking steeply down on our own cell
    }

    @Test void lowBodyAndFlatItemAllowDownwardSearchButDoNotCatchHighRays() {
        var body = BodyFootprint.SOLDIER.bounds(BASE, 1, 0);
        Vec3 down = BASE.subtract(EYE).normalize();
        double floor = FloorDrawing.hit(EYE, down, BASE, 0, 1, false, null, 3.6);
        double raised = FloorDrawing.hit(EYE, down, BASE, 0, 1, false, body, 3.6);
        assertTrue(raised > 0 && floor > raised);
        Vec3 high = BASE.add(0, 1.3, 0).subtract(EYE).normalize();
        assertEquals(-1, FloorDrawing.hit(EYE, high, BASE, 0, 1, false, body, 3.6));
        assertEquals(-1, FloorDrawing.hit(EYE, high, BASE, 0, 1, false, null, 3.6));
    }

    @Test void allVisiblePixelsOfTheTwoOpeningNotesRemainReadableFromAbove() throws Exception {
        var root = Path.of(System.getProperty("bs2mc.gameDir", ""));
        var path = root.resolve("Graphics/Characters/" + BLOOD + ".png");
        Assumptions.assumeTrue(Files.isRegularFile(path) && Files.isDirectory(root.resolve("Data")));
        for (int id : new int[]{11, 30}) {
            for (var page : StoryData.event(1, id).pages()) {
                assertEquals(BLOOD, page.characterName());
                assertEquals(2, page.characterIndex());
                assertEquals(2, page.direction());
                assertEquals(0, page.pattern());
                assertEquals(0, page.priority());
                assertEquals(0, page.trigger());
            }
        }
        var sheet = ImageIO.read(path.toFile());
        int count = 0;
        for (int y = 0; y < 48; y++) for (int x = 0; x < 32; x++) {
            if ((sheet.getRGB(6 * 32 + x, y) >>> 24) <= 40) continue;
            var at = BASE.add((x + 0.5 - 16) / 16, 0, (y + 0.5 - 24) / 16);
            assertTrue(note(at.add(0, 2.592, 0), at) > 0);
            count++;
        }
        assertTrue(count > 0);
    }
}
