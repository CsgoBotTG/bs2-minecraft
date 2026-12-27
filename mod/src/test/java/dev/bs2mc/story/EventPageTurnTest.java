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

class EventPageTurnTest {
    private final StoryState state = new StoryState();

    @BeforeEach void requireData() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    @AfterEach void reset() { EventMotion.reset(); }

    @ParameterizedTest @CsvSource({"203,11", "203,14", "218,9", "218,10"})
    void theOldTurnSequenceNeverPaintsOverANewPage(int map, int id) {
        var e = StoryData.event(map, id);
        state.setSw(e.pages().getFirst().cond().switch1Id(), true);
        var first = state.page(map, e);
        assertSame(e.pages().getFirst(), first);
        var move = (RObject) first.list().get(4).params().get(1);
        assertFalse(move.b("wait"));
        var actor = EventMotion.of(map, e, first);
        EventMotion.start(map, e, first, move);
        var flag = first.list().get(10);
        assertEquals(121, flag.code());
        state.setSw(flag.i(0), true);
        // MapEvents advances the command before refreshing the displayed page.
        EventMotion.tick(map, state, List.of());
        var next = state.page(map, e);
        assertSame(e.pages().get(2), next);
        EventMotion.of(map, e, next);
        assertEquals(8, next.direction());
        // Keep self movement out of the sample. No further turns are issued.
        for (int t = 0; t < 10; t++) {
            EventMotion.tick(map, state, List.of());
            assertEquals(next.direction(), actor.dir, "tick " + t);
        }
    }

    @Test void ordinaryChestStillDisplaysBothTurnsBeforeItsFinalRow() {
        var e = StoryData.event(153, 23);
        var page = state.page(153, e);
        var actor = EventMotion.of(153, e, page);
        var command = page.list().stream().filter(c -> c.code() == 205).findFirst().orElseThrow();
        var move = (RObject) command.params().get(1);
        assertTrue(move.b("wait"));
        var done = EventMotion.start(153, e, page, move);
        var poses = new java.util.LinkedHashSet<Integer>();
        for (int i = 0; i < 15 && !done.getAsBoolean(); i++) {
            EventMotion.tick(153, state, List.of());
            poses.add(actor.dir);
        }
        assertTrue(done.getAsBoolean());
        assertEquals(List.of(4,6), List.copyOf(poses));
        state.setSelf(153, 23, "A", true);
        EventMotion.of(153, e, state.page(153, e));
        assertEquals(8, actor.dir);
    }
}
