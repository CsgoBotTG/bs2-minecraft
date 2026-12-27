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

class AmbientWalkTest {
    private final StoryState state = new StoryState();

    @BeforeEach void requireData() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    @AfterEach void reset() { EventMotion.reset(); }

    @ParameterizedTest @CsvSource({"203,10,17", "210,19,17", "406,20,18"})
    void onlyTheWanderingBookUsesTheOffscreenTag(int map, int book, int fairy) {
        state.setSw(671, true);
        state.setSw(674, true);
        var e = StoryData.event(map, book);
        var f = StoryData.event(map, fairy);
        var actor = EventMotion.of(map, e, state.page(map, e));
        var neighbour = EventMotion.of(map, f, state.page(map, f));
        assertEquals(1, actor.page.moveType());
        assertEquals(1, neighbour.page.moveType());
        assertTrue(actor.offscreenRoute);
        assertFalse(neighbour.offscreenRoute);
        // The hostile page carries a symbol script. It must not inherit ambient movement.
        state.setSw(852, true);
        EventMotion.of(map, e, state.page(map, e));
        assertEquals(2, actor.page.trigger());
        assertFalse(actor.offscreenRoute);
    }

    @Test void conversationPausesTheFawnAndItsFrequencyDelay() {
        var e = StoryData.event(44, 20);
        var actor = EventMotion.of(44, e, state.page(44, e));
        var party = List.of(new int[] {e.x() + 1, e.y()});
        EventMotion.lock(44, 20, party.getFirst());
        for (int t = 0; t < 60; t++) EventMotion.tick(44, state, party);
        assertEquals(0, actor.stopTicks);
        assertArrayEquals(new int[] {e.x(), e.y()}, EventMotion.cell(44, 20));
        EventMotion.unlockAll();
        EventMotion.tick(44, state, party);
        assertEquals(1, actor.stopTicks);
    }
}
