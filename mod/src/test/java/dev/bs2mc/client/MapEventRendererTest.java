package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.story.StoryData;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class MapEventRendererTest {
    @Test void rearViewIsTheQuietApproachConeInEachDirection() {
        assertEquals(8, MapEventRenderer.view(8, 1, 2));
        assertEquals(8, MapEventRenderer.view(2, -1, -2));
        assertEquals(8, MapEventRenderer.view(4, 2, 1));
        assertEquals(8, MapEventRenderer.view(6, -2, 1));
        assertEquals(2, MapEventRenderer.view(8, 0, -3));
        assertEquals(6, MapEventRenderer.view(6, 0, 1));
        assertEquals(4, MapEventRenderer.view(2, 1, -1));
    }

    @Test void cullingIncludesTheTopOfTallDrawingsWithoutChangingTheEntityBox() {
        var box = new AABB(0, 80, 0, 1.8, 82.8, 1.8);
        assertEquals(84, MapEventRenderer.frameBounds(box, "!Door3", 1, null).maxY);
        assertEquals(84, MapEventRenderer.frameBounds(box, "!Door3", 1, new int[]{384, 512}).maxY);
        assertEquals(86, MapEventRenderer.frameBounds(box, "!$Tower", 1.5F, new int[]{96, 256}).maxY);
        assertSame(box, MapEventRenderer.frameBounds(box, "Actor1", 1, new int[]{384, 256}));
        assertEquals(82.8, box.maxY);
    }

    @Test void streetLampsFollowTheOriginalEventAndDisappearWhenItsPageChanges() {
        assertFalse(WallLantern.matches("!Flame", 1, 4, 768, 512));
        assertFalse(WallLantern.matches("!Flame", 2, 4, 384, 256));
        assertFalse(WallLantern.matches("!Flame", 1, 6, 384, 256));
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        for (int id : new int[]{51, 52}) {
            var pages = StoryData.event(2, id).pages();
            for (var page : pages) {
                assertEquals(page == pages.getFirst(), WallLantern.matches(page.characterName(),
                        page.characterIndex(), page.direction(), 384, 256));
            }
        }
    }

    @Test void theThreeKnocksAndTheLandingKeepTheSameClosedDoor() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        for (var page : StoryData.event(1, 6).pages().subList(0, 4)) {
            assertEquals("!Door3", page.characterName());
            assertEquals(1, page.characterIndex());
            assertEquals(2, page.direction());
            assertEquals(0, page.pattern());
            assertTrue(page.directionFix());
        }
    }
}
