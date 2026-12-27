package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Drive the actual Library menu, including CE80's joined choices and the two autoruns. */
class NodEndingTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private final List<Integer> maps = new ArrayList<>(List.of(101));
    private List<String> options;
    private int menus, leave, credits;

    public StoryState state() { return state; }
    public int currentMap() { return maps.getLast(); }
    public void transfer(int map, int x, int y, int dir) {
        maps.add(map);
        switch (map) {
            case 191, 192 -> assertEquals(List.of(21, 25, 8), List.of(x, y, dir));
            case 121 -> {
                assertTrue(state.sw(508));
                assertEquals(List.of(14, 13), List.of(x, y));
            }
            case 101 -> assertEquals(List.of(21, 19, 2), List.of(x, y, dir));
            default -> fail("Unexpected map " + map);
        }
    }
    public int gameData(int type, int a, int b, int map, int id) {
        return type == 7 && a == 0 ? currentMap() : 0;
    }
    public void message(String face, int index, int position, String text, List<String> choices, int cancel) {
        options = choices;
        if (currentMap() == 121) credits++;
    }

    private void runPage(int id, int page) {
        int map = currentMap();
        var original = StoryData.event(map, id);
        var active = state.page(map, original);
        assertSame(original.pages().get(page), active);
        var event = new Interpreter(this, map, id, active.list());
        state.beginPrologue(event, page);
        for (int tick = 0; tick < 3000 && event.running(); tick++) {
            event.tick();
            state.checkpointPrologue(event);
            if (!event.awaiting()) continue;
            int answer = 0;
            if (!options.isEmpty()) {
                menus++;
                if (menus == 1) answer = 2; // covenant
                else if (menus == 2) {
                    assertEquals(6, options.size());
                    answer = 4;
                } else {
                    assertEquals(2, options.size());
                    var before = options;
                    var codec = StoryState.TYPE.codecFactory().create(null);
                    var data = codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
                    state = codec.parse(NbtOps.INSTANCE, data).getOrThrow();
                    assertNotNull(state.prologue(), event::where);
                    event = state.prologue().resume(this);
                    assertNotNull(event);
                    event.tick();
                    assertTrue(event.awaiting());
                    assertEquals(before, options);
                    if (leave == menus - 2) answer = 1;
                }
            }
            event.answer(answer);
            state.checkpointPrologue(event);
        }
        assertFalse(event.running(), event::where);
        assertNull(state.prologue());
    }

    private void checkRanks(int belowThreshold) {
        for (int id : List.of(68, 69, 70, 71, 72, 74, 75, 81, 100))
            state.setVar(id, id == belowThreshold ? 2 : 3);
        state.setVar(73, 3); // a different covenant cannot substitute for a missing one
        var update = new Interpreter(this, 101, 0, StoryData.common(34).list());
        for (int i = 0; i < 100 && update.running(); i++) update.tick();
        assertFalse(update.running(), update::where);
        assertEquals(belowThreshold == 0, state.sw(516));
    }

    @ParameterizedTest @ValueSource(ints = {68, 69, 70, 71, 72, 74, 75, 81, 100})
    void eachRequiredCovenantMatters(int missing) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        checkRanks(missing);
    }

    @ParameterizedTest @ValueSource(ints = {0, 1, 2, 3, 4, 5})
    void endingBOrLeaveAtEachConfirmation(int exit) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        leave = exit;
        state.setSelf(101, 9, "A", true);
        state.setSw(157, true);
        checkRanks(exit == 4 ? 81 : 0);
        state.setSw(514, exit == 5);
        state.setVar(38, 30);
        runPage(9, 2);
        assertEquals(40, state.var(38));
        assertEquals(exit == 0 ? 5 : exit <= 3 ? 2 + exit : 2, menus);
        if (exit != 0) {
            assertEquals(List.of(101), maps);
            assertFalse(state.sw(508));
            return;
        }
        assertTrue(state.sw(502));
        runPage(2, 0);
        runPage(2, 0);
        runPage(1, 0);
        assertEquals(2, credits);
        assertEquals(List.of(101, 191, 192, 121, 101), maps);
        assertTrue(state.sw(514));
        assertFalse(state.sw(508));
    }
}
