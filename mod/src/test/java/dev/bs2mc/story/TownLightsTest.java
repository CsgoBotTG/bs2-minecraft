package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.map.MapLayout;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TownLightsTest {
    @BeforeEach void data() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    @Test void burningTownAppearsOnlyAtTheAuthoredStageAndDoesNotIncludeTheSword() {
        var m = new MapLayout(2, 0, 0, 64, 0, 75, 65, new int[0], new int[0], new int[0], true);
        var out = new ArrayList<MapEvents.Place>();
        MapEvents.townFires(m, out);
        MapEvents.townFires(m, out);
        assertEquals(11, out.size());
        assertTrue(Bonfires.is(StoryData.event(2, 2)));
        var state = new StoryState();
        for (var p : out) {
            var event = StoryData.event(2, p.id());
            assertFalse(Bonfires.is(event));
            state.setSw(14, false);
            assertNull(state.page(2, event));
            state.setSw(14, true);
            var page = state.page(2, event);
            assertTrue(page.stepAnime());
            assertEquals(8, page.direction());
            assertTrue(MapEvents.emitsLight(page.characterName(), page.characterIndex(), page.direction()));
        }
    }

    @Test void twoLibrariesShareTheWallButOnlyOneUsesTheProgressVariable() {
        var original = new ArrayList<MapEvents.Place>();
        var late = new ArrayList<MapEvents.Place>();
        MapEvents.libraryTorches(original);
        MapEvents.libraryTorches(372, late);
        MapEvents.libraryTorches(372, late);
        assertEquals(10, late.size());
        assertEquals(original, late);
        var state = new StoryState();
        for (var p : late) {
            state.setVar(11, 0);
            assertEquals(8, state.page(101, StoryData.event(101, p.id())).direction());
            assertEquals(6, state.page(372, StoryData.event(372, p.id())).direction());
        }
    }
}
