package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Original pages and restored 301 cursors. The host supplies the escape result and records transfers. */
class PursuitExitTest implements Interpreter.Host {
    private final StoryState state = new StoryState();
    private final List<String> moves = new ArrayList<>();
    private int fights;
    private boolean escape;

    @BeforeEach void game() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    public StoryState state() { return state; }
    public int gameData(int type, int a, int b, int on, int event) {
        return type == 5 && b == 2 ? (a == -1 ? 8 : 2) : 0;
    }
    public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {
        fail("unexpected dialogue");
    }
    public void transfer(int map, int x, int y, int dir) { moves.add(map + " " + x + " " + y + " " + dir); }
    public java.util.function.BooleanSupplier script(String code, int map, int event) {
        moves.add(code);
        return null;
    }
    public Interpreter.Battle battle(int troop, boolean canEscape, boolean canLose, boolean boss, int map, int event) {
        assertTrue(canEscape && canLose && !boss);
        fights++;
        return () -> escape ? 1 : -1;
    }
    public void battleOver(int result) {
        assertEquals(1, result);
        state.finishBattle(result);
    }

    private StoryData.Page page(int map, int event) {
        return state.page(map, StoryData.event(map, event));
    }

    private void cross(int map, int event, int dest, String... expected) {
        var p = page(map, event);
        assertEquals(dest, EscapeDoor.exit(map, event, p, EscapeDoor.facesNorth(p)), map + "/e" + event);
        moves.clear();
        var run = new Interpreter(this, map, event, p.list());
        for (int tick = 0; tick < 300 && run.running(); tick++) run.tick();
        assertFalse(run.running(), run::where);
        assertEquals(List.of(expected), moves);
    }

    @Test void beastPursuitEndsAtTheCollegeDoorEvenThoughItsTroopHasExtraPages() {
        var enemy = page(9, 16);
        assertFalse(PatrolGroup.accepts(9, 16, enemy));
        var run = new Interpreter(this, 9, 16, enemy.list());
        run.tick();
        assertTrue(run.fighting());
        var saved = run.checkpoint(9, 0, 247);
        state.setBattle(saved);
        assertTrue(EscapeDoor.matches(enemy, saved));
        assertEquals(0, EscapeDoor.exit(9, 13, page(9, 13), false));
        assertEquals(155, EscapeDoor.exit(9, 13, page(9, 13), true));
        escape = true;
        run.tick();
        assertFalse(run.running());
        assertTrue(state.self(9, 16, "B"));
        assertFalse(state.self(9, 16, "D"));
        cross(9, 13, 155, "155 40 36 8");
        assertEquals(1, fights);
    }

    @Test void fogStopsAtBothExitsAndOnlyOpenGatesAreAccepted() {
        for (int i = 9; i <= 11; i++) cross(6, i, 4, "4 49 1 2", "rich_fog_stop");
        cross(153, 9, 9, "9 19 88 8", "rich_fog_stop");
        assertFalse(state.sw(90));
        for (int id = 2; id <= 4; id++) assertEquals(0, EscapeDoor.exit(9, id, page(9, id), true));
        state.setSw(90, true);
        for (int id = 2; id <= 4; id++) cross(9, id, 153, "153 14 3 2");
        assertEquals(0, EscapeDoor.exit(9, 11, page(9, 11), true));
        assertNull(page(155, 67));
        state.setSw(392, true);
        cross(155, 67, 149, "149 14 31 8");
        assertTrue(state.sw(392));
    }

    @Test void threeParkLanesShareOneProgressAward() {
        state.setVar(11, 4);
        for (int id = 12; id <= 14; id++) {
            cross(6, id, 8, "8 36 71 8");
            assertTrue(state.sw(182));
            assertEquals(5, state.var(11));
        }
    }

    @Test void changedScriptOrProgressAwardIsNotAFreeExit() {
        for (int[] t : new int[][]{{6, 9, 3}, {153, 9, 4}, {6, 12, 6}}) {
            var p = page(t[0], t[1]);
            var list = new ArrayList<>(p.list());
            var c = list.get(t[2]);
            list.set(t[2], new StoryData.Cmd(c.code(), c.indent(), c.code() == 355
                    ? List.of("rich_fog_start") : List.of(11, 11, 1, 0, 2)));
            var changed = new StoryData.Page(p.cond(), p.characterName(), p.characterIndex(), p.direction(), p.pattern(),
                    p.tileId(), p.trigger(), p.priority(), p.through(), p.directionFix(), p.moveSpeed(), p.moveType(),
                    p.moveFrequency(), p.moveRoute(), list);
            assertEquals(0, EscapeDoor.exit(t[0], t[1], changed, true));
        }
    }

    @Test void allSoloRollsKeepTheirOwnResultAndOnePickupEvenIfV4Changes() {
        assertNull(page(6, 54));
        state.setSw(14, true);
        for (int id = 54; id <= 63; id++) checkRolls(6, id, id < 62 ? 3 : 2);
        checkRolls(153, 12, 2);
        checkRolls(153, 27, 6);
        assertFalse(PatrolGroup.soloExit(153, 20, page(153, 20)));
        assertFalse(PatrolGroup.soloExit(153, 12, page(153, 27)));
        assertFalse(PatrolGroup.soloExit(6, 62, page(153, 12)));
    }

    private void checkRolls(int map, int id, int count) {
        var p = page(map, id);
        assertTrue(PatrolGroup.soloExit(map, id, p), map + "/e" + id);
        assertFalse(PatrolGroup.accepts(map, id, p));
        assertFalse(PatrolGroup.strikeable(map, id, p));
        var list = p.list();
        for (int roll = 0; roll < count; roll++) {
            int at = 3 + 14 * roll;
            var cursor = new BattleCheckpoint.Cursor(at, BattleCheckpoint.Cursor.layout(list), Map.of(0, 1), Map.of());
            var saved = new BattleCheckpoint(map, map, id, 0, list.get(at).i(1), List.of(cursor),
                    -1, 0, List.of(), List.of(), List.of());
            assertTrue(EscapeDoor.matches(p, saved));
            state.setBattle(saved);
            var run = Interpreter.resumeBattle(this, saved, saved.root());
            assertNotNull(run);
            escape = false;
            fights = 0;
            run.tick();
            assertTrue(run.fighting());
            int pickup = map == 6 ? 47 : 24;
            var item = StoryData.event(map, pickup);
            var active = state.page(map, item);
            assertTrue(FieldPickup.take(this, map, item, active));
            assertFalse(FieldPickup.take(this, map, item, active));
            assertSame(saved, state.battle());
            state.setVar(4, count);
            escape = true;
            run.tick();
            assertFalse(run.running(), run::where);
            assertEquals(1, fights);
            assertTrue(state.self(map, id, "B"));
            assertFalse(state.self(map, id, "D"));
            assertFalse(PatrolGroup.soloExit(map, id, page(map, id)));
            state.setSelf(map, id, "B", false);
            state.setSelf(map, pickup, "A", false);
        }
    }
}
