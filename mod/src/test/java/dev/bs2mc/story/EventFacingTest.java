package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.data.RObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class EventFacingTest {
    private final StoryState state = new StoryState();

    @BeforeEach void data() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    @AfterEach void clear() { EventMotion.reset(); }

    @ParameterizedTest @CsvSource({"214,5", "142,11"})
    void bladeTurnsBeforeSlidingBackwardsOnEachHalfSwing(int map, int id) {
        var e = StoryData.event(map, id);
        var actor = EventMotion.of(map, e, state.page(map, e));
        boolean west = false, east = false;
        for (int i = 0; i < 180; i++) {
            EventMotion.tick(map, state, List.of(new int[] {12, 52}));
            if (actor.cellX() == 6 && actor.moving()) {
                assertEquals(6, actor.dir);
                west = true;
            }
            if (actor.cellX() == 18 && actor.moving()) {
                assertEquals(4, actor.dir);
                east = true;
            }
        }
        assertTrue(west && east);
    }

    @ParameterizedTest @CsvSource({"51,11", "52,9"})
    void rabbitLooksAtTheSpeakerUntilTheEndOfDialogue(int map, int id) {
        var e = StoryData.event(map, id);
        var actor = EventMotion.of(map, e, state.page(map, e));
        int original = actor.dir;
        assertNotEquals(2, original);
        EventMotion.lock(map, id, new int[] {e.x(), e.y() + 1});
        assertEquals(2, actor.dir);
        EventMotion.unlock(map, id);
        assertEquals(original, actor.dir);
        EventMotion.lock(map, id, new int[] {e.x(), e.y() + 1});
        EventMotion.place(map, e, actor.page, e.x(), e.y(), 2);
        EventMotion.unlockAll();
        assertEquals(2, actor.dir);
    }

    @Test void openingAndClosingTheBookUnlocksAndRefreezesItsRows() {
        state.setSw(4, true);
        var e = StoryData.event(58, 16);
        var actor = EventMotion.of(58, e, state.page(58, e));
        assertTrue(actor.page.directionFix());
        var routes = actor.page.list().stream().filter(c -> c.code() == 205)
                .map(c -> (RObject) c.params().get(1)).toList();
        assertEquals(2, routes.size());
        for (int i = 0; i < routes.size(); i++) {
            var done = EventMotion.start(58, e, actor.page, routes.get(i));
            for (int t = 0; t < 80 && !done.getAsBoolean(); t++)
                EventMotion.tick(58, state, List.of(new int[] {39, 27}));
            assertTrue(done.getAsBoolean());
            int expected = i == 0 ? 8 : 2;
            assertEquals(expected, actor.dir);
            EventMotion.lock(58, 16, new int[] {38, 26});
            assertEquals(expected, actor.dir);
            EventMotion.unlockAll();
        }
    }
}
