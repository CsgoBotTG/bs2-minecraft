package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** One simulated key press per house menu. Room changes and scene locks come from CE353–358. */
class ParallelCommonsHouseTest implements Interpreter.Host {
    private final ParallelCommons parallel = new ParallelCommons();
    private StoryState state = new StoryState();
    private int map = 378;
    private boolean jump, choosing;

    public StoryState state() { return state; }
    public int currentMap() { return map; }
    public boolean pressed(int key) { return key == 13 && jump; }
    public void message(String face, int index, int pos, String text, List<String> options, int cancel) {
        choosing = !options.isEmpty();
    }
    public void transfer(int dest, int x, int y, int dir) { map = dest; }

    @BeforeEach void arrive() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var entrance = StoryData.event(map, 1);
        var intro = state.page(map, entrance);
        assertEquals(3, intro.trigger());
        run(new Interpreter(this, map, 1, intro.list()), 0);
        assertTrue(state.self(map, 1, "A"));
        assertTrue(state.sw(947) && state.sw(948) && state.sw(956));
        assertEquals(1, state.var(892));
    }

    private void reload() {
        var codec = StoryState.TYPE.codecFactory().create(null);
        var saved = codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
        state = codec.parse(NbtOps.INSTANCE, saved).getOrThrow();
        parallel.clear();
    }

    private void input(boolean down) {
        jump = down;
        parallel.tick(map, false, List.of(StoryData.common(353)), this);
    }

    private void run(Interpreter in, int answer) {
        for (int tick = 0; tick < 2400 && in.running(); tick++) {
            input(state.sw(959)); // a press during a locked cutscene must not queue another menu
            in.tick();
            if (in.awaiting()) in.answer(choosing ? answer : 0);
        }
        assertFalse(in.running(), in::where);
        assertFalse(state.sw(958) || state.sw(959) || state.sw(960));
    }

    private void choose(int id, int answer) {
        input(true);
        var menu = StoryData.common(id);
        assertEquals(1, menu.trigger());
        assertTrue(state.sw(menu.switchId()));
        assertFalse(state.sw(id == 354 ? 960 : 958));
        run(new Interpreter(this, map, 0, menu.list()), answer);
    }

    @Test void cancelAndReloadDoNotSpendAnActionOrPreventTheTwelfthActionFromStartingNight() {
        choose(354, -1);
        assertEquals(0, state.var(893));
        choose(354, 1);
        assertEquals(379, map);
        assertTrue(state.sw(950));
        choose(354, 0);
        assertTrue(state.sw(964));
        choose(354, 3);
        assertEquals(380, map);
        assertTrue(state.sw(948));
        for (int i = 3; i < 11; i++) {
            assertEquals(i, state.var(893));
            choose(354, 0);
        }
        reload();
        assertEquals(11, state.var(893));
        assertEquals(1, state.count('i', 303));
        choose(354, 0);
        assertEquals(383, map);
        assertEquals(0, state.var(893));
        assertTrue(state.sw(952) && state.sw(957));
        assertFalse(state.sw(948) || state.sw(956));
        assertEquals(0, state.count('i', 303));
    }

    @Test void collapseInTheLoungeSwitchesMenusAndTheVestibuleSceneReleasesInput() {
        state.setSw(981, true);
        choose(354, 1);
        assertEquals(379, map);
        assertTrue(state.sw(982));
        assertEquals(0, state.var(893));
        reload();
        choose(357, 1);
        assertEquals(380, map);
        choose(357, 3);
        assertEquals(381, map);
        assertTrue(state.sw(951) && state.sw(988));
        assertEquals(2, state.var(893));
        choose(357, -1);
        assertEquals(2, state.var(893));
    }
}
