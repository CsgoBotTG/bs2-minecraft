package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.story.StoryData.Cmd;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class TroopConditionTest implements Interpreter.Host, Interpreter.Troop {
    private final StoryState state = new StoryState();
    private final List<Cmd> commands = new ArrayList<>();
    private final List<String> messages = new ArrayList<>();
    private Set<Integer> alive = Set.of(), dead = Set.of();
    private int stateOnFirst;

    public StoryState state() { return state; }
    public void transfer(int map, int x, int y, int dir) { fail(); }
    public void message(String face, int index, int position, String text, List<String> choices, int cancel) {
        messages.add(text);
    }
    public void command(int code, Cmd c) { commands.add(c); }
    public boolean enemyCondition(int member, int test, int id) {
        if (test == 0) return alive.contains(member);
        assertEquals(1, test);
        return id == 1 ? dead.contains(member) : member == 0 && id == stateOnFirst;
    }

    private void run(int troop, int page) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        messages.clear();
        commands.clear();
        var in = new Interpreter(this, 0, 0, StoryData.troop(troop).pages().get(page).list()).troop(troop, page, this);
        for (int tick = 0; tick < 100 && in.running(); tick++) {
            in.tick();
            if (in.awaiting()) in.answer(0);
        }
        assertFalse(in.running(), in::where);
        assertFalse(in.skippedKinds().containsKey("if 5"));
    }

    @Test void reinforcementUsesTheNextUnoccupiedSlotAndStopsWhenAllAreAlive() {
        for (int member = 1; member <= 2; member++) {
            alive = member == 1 ? Set.of(0) : Set.of(0, 1);
            run(24, 1);
            assertEquals(List.of(335, 334), commands.stream().map(Cmd::code).toList());
            for (Cmd c : commands) assertEquals(member, c.i(0));
            assertTrue(messages.isEmpty());
        }
        alive = Set.of(0, 1, 2, 3);
        for (int id : new int[]{24, 179}) {
            state.setSw(30, true);
            run(id, id == 24 ? 1 : 2);
            assertTrue(commands.isEmpty());
            assertFalse(state.sw(30));
            assertEquals(List.of("Но никто не пришёл!\\|\\|\\^"), messages);
        }
    }

    @Test void gravediggerNoticeKeepsBothTheAnimationAndThePostMessageState() {
        state.setVar(4, 1);
        run(42, 1);
        assertEquals(List.of(337, 335, 333, 333), commands.stream().map(Cmd::code).toList());
        assertEquals(List.of(0, 243), commands.getFirst().params());
        assertEquals(List.of(1, 0, 10), commands.getLast().params());
        assertTrue(messages.getFirst().endsWith("\\|\\|\\^"));
        state.setSw(70, true);
        run(42, 1);
        assertTrue(commands.isEmpty() && messages.isEmpty());
    }

    @Test void cakeIsOnlyConsumedIfAlreadyAlive() {
        for (int id : new int[]{196, 197, 316}) {
            alive = Set.of(0);
            run(id, 1);
            assertEquals(List.of(335, 334), commands.stream().map(Cmd::code).toList());
            assertEquals(1, commands.getLast().i(0));
            alive = Set.of(0, 1);
            run(id, 1);
            assertEquals(List.of(337, 333, 334), commands.stream().map(Cmd::code).toList());
            assertEquals(List.of(1, 56), commands.getFirst().params());
            assertEquals(0, commands.getLast().i(0));
            assertTrue(messages.getFirst().endsWith("\\|\\|\\^"));
        }
    }

    @Test void livingAlliesAreNotRefilledAndDeathChecksArePerSlot() {
        alive = Set.of(1);
        run(310, 1);
        assertEquals(List.of(335, 334), commands.stream().map(Cmd::code).toList());
        assertTrue(commands.stream().allMatch(c -> c.i(0) == 2));
        for (int id : new int[]{332, 333}) {
            dead = Set.of(0, 2, 3, 4);
            run(id, 1);
            assertTrue(state.sw(559));
            assertEquals(List.of(1, 1, 118), commands.getFirst().params());
            dead = Set.of(0, 2, 3);
            run(id, 1);
            assertFalse(state.sw(559));
            assertEquals(List.of(1, 0, 118), commands.getFirst().params());
        }
    }

    @Test void exactStateAndElseBranchUseOppositeOperations() {
        stateOnFirst = 113;
        run(341, 3);
        assertEquals(List.of(0, 1, 114), commands.getFirst().params());
        stateOnFirst = 114;
        run(341, 3);
        assertEquals(List.of(0, 0, 114), commands.getFirst().params());
    }

    @Test void malformedIndexOrMissingBattleCannotReadSlotZero() {
        var line = new Cmd(111, 0, List.of(5, 0, 0, 1));
        alive = Set.of(0);
        for (var c : List.of(line, new Cmd(111, 0, List.of(5, -1, 0)), new Cmd(111, 0, List.of(5, "?", 0)),
                new Cmd(111, 0, List.of(5, 0, 2)), new Cmd(111, 0, List.of(5, 0, 1)))) {
            state.setSw(30, false);
            var in = new Interpreter(this, 0, 0, List.of(c, new Cmd(121, 1, List.of(30, 30, 0)),
                    new Cmd(412, 0, List.of())));
            if (c != line) in.troop(this);
            in.tick();
            assertFalse(state.sw(30));
            assertEquals(1, in.skipped());
        }
    }
}
