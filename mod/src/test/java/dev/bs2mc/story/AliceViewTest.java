package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class AliceViewTest implements Interpreter.Host {
    private final StoryState state = new StoryState();
    private final List<Integer> turns = new ArrayList<>();
    private Interpreter scene;
    private int page;
    private int destination;

    public StoryState state() { return state; }
    public void transfer(int map, int x, int y, int dir) { destination = map; }
    public void message(String face, int index, int position, String text, List<String> choices, int cancel) {
        if (AliceView.reveal(scene, page)) {
            turns.add(scene.cursors().getFirst().index());
            assertFalse(face.isEmpty());
            assertTrue(AliceView.reveal(scene, page)); // A second reader of this same prompt.
        }
    }

    private void runPage(int variant) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        state.setVar(8, variant);
        var event = StoryData.event(110, 8);
        var active = state.page(110, event);
        page = event.pages().indexOf(active);
        assertEquals(variant, page);
        scene = new Interpreter(this, 110, 8, active.list());
        for (int tick = 0; tick < 2000 && scene.running(); tick++) {
            scene.tick();
            if (scene.awaiting()) scene.answer(0);
        }
        assertFalse(scene.running(), scene::where);
    }

    @Test void daughter() {
        runPage(1);
        assertEquals(List.of(30), turns);
    }

    @Test void sister() {
        runPage(2);
        assertEquals(List.of(35), turns);
    }

    @Test void mother() {
        runPage(3);
        assertEquals(List.of(28), turns);
    }

    @Test void skipDoesNotTurnEvenAfterChoosingAlice() {
        runPage(0);
        assertEquals(1, destination);
        assertTrue(turns.isEmpty());
    }
}
