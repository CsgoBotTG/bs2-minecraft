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
import org.junit.jupiter.params.provider.ValueSource;

class SenAccessTest implements Interpreter.Host {
    private final StoryState state = new StoryState();

    public StoryState state() { return state; }
    public void message(String face, int index, int position, String text, List<String> choices, int cancel) {}
    public void transfer(int dest, int x, int y, int dir) { fail("Unexpected transfer"); }

    @BeforeEach void requireGame() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        EventMotion.TOUCHED.clear();
    }
    @AfterEach void clear() {
        EventMotion.TOUCHED.clear();
        EventMotion.reset();
    }

    private StoryData.Page page(int map, int id, int index) {
        var e = StoryData.event(map, id);
        var active = state.page(map, e);
        assertSame(index < 0 ? null : e.pages().get(index), active, map + "/e" + id);
        return active;
    }

    @ParameterizedTest
    @ValueSource(ints = {71, 70, 31, 30, 1, 0, -1})
    void nestedThresholdsChooseBetweenTheGuardConversationAndTheTwoBirdEncounters(int sen) {
        state.setVar(38, sen);
        assertEquals(sen <= 70, state.sw(16));
        assertEquals(sen <= 30, state.sw(15));
        assertEquals(sen <= 0, state.sw(14));
        var guard = page(35, 40, sen <= 30 ? 1 : 0);
        assertEquals(EventMotion.Contact.STEP, EventMotion.contact(35, StoryData.event(35, 40), guard));
        assertEquals(sen > 30, guard.list().stream().anyMatch(c -> c.code() == 102));
        var approach = page(43, 10, sen <= 0 ? 2 : sen <= 30 ? 1 : 0);
        assertEquals(sen <= 0 ? EventMotion.Contact.NONE : EventMotion.Contact.STEP,
                EventMotion.contact(43, StoryData.event(43, 10), approach));
        var alternative = page(43, 11, sen <= 0 ? 2 : -1);
        if (sen <= 0) {
            assertEquals(0, alternative.trigger());
            assertTrue(alternative.list().stream().anyMatch(c -> c.code() == 301 && c.i(1) == 219));
        }
    }

    @ParameterizedTest
    @CsvSource({"653,1", "866,2"})
    void droppingToThirtyHidesAnOpenDoorAndRaisingSenRestoresIt(int flag, int open) {
        state.setSw(flag, true);
        var door = StoryData.event(304, 3);
        for (int sen : List.of(31, 30, 0, 31)) {
            state.setVar(38, sen);
            var active = page(304, 3, sen > 30 ? open : sen == 0 ? 4 : 3);
            assertEquals(sen > 30 ? EventMotion.Contact.BUMP : EventMotion.Contact.NONE,
                    EventMotion.contact(304, door, active));
        }
    }

    @ParameterizedTest
    @CsvSource({"53,66,0", "33,23,0", "126,54,453", "91,22,78", "95,35,83", "31,82,89", "9,47,392",
            "34,74,41", "35,72,241", "36,17,243", "26,32,396", "39,153,211", "78,83,214", "151,38,90"})
    void encounterCountsAtTheFirstPromptOnlyAndClosesAfterLocalProgress(int map, int id, int blockingSwitch) {
        state.setVar(38, 0);
        page(map, id, -1);
        state.setVar(9, 1);
        state.setVar(38, 1);
        page(map, id, -1);
        state.setVar(38, 0);
        state.setVar(11, 2);
        var active = page(map, id, 0);
        assertEquals(0, active.trigger());
        var first = new Interpreter(this, map, id, active.list());
        first.tick();
        assertTrue(first.awaiting());
        assertEquals(2, state.var(9));
        assertTrue(state.self(map, id, "A"));
        assertFalse(state.sw(474));
        for (int tick = 0; tick < 60 && first.running(); tick++) {
            if (first.awaiting()) first.answer(0);
            first.tick();
        }
        assertFalse(first.running(), first::where);
        assertTrue(state.sw(474));
        new Interpreter(this, map, id, page(map, id, 0).list()).tick();
        assertEquals(2, state.var(9));
        if (blockingSwitch == 0) state.setVar(11, 3);
        else state.setSw(blockingSwitch, true);
        page(map, id, map == 151 ? 2 : 1);
    }

    @Test void hotelAndPondHaveDifferentPrerequisitesAndTriggers() {
        state.setVar(38, 0);
        state.setVar(9, 1);
        page(112, 11, -1);
        state.setSw(573, true);
        assertEquals(0, page(112, 11, 0).trigger());
        var pond = StoryData.event(65, 62);
        assertEquals(EventMotion.Contact.STEP, EventMotion.contact(65, pond, page(65, 62, 1)));
        state.setSw(471, true);
        assertEquals(EventMotion.Contact.NONE, EventMotion.contact(65, pond, page(65, 62, 2)));
    }

    @ParameterizedTest
    @CsvSource({"14,12,22", "14,14,23", "16,34,22", "16,36,23"})
    void onlyTheSwitchEnablesEventTouchAndTheRouteCanRoundTheWall(int id, int x, int row) {
        var actor = StoryData.event(312, id);
        for (int sen : List.of(31, 30, 0)) {
            state.setVar(38, sen);
            assertEquals(0, page(312, id, 0).trigger());
        }
        state.setSw(867, true);
        var active = page(312, id, 1);
        assertEquals(2, active.trigger());
        assertEquals(-1, Symbols.symbolId(active));
        var motion = EventMotion.of(312, actor, active);
        var player = List.of(new int[] {x, row});
        for (int tick = 0; tick < 80 && EventMotion.TOUCHED.isEmpty(); tick++) EventMotion.tick(312, state, player);
        assertEquals(1, EventMotion.TOUCHED.size());
        assertArrayEquals(new int[] {312, id, x, row}, EventMotion.TOUCHED.getFirst());
        assertEquals(x, motion.cellX());
        assertEquals(row + 1, motion.cellY());
    }

    @Test void anAlignedTargetBehindTheWallDoesNotAllowASidewaysOrThroughStep() {
        state.setSw(867, true);
        var actor = StoryData.event(312, 14);
        EventMotion.of(312, actor, page(312, 14, 1));
        var player = List.of(new int[] {13, 22});
        for (int tick = 0; tick < 100; tick++) EventMotion.tick(312, state, player);
        assertArrayEquals(new int[] {13, 24}, EventMotion.cell(312, 14));
        assertTrue(EventMotion.TOUCHED.isEmpty());
    }

    @Test void equalOffsetsPreferTheVerticalStepWhenBothAxesAreClear() {
        state.setSw(867, true);
        var actor = StoryData.event(312, 31);
        var motion = EventMotion.of(312, actor, page(312, 31, 0));
        for (int tick = 0; tick < 20 && !motion.moving(); tick++)
            EventMotion.tick(312, state, List.of(new int[] {39, 14}));
        assertArrayEquals(new int[] {38, 14}, EventMotion.cell(312, 31));
    }

    @Test void raisingSenRemovesTheTelescopeTimerUntilANewCountdown() {
        state.setVar(38, 0);
        state.setSw(393, true);
        var telescope = Interpreter.parallelPage(this, 9, 44, page(9, 44, 0), false);
        for (int i = 0; i < 200; i++) telescope.tick();
        assertFalse(state.sw(394));
        state.setVar(38, 1);
        page(9, 44, -1);
        page(9, 43, 0);
        state.setVar(38, 0);
        // StoryRunner discards the old interpreter when the parallel page disappears.
        var retry = Interpreter.parallelPage(this, 9, 44, page(9, 44, 0), false);
        for (int i = 0; i < 200; i++) retry.tick();
        assertFalse(state.sw(394));
        retry.tick();
        assertTrue(state.sw(394));
        assertEquals(3, page(9, 43, 1).trigger());
    }

    @Test void theLiftTimerFinishesEvenWhenTheBoardingPageChanges() {
        state.setVar(38, 0);
        page(23, 4, 1);
        state.setSw(442, true);
        var wait = page(23, 8, 0);
        var timer = Interpreter.parallelPage(this, 23, 8, wait, false);
        timer.tick();
        state.setVar(38, 1);
        page(23, 4, 0);
        assertSame(wait, page(23, 8, 0));
        // Three waits (400, 300, 800 frames) and two blocking tints (160, 1).
        for (int i = 0; i < 555; i++) timer.tick();
        assertFalse(state.sw(443));
        timer.tick();
        assertTrue(state.sw(443));
        assertEquals(3, page(23, 8, 1).trigger());
        state.setSw(444, true);
        page(23, 8, 2);
    }
}
