package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The original room menus run under CE353. Each selected answer simulates a separate key press. */
class HouseMedicineTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private final ParallelCommons parallel = new ParallelCommons();
    private final List<Integer> arrivals = new ArrayList<>();
    private int map = 378;
    private List<Integer> landing;
    private boolean pressed, choice;

    public StoryState state() { return state; }
    public int currentMap() { return map; }
    public boolean pressed(int button) { return button == 13 && pressed; }
    public void message(String face, int index, int pos, String text, List<String> options, int cancel) {
        choice = !options.isEmpty();
    }
    public void transfer(int dest, int x, int y, int direction) {
        arrivals.add(dest);
        landing = List.of(dest, x, y, direction);
        map = dest;
    }

    @BeforeEach void intro() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var intro = state.page(map, StoryData.event(map, 1));
        run(new Interpreter(this, map, 1, intro.list()), null);
        assertEquals(1, state.var(892));
    }

    private void reload() {
        var codec = StoryState.TYPE.codecFactory().create(null);
        var data = codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
        state = codec.parse(NbtOps.INSTANCE, data).getOrThrow();
        parallel.clear();
    }

    private void input(boolean down) {
        pressed = down;
        parallel.tick(map, false, List.of(StoryData.common(353)), this);
    }

    private void run(Interpreter in, BooleanSupplier restart, int... answers) {
        int next = 0;
        boolean restored = false;
        for (int tick = 0; tick < 2400 && in.running(); tick++) {
            input(state.sw(959));
            in.tick();
            state.checkpointPrologue(in);
            if (restart != null && !restored && in.awaiting() && restart.getAsBoolean()) {
                reload();
                var saved = state.prologue();
                assertNotNull(saved, in::where);
                in = saved.resume(this);
                assertNotNull(in);
                restored = true;
                continue;
            }
            if (in.awaiting()) {
                if (choice) assertTrue(next < answers.length, in::where);
                in.answer(choice ? answers[next++] : 0);
                state.checkpointPrologue(in);
            }
        }
        assertFalse(in.running(), in::where);
        assertEquals(restart != null, restored);
        assertEquals(answers.length, next);
        assertNull(state.prologue());
        assertFalse(state.sw(958) || state.sw(960));
        if (state.sw(947)) assertFalse(state.sw(959));
    }

    private void select(BooleanSupplier restart, int... answers) {
        input(true);
        var menu = StoryData.common(state.sw(982) ? 357 : 354);
        assertTrue(state.sw(menu.switchId()));
        var in = new Interpreter(this, map, 0, menu.list());
        state.beginPrologue(in, menu.id());
        run(in, restart, answers);
    }

    private void choose(int... answers) { select(null, answers); }

    private void secondNight() {
        choose(2); // upstairs
        choose(4); // own room in the joined six-option menu
        assertEquals(383, map);
        for (int i = 0; i < 4; i++) choose(0); // three actions per inspection
        assertTrue(state.sw(957));
        assertEquals(0, state.count('i', 303));
        choose(0, 0); // take the key once
        for (int i = 0; i < 3; i++) {
            choose(0);
            assertEquals(1, state.count('i', 303));
        }
        assertEquals(2, state.var(892));
        assertTrue(state.sw(956));
        for (int i = 0; i < 4; i++) choose(0);
        assertTrue(state.sw(957));
        assertEquals(0, state.var(893));
        assertEquals(0, state.count('i', 303));
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void medicineUnlocksTheNextDayEvenAfterRestartAtEdithsChoice(boolean restart) {
        secondNight();
        choose(2);
        choose(3); // request
        assertTrue(state.sw(970));
        choose(5);
        choose(1);
        assertEquals(379, map);
        for (int i = 1; i <= 3; i++) {
            choose(0);
            assertEquals(i, state.var(894));
            assertFalse(state.sw(972));
        }
        choose(0, 0);
        assertTrue(state.sw(972));
        assertFalse(state.sw(973));
        reload();
        choose(1);
        choose(2);
        assertEquals(382, map);
        assertEquals(10, state.var(893));
        arrivals.clear();
        select(restart ? () -> map == 385 && state.sw(954) && state.sw(973) && choice : null, 3, 1);
        assertEquals(List.of(385, 382), arrivals);
        assertTrue(state.sw(973) && state.sw(949));
        assertFalse(state.sw(954));
        assertEquals(11, state.var(893));
        choose(5);
        assertEquals(3, state.var(892));
        assertTrue(state.sw(956));
        choose(2);
        choose(5);
        choose(1);
        choose(1);
        assertTrue(state.sw(975));
        assertEquals(1, state.count('i', 303));
        choose(3);
        assertEquals(5, state.var(893));
        for (int i = 5; i < 12; i++) choose(0);
        choose(2);
        assertTrue(state.sw(957));
        select(restart ? () -> map == 380 && !state.sw(947) && choice : null, 1, 0, restart ? 1 : 0);
        finishHouse(993);
    }

    @Test void restartInTheLockedVestibuleRestoresTheSceneThatReleasesInput() {
        state.setSw(981, true);
        choose(1); // CE355 switches from CE354 to CE357
        choose(1);
        select(() -> map == 381 && state.sw(959) && !state.sw(960), 3);
        assertTrue(state.sw(988));
        assertEquals(2, state.var(893));
        choose(-1);
        assertEquals(2, state.var(893));
    }

    private void finishHouse(int ending) {
        assertEquals(List.of(378, 8, 7, 0), landing);
        assertFalse(state.sw(947));
        for (int flag : List.of(990, 992, 993)) assertEquals(ending == flag, state.sw(flag));
        var exit = StoryData.event(378, 1);
        var active = state.page(378, exit);
        assertEquals(3, active.trigger());
        run(new Interpreter(this, 378, 1, active.list()), null);
        assertEquals(List.of(356, 20, 8, 2), landing);
        assertTrue(state.sw(994));
        assertEquals(0, state.count('i', 303));
        var wake = StoryData.event(356, 30);
        var page = state.page(356, wake);
        assertEquals(3, page.trigger());
        run(new Interpreter(this, 356, 30, page.list()), null, 0);
        assertEquals(List.of(356, 4, 16, 6), landing);
        reload();
        assertEquals(3, state.var(891));
        assertSame(exit.pages().getLast(), state.page(378, exit));
        assertSame(wake.pages().getLast(), state.page(356, wake));
        input(true);
        assertFalse(state.sw(958) || state.sw(960));
    }

    private void reachThirdDayWithoutVisitingSisters() {
        secondNight();
        choose(0, 0);
        for (int i = 0; i < 3; i++) choose(0);
        assertEquals(3, state.var(892));
        assertTrue(state.sw(991));
    }

    @Test void thirdDayExitStillWorksAfterTheQuestionIsRestored() {
        reachThirdDayWithoutVisitingSisters();
        choose(2);
        choose(5);
        choose(3);
        assertEquals(381, map);
        select(() -> state.sw(959) && choice, 0, 0, 1);
        finishHouse(992);
    }

    @Test void theFourthDayKeyIsGrantedOnceAndEachFailedExitReducesTheCounterByThree() {
        reachThirdDayWithoutVisitingSisters();
        for (int i = 0; i < 4; i++) choose(0);
        assertFalse(state.sw(991));
        choose(0, 0);
        for (int i = 0; i < 3; i++) choose(0);
        assertEquals(4, state.var(892));
        assertEquals(382, map);
        assertTrue(state.sw(981));
        assertEquals(0, state.count('i', 303));
        choose(5);
        choose(1);
        assertTrue(state.sw(982));
        assertEquals(0, state.var(893));
        choose(0, 0);
        assertTrue(state.sw(986));
        choose(1);
        choose(2);
        if (state.sw(987)) choose(0);
        choose(2);
        assertEquals(384, map);
        choose(1, 0);
        assertTrue(state.sw(985));
        reload();
        choose(1);
        assertEquals(1, state.count('i', 303));
        choose(2);
        if (state.sw(987)) choose(0);
        choose(5);
        choose(3);
        assertEquals(381, map);
        for (int i = 0; i < 6 && state.var(893) > 0; i++) {
            int before = state.var(893);
            choose(0, 0);
            assertEquals(381, map);
            assertEquals(before - 3, state.var(893));
            assertFalse(state.sw(990));
        }
        assertTrue(state.var(893) <= 0);
        choose(0, 0);
        finishHouse(990);
    }
}
