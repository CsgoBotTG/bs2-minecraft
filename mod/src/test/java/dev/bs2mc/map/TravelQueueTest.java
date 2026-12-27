package dev.bs2mc.map;

import dev.bs2mc.story.StoryState;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TravelQueueTest {
    @Test void activeDoorsAndStreetStripsAreNotTouchFallbacks() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var story = new StoryState();
        var distance = new LinkedHashMap<Integer, Integer>();
        MapExits.nearby(distance, story, 5, 20, 7);
        assertEquals(0, distance.get(12));
        assertNull(MapExits.at(5, 20, 7));
        MapExits.nearby(distance, story, 5, 44, 39);
        assertEquals(0, distance.get(56));
        assertEquals(0, distance.get(12));
        assertNull(MapExits.at(5, 44, 39));
        distance.clear();
        MapExits.nearby(distance, story, 8, 41, 10);
        assertFalse(distance.containsKey(151));
        story.setSelf(8, 48, "C", true);
        MapExits.nearby(distance, story, 8, 41, 10);
        assertEquals(0, distance.get(151));
        distance.clear();
        MapExits.nearby(distance, story, 312, 50, 31);
        assertEquals(0, distance.get(313));
        assertFalse(distance.containsKey(316));
        story.setSw(868, true);
        distance.clear();
        MapExits.nearby(distance, story, 312, 50, 31);
        assertEquals(0, distance.get(316));
        assertFalse(distance.containsKey(313));
    }
}
