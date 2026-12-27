package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SceneryCycleTest {
    private final StoryState state = new StoryState();

    @BeforeEach void requireData() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    @AfterEach void reset() { EventMotion.reset(); }

    @ParameterizedTest @CsvSource({
            "2,26,2244668882", "2,27,2244668882", "149,14,2244668882", // pickups
            "51,4,2244668882", // door
            "157,9,24466882",  // wheel
            "157,10,86644228"  // opposite wheel
    })
    void turnsFollowTheSourceFramesAcrossRepeatedCycles(int map, int id, String frames) {
        var e = StoryData.event(map, id);
        var actor = EventMotion.of(map, e, state.page(map, e));
        var players = List.of(new int[] {e.x(), e.y() + 1});
        for (int t = 0; t < frames.length(); t++) {
            EventMotion.tick(map, state, players);
            assertEquals(frames.charAt(t) - '0', actor.dir, "tick " + (t + 1));
        }
    }

    @Test void consecutiveTurnsKeepSpinningUntilTheSpeakerInterrupts() {
        state.setSw(56, true);
        var e = StoryData.event(52, 9);
        var actor = EventMotion.of(52, e, state.page(52, e));
        assertSame(e.pages().get(1), actor.page);
        var players = List.of(new int[] {e.x(), e.y() + 1});
        for (int row : new int[] {2,8,4,6,4,2,8,4,6,4}) {
            EventMotion.tick(52, state, players);
            assertEquals(row, actor.dir);
        }
        EventMotion.lock(52, 9, players.getFirst());
        for (int t = 0; t < 8; t++) {
            EventMotion.tick(52, state, players);
            assertEquals(2, actor.dir);
        }
        EventMotion.unlockAll();
        assertEquals(4, actor.dir);
    }
}
