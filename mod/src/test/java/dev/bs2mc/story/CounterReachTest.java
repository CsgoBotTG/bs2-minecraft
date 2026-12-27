package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CounterReachTest {
    @ParameterizedTest
    @CsvSource({"27,3,0,0,1","80,14,1,0,1","354,4,0,0,1","363,24,0,0,-1","376,4,0,1,0","101,9,0,-1,0"})
    void canSpeakFromBackOfCustomerTileOnlyAcrossMarkedCounter(int map, int event, int page, int dx, int dy) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var e = StoryData.event(map, event);
        var p = e.pages().get(page);
        int x = e.x(), y = e.y();
        // 4.95 blocks to the centre of the sprite, minus its 0.8 radius and 0.3 aim tolerance.
        double needed = 4.95 - 0.8 - 0.3;
        assertTrue(StoryRunner.actionReach(map, p, x + 2*dx, y + 2*dy, x, y) >= needed);
        assertEquals(3.6, StoryRunner.actionReach(map, p, x + dx, y + dy, x, y));
        assertEquals(3.6, StoryRunner.actionReach(map, p, x + dx, y - dx, x, y));
        assertEquals(3.6, StoryRunner.actionReach(101, p, 13, 26, 13, 24));
    }
}
