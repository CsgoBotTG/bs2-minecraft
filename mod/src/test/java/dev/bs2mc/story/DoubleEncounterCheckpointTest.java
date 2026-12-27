package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DoubleEncounterCheckpointTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private Interpreter scene;
    private int page, questions, answer, lose;
    private final List<Integer> fights = new ArrayList<>();

    public StoryState state() { return state; }
    public int currentMap() { return 273; }
    public void message(String face, int index, int position, String text, List<String> choices, int cancel) {
        answer = page == 0 && !choices.isEmpty() && ++questions == 2 ? 1 : 0;
    }
    public void transfer(int map, int x, int y, int dir) { assertEquals(273, map); }
    public Interpreter.Battle battle(int troop, boolean escape, boolean canLose, boolean boss, int map, int id) {
        fights.add(troop);
        state.setBattle(scene.checkpoint(map, page, troop));
        assertNull(state.afterBattle());
        return () -> troop == lose ? 2 : 0;
    }
    public void battleOver(int result) { state.finishBattle(result); }

    @ParameterizedTest @CsvSource({"0,0", "1,0", "0,372", "0,373", "1,373"})
    void eachPhaseResumesOnceWithItsOwnCompanionCleanup(int source, int defeat) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        lose = defeat;
        state.setVar(31, 273);
        state.setSw(525, true);
        state.setSw(527, source == 1);
        page = source;
        var e = StoryData.event(273, 6);
        assertSame(e.pages().get(page), state.page(273, e));
        scene = new Interpreter(this, 273, 6, e.pages().get(page).list());
        int resumed = 0;
        for (int n = 0; n < 5000 && scene.running(); n++) {
            scene.tick();
            state.checkpointOutcome(scene);
            if (scene.awaiting() && resumed < fights.size()) {
                assertEquals(fights.getLast() != lose, state.hasCompanion(107));
                assertEquals(fights.getLast() != lose, state.hasCompanion(108));
                var codec = StoryState.TYPE.codecFactory().create(null);
                var data = codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
                state = codec.parse(NbtOps.INSTANCE, data).getOrThrow();
                var saved = state.afterBattle();
                assertNotNull(saved, scene::where);
                scene = Interpreter.resumeOutcome(this, saved, saved.root());
                assertNotNull(scene);
                resumed++;
                continue;
            }
            if (scene.awaiting()) scene.answer(answer);
        }
        assertFalse(scene.running(), scene::where);
        assertFalse(state.pendingEncounter());
        assertEquals(lose == 372 ? List.of(372) : page == 0 ? List.of(372, 373) : List.of(373), fights);
        assertEquals(fights.size(), resumed);
        assertEquals(lose == 0, state.sw(526));
        assertEquals(page == 1 || lose == 373, state.sw(527));
        assertEquals(lose == 0 ? 0 : 1, state.var(39));
        assertEquals(lose == 0 ? 0 : 1, state.count('i', 79));
        assertFalse(state.hasCompanion(107));
        assertFalse(state.hasCompanion(108));
    }
}
