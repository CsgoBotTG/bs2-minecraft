package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class StoryMapDataTest {
    @ParameterizedTest @CsvSource({"5,5,203", "161,7,194", "147,4,70"})
    void lookupAndRegionCallsShareTheSameMapAsEventsAndPassage(int map, int region, int common) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var calls = StoryData.regionCalls(map);
        assertArrayEquals(new int[]{common, 0}, calls.get(region));
        var grid = StoryData.passage(map);
        assertNotNull(grid);
        boolean found = false;
        for (int y = 0; y < grid.height() && !found; y++)
            for (int x = 0; x < grid.width() && !found; x++)
                found = StoryData.region(map, x, y) == region;
        assertTrue(found);
        var events = StoryData.events(map);
        assertFalse(events.isEmpty());
        int previous = 0;
        for (var event : events) {
            assertTrue(previous < event.id());
            assertSame(event, StoryData.event(map, event.id()));
            if (previous + 1 < event.id()) assertNull(StoryData.event(map, previous + 1));
            previous = event.id();
        }
        assertNull(StoryData.event(map, previous + 1));
        assertEquals(2, StoryData.mapAudio(map).length);
    }
}
