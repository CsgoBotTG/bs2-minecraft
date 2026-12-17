package dev.bs2mc.entity;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.story.StoryData;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class BodyFootprintTest {
    @Test void placedYawTurnsTheBoxWhileTheSheetDirectionSelectsThePose() {
        var feet = new Vec3(47, 80, 111);
        var body = BodyFootprint.frame("!Map1_a", 2, 8, 1);
        assertSame(BodyFootprint.REMAINS, body);
        assertNull(BodyFootprint.frame("!Map1_a", 2, 6, 1));
        assertSame(BodyFootprint.SOLDIER, BodyFootprint.frame("Damage2", 3, 6, 0));
        assertNull(BodyFootprint.frame("死体・血・サイン", 1, 8, 0));
        var straight = body.bounds(feet, 1.25F, 0);
        var turned = body.bounds(feet, 1.25F, -90);
        assertEquals(0.97, straight.getXsize(), 0.001);
        assertEquals(1.455, straight.getZsize(), 0.001);
        assertEquals(straight.getZsize(), turned.getXsize(), 0.001);
        assertEquals(straight.getXsize(), turned.getZsize(), 0.001);
        assertEquals(80, straight.minY);
        assertEquals(80.375, straight.maxY);
        assertFalse(straight.contains(feet.add(0.8, 0.1, 0)));
        assertEquals(0.5, body.bounds(feet, 0.5F, 0).getXsize(), 0.001);
    }

    @Test void tallMixedSheetAndDogUseTheirOwnFrameSizes() {
        var body = BodyFootprint.frame("死体・血・サイン", 0, 6, 1);
        var bounds = body.bounds(Vec3.ZERO, 1.25F, 0);
        assertEquals(22 * 1.94 / 48, bounds.getXsize(), 0.001);
        assertEquals(34 * 1.94 / 48, bounds.getZsize(), 0.001);
        assertEquals(0.375, bounds.getYsize(), 0.001);
        assertNull(BodyFootprint.frame("死体・血・サイン", 2, 2, 0));
        assertSame(BodyFootprint.HOUND, BodyFootprint.frame("犬死体", 4, 4, 0));
        assertNull(BodyFootprint.frame("犬死体", 4, 4, 2));
    }

    @Test void floorEquipmentUsesTheSameSheetButNeverClassifiesFurnitureOrGateArtAsDebris() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        for (int[] group : new int[][]{{2, 39, 40, 45}, {5, 137, 138}, {51, 23, 24, 25, 26, 27, 29, 47, 48}}) {
            for (int i = 1; i < group.length; i++) {
                var event = StoryData.event(group[0], group[i]);
                assertEquals(1, event.pages().size());
                var page = event.pages().getFirst();
                assertTrue(BodyFootprint.debris(group[0], group[i], page.characterName(), page.characterIndex()));
                var shape = BodyFootprint.frame(page.characterName(), page.characterIndex(), page.direction(), page.pattern());
                assertNotNull(shape);
                assertTrue(shape.span(1) < 2);
            }
        }
        assertFalse(BodyFootprint.debris(2, 43, "!Other3", 6));
        assertFalse(BodyFootprint.debris(5, 24, "!Other3", 6));
        assertFalse(BodyFootprint.debris(51, 23, "!Map1_a", 1));
    }

    @Test void allThreeOriginalSoldierPagesFitInsideTheDrawing() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var pages = StoryData.event(1, 9).pages();
        for (int i = 0; i < pages.size(); i++) {
            var p = pages.get(i);
            var shape = BodyFootprint.frame(p.characterName(), p.characterIndex(), p.direction(), p.pattern());
            assertSame(i < 2 ? BodyFootprint.SOLDIER : BodyFootprint.REMAINS, shape);
            var bounds = shape.bounds(Vec3.ZERO, 1.25F, 0);
            assertTrue(bounds.getXsize() < 1.94 && bounds.getZsize() < 1.94);
            assertTrue(bounds.contains(0, 0.1, 0));
        }
    }
}
