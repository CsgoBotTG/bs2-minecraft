package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.data.RObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The real event pages, with battle results and the physical transfers supplied by the host. */
class EndingRouteTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private Interpreter event;
    private int source, ending, creditHeals, libraryFades;
    private boolean choice, gameOver;
    private String message;
    private final List<Integer> fights = new ArrayList<>(), destinations = new ArrayList<>();

    public StoryState state() { return state; }
    public int currentMap() { return destinations.isEmpty() ? 175 : destinations.getLast(); }
    public void transfer(int map, int x, int y, int dir) {
        destinations.add(map);
        assertEquals(map == 121 ? List.of(14, 13, 2) : List.of(21, 19, 2), List.of(x, y, dir));
    }
    public int gameData(int type, int a, int b, int map, int id) {
        return type == 7 && a == 0 ? currentMap() : 0;
    }
    public void message(String face, int index, int position, String text, List<String> options, int cancel) {
        choice = !options.isEmpty();
        message = text;
    }
    public Interpreter.Battle battle(int troop, boolean escape, boolean lose, boolean boss, int map, int id) {
        assertTrue(lose && !escape);
        fights.add(troop);
        state.setBattle(event.checkpoint(map, source, troop));
        return () -> (troop == 309 ? ending == 509 : ending == 0) ? 2 : 0;
    }
    public void battleOver(int result) { state.finishBattle(result); }
    public void recover(int actor) { if (currentMap() == 121) creditHeals++; }
    public void gameOver() { gameOver = true; }
    public void screen(String op, int[] args, String name) {
        if (op.equals("transfer") && args[3] == 101) libraryFades++;
    }

    private void start(int map, int id) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var original = StoryData.event(map, id);
        var page = state.page(map, original);
        source = original.pages().indexOf(page);
        event = new Interpreter(this, map, id, page.list());
        state.beginPrologue(event, source);
    }

    private void save() {
        state.checkpointOutcome(event);
        state.checkpointPrologue(event);
    }

    private void reload() {
        var codec = StoryState.TYPE.codecFactory().create(null);
        var data = codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
        state = codec.parse(NbtOps.INSTANCE, data).getOrThrow();
        assertNull(state.battle());
        if (event.mapId == 175) {
            var next = state.afterBattle();
            assertNotNull(next, event::where);
            assertEquals(fights.getLast(), next.troop());
            event = Interpreter.resumeOutcome(this, next, next.root());
        } else {
            assertNotNull(state.prologue(), event::where);
            event = state.prologue().resume(this);
        }
        assertNotNull(event);
    }

    private void reopen() {
        String text = message;
        boolean menu = choice;
        reload();
        event.tick();
        assertTrue(event.awaiting());
        assertEquals(text, message);
        assertEquals(menu, choice);
    }

    private void arena(int page, int result) {
        ending = result;
        state.setVar(8, page + 1);
        state.setVar(38, result == 511 || result == 0 ? 0 : 60);
        start(175, 6);
        assertEquals(page, source);
        int outcomes = 0, answers = 0;
        for (int tick = 0; tick < 2000 && event.running(); tick++) {
            event.tick();
            save();
            if (outcomes < fights.size() && state.battle() == null) {
                outcomes++;
                if (event.awaiting()) reopen();
                else reload();
            }
            if (event.awaiting()) {
                if (choice) {
                    assertTrue(state.sw(505));
                    assertSame(StoryData.event(175, 6).pages().get(3), state.page(175, StoryData.event(175, 6)));
                    reopen();
                    answers++;
                    event.answer(result == 507 ? 0 : 1);
                    save();
                    reload();
                } else event.answer(0);
            }
        }
        assertFalse(event.running(), event::where);
        assertFalse(state.pendingEncounter());
        assertEquals(result == 509 ? 0 : 1, answers);
        assertEquals(result == 511 || result == 0 ? List.of(309, 310 + page) : List.of(309), fights);
        assertEquals(result == 0, gameOver);
        assertEquals(result == 0 ? List.of() : List.of(121), destinations);
        for (int id = 507; id <= 513; id++) assertEquals(result == id, state.sw(id));
    }

    private void credits(int title) {
        start(121, 1);
        int prompts = 0;
        boolean returned = false;
        for (int tick = 0; tick < 500 && event.running(); tick++) {
            event.tick();
            save();
            if (event.awaiting()) {
                if (++prompts == 1) assertEquals(242, message.split("\n", -1).length);
                else assertEquals(StoryData.event(121, 1).pages().getFirst().list().get(title).s(0), message);
                reopen();
                event.answer(0);
                save();
                reload();
            }
            if (!returned && currentMap() == 101) {
                returned = true;
                reload(); // transfer happened, CE2 and switch cleanup are still pending
            }
        }
        assertEquals(2, prompts);
        assertEquals(1, creditHeals, "reloading CE212 must not repeat the start of 121/e1");
        assertFalse(event.running(), event::where);
        assertNull(state.prologue());
        assertEquals(List.of(121, 101), destinations);
        assertEquals(101, state.var(31));
        assertTrue(state.sw(514) && state.sw(18) && state.sw(22));
        assertFalse(state.sw(ending) || state.sw(7));
    }

    @ParameterizedTest @ValueSource(ints = {0, 1, 2})
    void firstAnswer(int page) { arena(page, 507); credits(89); }

    @ParameterizedTest @ValueSource(ints = {0, 1, 2})
    void losingToDinah(int page) { arena(page, 509); credits(113); }

    @ParameterizedTest @ValueSource(ints = {0, 1, 2})
    void secondAnswerWithSen(int page) { arena(page, 510); credits(125); }

    @ParameterizedTest @ValueSource(ints = {0, 1, 2})
    void secondVictoryAtZeroSen(int page) { arena(page, 511); credits(133); }

    @ParameterizedTest @ValueSource(ints = {0, 1, 2})
    void secondLossAtZeroSen(int page) { arena(page, 0); }

    @ParameterizedTest @ValueSource(ints = {0, 1, 2})
    void onlyTheWalkAfterDinahReturnsToTheTrigger(int page) {
        state.setVar(8, page + 1);
        start(175, 6);
        var commands = StoryData.event(175, 6).pages().get(page).list();
        int approaches = 0;
        for (int i = 0; i < commands.size(); i++) {
            var command = commands.get(i);
            if (command.code() != 205 || command.i(0) != -1) continue;
            var move = (RObject) command.params().get(1);
            var trigger = PlayerRoute.dinahApproach(175, 6, move);
            if (i != (page == 0 ? 40 : 41)) {
                assertNull(trigger);
                continue;
            }
            assertNotNull(trigger);
            assertNull(PlayerRoute.dinahApproach(172, 6, move));
            assertNull(PlayerRoute.dinahApproach(175, 4, move));
            var alice = StoryData.event(175, 4);
            assertEquals(alice.x(), trigger.x());
            assertEquals(alice.y() + 1, trigger.y() - 3);
            approaches++;
        }
        assertEquals(1, approaches);
    }

    @Test void restartOnBothSidesOfTheLibraryTransferAndDuringTheLastFade() {
        ending = 510;
        state.setSw(ending, true);
        state.setSw(7, true);
        destinations.add(121);
        start(121, 1);
        int prompts = 0;
        // #177 is saved both before starting 201 and during its fade, before the move itself.
        var saved = new ArrayList<Integer>();
        for (int tick = 0; tick < 500 && event.running(); tick++) {
            event.tick();
            if (event.awaiting()) {
                prompts++;
                event.answer(0);
            }
            save();
            if (!event.running()) break;
            int index = state.prologue().frames().getFirst().index();
            if (index < 174) continue;
            if (saved.contains(index) && !(index == 177 && libraryFades == 1)) continue;
            saved.add(index);
            assertEquals(index <= 177 ? 121 : 101, currentMap());
            assertEquals(index < 197, state.sw(ending));
            reload();
        }
        assertEquals(List.of(174, 175, 177, 177, 178, 197), saved);
        assertEquals(2, prompts);
        assertEquals(1, creditHeals);
        assertEquals(List.of(121, 101), destinations);
        assertFalse(event.running(), event::where);
        assertNull(state.prologue());
        assertEquals(101, state.var(31));
        assertTrue(state.sw(514) && state.sw(18) && state.sw(22));
        assertFalse(state.sw(ending) || state.sw(7));
    }

    @ParameterizedTest @ValueSource(ints = {512, 513})
    void creditsResetHiddenProgressAndOnlyGUnlocksTheNextRoute(int result) {
        ending = result;
        state.setSw(result, true);
        state.setSw(514, true);
        state.setSw(517, true);
        state.setSw(523, true);
        state.setVar(8, 3);
        state.setVar(9, 10);
        state.setVar(10, 6);
        state.add('a', 131, 2);
        destinations.add(121);
        start(121, 1);
        int prompts = 0;
        boolean after = false;
        for (int tick = 0; tick < 500 && event.running(); tick++) {
            event.tick();
            save();
            if (event.awaiting()) {
                reopen();
                prompts++;
                event.answer(0);
                save();
            } else if (!after && currentMap() == 101 && event.running()) {
                reload();
                after = true;
            }
        }
        assertTrue(after);
        assertEquals(2, prompts);
        assertEquals(1, creditHeals);
        assertFalse(event.running());
        assertEquals(List.of(121, 101), destinations);
        assertFalse(state.sw(514) || state.sw(517) || state.sw(523) || state.sw(result));
        assertEquals(result == 513, state.sw(524));
        assertEquals(1, state.var(8));
        assertEquals(0, state.var(9));
        assertEquals(0, state.var(10));
        assertEquals(1, state.count('a', 131));
    }
}
