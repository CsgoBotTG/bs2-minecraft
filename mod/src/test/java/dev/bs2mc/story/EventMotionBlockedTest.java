package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.data.RObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EventMotionBlockedTest {
    private final StoryState state = new StoryState();

    @BeforeEach void requireGame() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    @AfterEach void clear() { EventMotion.reset(); }

    private BooleanSupplier start(int map, int id, int index) {
        var command = state.page(map, StoryData.event(map, id)).list().get(index);
        assertEquals(205, command.code());
        var actor = StoryData.event(map, command.i(0));
        var route = (RObject) command.params().get(1);
        assertTrue(route.b("wait"));
        assertFalse(route.b("skippable"));
        return EventMotion.start(map, actor, state.page(map, actor), route);
    }

    @Test void fourOccupiedStepsFinishBeforeTheStoryReleasesItsWaitAt400Ticks() {
        var done = start(58, 17, 6);
        var players = List.of(new int[] {24, 28}, new int[] {25, 28}, new int[] {26, 28}, new int[] {27, 28});
        for (int tick = 0; tick < 400 && !done.getAsBoolean(); tick++) EventMotion.tick(58, state, players);
        assertTrue(done.getAsBoolean());
        assertArrayEquals(new int[] {27, 28}, EventMotion.cell(58, 18));
    }

    @Test void eachStepOfTheDeanWaitsForItsOwnBlockerAndRestoresCollision() {
        var done = start(149, 9, 9);
        var dean = StoryData.event(149, 4);
        var motion = EventMotion.of(149, dean, state.page(149, dean));
        var players = List.of(new int[] {14, 22}, new int[] {14, 23});
        for (int tick = 0; tick < EventMotion.BLOCKED_TICKS; tick++) EventMotion.tick(149, state, players);
        assertEquals(21, motion.cellY());
        EventMotion.tick(149, state, players);
        assertEquals(22, motion.cellY());
        assertFalse(motion.through);
        for (int tick = 0; tick < 20; tick++) EventMotion.tick(149, state, players);
        assertEquals(22, motion.cellY());
        assertFalse(done.getAsBoolean());
        EventMotion.tick(149, state, List.of());
        assertEquals(23, motion.cellY());
        for (int tick = 0; tick < 20 && !done.getAsBoolean(); tick++) EventMotion.tick(149, state, List.of());
        assertTrue(done.getAsBoolean());
        assertFalse(motion.through);
    }
}
