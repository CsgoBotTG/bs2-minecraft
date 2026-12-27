package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PursuitBranchTest implements Interpreter.Host {
    private final StoryState state = new StoryState();
    private boolean escaping;
    private int battles, transfers, destination;

    @BeforeEach void game() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    public StoryState state() { return state; }
    public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {
        fail("unexpected dialogue");
    }
    public void transfer(int map, int x, int y, int dir) {
        transfers++;
        destination = map;
    }
    public Interpreter.Battle battle(int troop, boolean canEscape, boolean canLose, boolean boss, int map, int event) {
        assertTrue(canEscape && canLose && !boss);
        battles++;
        return () -> escaping ? 1 : -1;
    }
    public void battleOver(int result) {
        assertEquals(1, result);
        state.finishBattle(result);
    }

    @Test void gapsInTheOriginalRollNeverStartAnExtraBattle() {
        state.setSw(14, true);
        for (int[] row : new int[][] {{37,31,2,3}, {95,12,3,4}, {102,20,3,4}, {106,4,3,4}, {161,47,3,5}}) {
            int map = row[0], id = row[1], at = row[2];
            var event = StoryData.event(map, id);
            var page = state.page(map, event);
            assertTrue(PatrolGroup.soloExit(map, id, page), map + "/" + id);
            var list = page.list();
            var cursor = new BattleCheckpoint.Cursor(at, BattleCheckpoint.Cursor.layout(list), Map.of(0, 1), Map.of());
            var saved = new BattleCheckpoint(map, map, id, event.pages().indexOf(page), list.get(at).i(1),
                    List.of(cursor), -1, 0, List.of(), List.of(), List.of());
            assertTrue(EscapeDoor.matches(page, saved));
            state.setBattle(saved);
            var run = Interpreter.resumeBattle(this, saved, saved.root());
            assertNotNull(run);
            battles = 0;
            escaping = false;
            run.tick();
            state.setVar(4, row[3]);
            escaping = true;
            run.tick();
            assertFalse(run.running(), run::where);
            assertEquals(1, battles);
            assertTrue(state.self(map, id, "B"));
            assertFalse(state.self(map, id, "D"));
        }
    }

    @Test void retreatDoesNotSetTheVictorySwitch() {
        state.setSw(14, true);
        for (int[] row : new int[][] {{57,25,31}, {165,19,34}, {155,18,37}}) {
            int map = row[0], id = row[1];
            var event = StoryData.event(map, id);
            var page = state.page(map, event);
            var list = page.list();
            var cursor = new BattleCheckpoint.Cursor(1, BattleCheckpoint.Cursor.layout(list), Map.of(), Map.of());
            var saved = new BattleCheckpoint(map, map, id, event.pages().indexOf(page), list.get(1).i(1),
                    List.of(cursor), -1, 0, List.of(), List.of(), List.of());
            assertTrue(EscapeDoor.matches(page, saved), map + "/" + id);
            assertFalse(PatrolGroup.accepts(map, id, page));
            state.setBattle(saved);
            var run = Interpreter.resumeBattle(this, saved, saved.root());
            assertNotNull(run);
            battles = 0;
            escaping = true;
            run.tick();
            assertFalse(run.running(), run::where);
            assertTrue(state.self(map, id, "B"));
            assertFalse(state.sw(row[2]));
        }
    }

    public int gameData(int type, int a, int b, int on, int event) {
        return type == 5 && b == 2 ? (a == -1 ? 8 : 2) : 0;
    }

    @Test void openGateBoatAndAllThreeFogExitsUseTheirOriginalPages() {
        for (int id : List.of(53, 54, 55)) {
            state.setSw(45, true);
            cross(326, id, 327);
            assertFalse(state.sw(45));
        }
        cross(31, 3, 32);
        cross(32, 6, 31);
        state.setSw(52, true);
        var north = state.page(12, StoryData.event(12, 5));
        assertEquals(0, EscapeDoor.exit(12, 5, north, false));
        cross(12, 5, 69);
        state.setSw(47, true);
        cross(50, 2, 176);
        cross(136, 4, 37);
    }

    @Test void arrivalEvaluatesTheOriginalSenThreshold() {
        state.setVar(38, 70);
        cross(165, 12, 168);
        assertEquals(75, state.var(38));
        cross(165, 13, 168);
        assertEquals(75, state.var(38));
        cross(331, 11, 332);
        assertTrue(state.sw(903));
    }

    @Test void alreadyUnlockedDoorsRespectFacingAndNeverSpendAKey() {
        for (int[] t : new int[][] {{3,13,59}, {41,6,75}}) {
            int map = t[0], id = t[1];
            var door = StoryData.event(map, id);
            assertEquals(0, EscapeDoor.exit(map, id, door.pages().get(1), true));
            state.setSelf(map, id, "C", true);
            state.setVar(11, 4);
            assertEquals(0, EscapeDoor.exit(map, id, state.page(map, door), false));
            cross(map, id, t[2]);
            assertTrue(state.self(map, id, "C"));
            assertEquals(0, state.count('i', 47));
        }
        assertTrue(state.sw(185));
        state.setSw(185, false);
        state.setSw(90, true);
        cross(5, 22, 166);
        assertFalse(state.sw(185));
        state.setSw(44, true);
        cross(134, 11, 142);
    }

    @Test void routesAtTheGateAndBalconyKeepTheirOriginalMovesAndReset() {
        state.setSw(201, true);
        state.setSw(866, true);
        state.setSw(888, true);
        state.setSelf(339, 13, "A", true);
        for (int[] t : new int[][] {{73,18,18}, {304,3,310}, {316,14,318}, {316,15,318},
                {328,3,329}, {329,128,330}, {339,13,345}}) {
            state.setSw(45, true);
            cross(t[0], t[1], t[2]);
            assertFalse(state.sw(45));
        }
        assertEquals(0, EscapeDoor.exit(304, 3, StoryData.event(304, 3).pages().get(1), true));
    }

    @Test void actionAndTouchExitsIncludeVisibleTileAndStairEvents() {
        state.setVar(885, 10);
        state.setSw(523, true);
        for (int[] t : new int[][] {{26,4,28}, {141,3,139}, {139,10,141}, {148,12,138},
                {201,4,28}, {145,6,144}, {31,90,261}, {312,45,328}, {312,46,328}, {194,14,179}, {194,21,179},
                {194,22,179}, {43,2,160}, {28,5,26}})
            cross(t[0], t[1], t[2]);
        state.setSw(574, true);
        cross(28, 5, 201);
        state.setSw(868, true);
        cross(314, 33, 313);
        for (int id = 47; id <= 49; id++) {
            state.setSw(7, true);
            cross(65, id, 37);
            assertFalse(state.sw(7));
        }
    }

    @Test void elevatorSwitchesRetainTheirOriginalDirection() {
        for (int[] t : new int[][] {{11,2,10}, {53,33,55}, {86,7,129}, {107,6,23}}) {
            state.setSw(9, true);
            state.setSw(10, false);
            cross(t[0], t[1], t[2]);
            assertFalse(state.sw(9));
            assertTrue(state.sw(10));
        }
        for (int[] t : new int[][] {{9,14,23}, {47,2,55}, {125,8,10}, {125,9,10}, {128,5,129}}) {
            state.setSw(9, false);
            state.setSw(10, true);
            cross(t[0], t[1], t[2]);
            assertTrue(state.sw(9));
            assertFalse(state.sw(10));
        }
    }

    private void cross(int map, int id, int to) {
        var page = state.page(map, StoryData.event(map, id));
        assertEquals(to, EscapeDoor.exit(map, id, page, true), map + "/" + id);
        transfers = 0;
        var run = new Interpreter(this, map, id, page.list());
        for (int t = 0; t < 300 && run.running(); t++) run.tick();
        assertFalse(run.running(), run::where);
        assertEquals(1, transfers);
        assertEquals(to, destination);
    }
}
