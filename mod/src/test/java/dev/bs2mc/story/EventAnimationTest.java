package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class EventAnimationTest {
    private final StoryState state = new StoryState();

    @BeforeEach void data() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    @AfterEach void clear() { EventMotion.reset(); }

    @ParameterizedTest @CsvSource({"2,50", "51,21", "51,91", "52,22", "101,21", "149,6"})
    void stationaryAnimationUsesAllThreeColumnsAtThePageSpeed(int map, int id) {
        var e = StoryData.event(map, id);
        var page = state.page(map, e);
        assertTrue(page.stepAnime());
        assertFalse(page.walkAnime());
        var actor = EventMotion.of(map, e, page);
        var frames = new HashSet<Integer>();
        for (int tick = 0; tick < 36; tick++) {
            int phase = (page.pattern() + tick * 3 / (19 - 2 * page.moveSpeed())) % 4;
            assertEquals(phase == 3 ? 1 : phase, actor.pattern());
            frames.add(actor.pattern());
            EventMotion.tick(map, state, List.of(new int[] {e.x(), e.y() + 2}));
        }
        assertEquals(Set.of(0, 1, 2), frames);
        assertArrayEquals(new int[] {e.x(), e.y()}, EventMotion.cell(map, id));
    }

    @Test void escortWalksAndReturnsToItsRestingPoseAfterThePageChange() {
        state.setSw(998, true);
        var e = StoryData.event(363, 3);
        var st = EventMotion.of(363, e, state.page(363, e));
        assertTrue(st.page.walkAnime());
        assertFalse(st.page.stepAnime());
        var frames = new HashSet<Integer>();
        for (int t = 0; t < 150; t++) {
            EventMotion.tick(363, state, List.of(new int[] {9, 14}));
            if (st.moving()) frames.add(st.pattern());
        }
        assertTrue(state.sw(999));
        assertEquals(Set.of(0, 1, 2), frames);
        assertEquals(state.page(363, e).pattern(), st.pattern());
        assertArrayEquals(new int[] {9, 10}, EventMotion.cell(363, 3));
    }
}
