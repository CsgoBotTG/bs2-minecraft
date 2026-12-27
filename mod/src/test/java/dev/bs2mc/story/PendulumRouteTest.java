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

class PendulumRouteTest {
    private final StoryState state = new StoryState();

    @BeforeEach void requireData() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    @AfterEach void clear() {
        EventMotion.reset();
        EventMotion.TOUCHED.clear();
    }

    private EventMotion.State motion(int map, int id) {
        var e = StoryData.event(map, id);
        return EventMotion.of(map, e, state.page(map, e));
    }

    @ParameterizedTest @CsvSource({"214,52", "142,53", "214,35"})
    void synchronizedSwingsKeepTheirPhaseAcrossTheCorridor(int map, int playerY) {
        var near = motion(map, 5);
        var far = motion(map, 11);
        var players = List.of(new int[] {12, playerY});
        boolean crossed = false;
        for (int tick = 0; tick < 160; tick++) {
            EventMotion.tick(map, state, players);
            assertEquals(near.cellX(), far.cellX(), "tick " + tick);
            assertEquals(near.through, far.through);
            if (near.cellX() == 12 && !near.through) crossed = true;
        }
        assertTrue(crossed);
        assertTrue(EventMotion.TOUCHED.isEmpty());
    }

    @Test void theSweepingBladeStillTouchesOnlyThePlayerInItsLane() {
        var near = motion(214, 5);
        var far = motion(214, 11);
        for (int tick = 0; tick < 80 && (near.cellX() != 13 || near.moving()); tick++)
            EventMotion.tick(214, state, List.of(new int[] {12, 52}));
        assertEquals(13, near.cellX());
        assertTrue(EventMotion.TOUCHED.isEmpty());
        EventMotion.tick(214, state, List.of(new int[] {12, 27}));
        assertEquals(1, EventMotion.TOUCHED.size());
        assertArrayEquals(new int[] {214, 11, 12, 27}, EventMotion.TOUCHED.getFirst());
        assertFalse(far.through);
        assertEquals(13, far.cellX());
        assertEquals(12, near.cellX());
    }

    @Test void theScriptedJumpDoesNotExtendTheRangeOfTheNextSymbolPage() {
        var player = List.of(new int[] {32, 23});
        state.setSw(35, true);
        for (int i = 0; i < 60; i++) EventMotion.tick(143, state, player);
        assertTrue(state.sw(36));
        var landed = motion(143, 35);
        assertTrue(Symbols.symbolId(landed.page) > 0);
        assertEquals(0, landed.stopTicks);
    }

    @Test void anOrdinaryCustomRouteStillWaitsForThePlayer() {
        var ordinary = motion(149, 12);
        assertFalse(StoryData.event(149, 12).name().contains("<uninhibited>"));
        for (int i = 0; i < 60; i++) EventMotion.tick(149, state, List.of(new int[] {26, 1}));
        assertEquals(0, ordinary.stopTicks);
        EventMotion.tick(149, state, List.of(new int[] {9, 21}));
        assertTrue(ordinary.stopTicks > 0);
    }
}
