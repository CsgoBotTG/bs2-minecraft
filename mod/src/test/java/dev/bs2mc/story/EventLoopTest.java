package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class EventLoopTest {
    @ParameterizedTest @ValueSource(booleans = {false, true})
    void processionKeepsSpacingOnBothPages(boolean alternate) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var state = new StoryState();
        state.setSw(14, alternate);
        try {
            var first = StoryData.event(103, 23);
            var next = StoryData.event(103, 20);
            var a = EventMotion.of(103, first, state.page(103, first));
            var b = EventMotion.of(103, next, state.page(103, next));
            var map = StoryData.passage(103);
            assertFalse(map.inside(-1, 16));
            assertEquals(-1, map.wrapY(-1));
            for (int i = 0; i < 900; i++) {
                EventMotion.tick(103, state, List.of(new int[] {50, 22}));
                if (i == 0) {
                    assertEquals(99, a.cellX());
                    assertEquals(100.0, a.x);
                }
                assertEquals(12, Math.floorMod(b.cellX() - a.cellX(), 100));
                assertEquals(16, a.cellY());
                assertTrue(Math.abs(a.cellX() - a.x) <= 1);
                assertTrue(map.inside(a.cellX(), a.cellY()));
            }
        } finally {
            EventMotion.reset();
        }
    }
}
