package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class TelescopeTest implements Interpreter.Host {
    private final Telescope view = new Telescope();
    private final StoryState story = new StoryState();
    private int token, transfers;

    public StoryState state() { return story; }
    public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {}
    public void screen(String op, int[] args, String name) {
        if (op.equals("pic")) {
            assertEquals(1, args[0]);
            assertEquals("月", name);
            token = view.open();
        } else if (op.equals("erase")) {
            assertEquals(1, args[0]);
            view.close(story);
        }
    }
    public void transfer(int map, int x, int y, int dir) {
        assertFalse(view.active());
        assertEquals(List.of(17, 10, 18, 8), List.of(map, x, y, dir));
        transfers++;
    }

    private StoryData.Page page(int event) { return story.page(9, StoryData.event(9, event)); }

    private void runEvent(int id, int choice) {
        var in = new Interpreter(this, 9, id, page(id).list());
        for (int i = 0; i < 150 && in.running(); i++) {
            in.tick();
            if (in.awaiting()) in.answer(choice);
        }
        assertFalse(in.running(), in::where);
    }

    @Test void declinedViewCancelRetryAndSecret() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        story.setVar(StoryState.SEN, 1);
        runEvent(25, 1);
        assertFalse(view.active());
        assertFalse(story.sw(393));
        runEvent(25, 0);
        assertTrue(story.sw(393));
        assertNull(page(44));
        int first = token;
        assertTrue(view.accepts(first));
        view.close(story);
        story.setVar(StoryState.SEN, 0);
        for (int attempt = 0; attempt < 2; attempt++) {
            runEvent(25, 0);
            assertFalse(view.accepts(first));
            assertTrue(view.accepts(token));
            var timer = Interpreter.parallelPage(this, 9, 44, page(44), false);
            timer.tick();
            for (int i = 0; i < 180; i++) timer.tick();
            assertFalse(story.sw(394));
            if (attempt == 0) {
                view.close(story);
                assertNull(page(44));
                assertNull(page(43));
            } else {
                for (int i = 0; i < 40 && timer.running(); i++) timer.tick();
                assertTrue(story.sw(394));
                runEvent(43, 0);
                assertEquals(1, transfers);
                assertNull(page(43));
                assertNull(page(44));
            }
        }
    }

    @Test void mapChangeAndReloadDiscardUnfinishedView() {
        view.open();
        story.setSw(393, true);
        assertFalse(view.interrupted(story, 9));
        assertTrue(view.interrupted(story, 17));
        view.reset();
        story.setSw(394, true);
        assertTrue(view.interrupted(story, 9));
        view.close(story);
        assertFalse(story.sw(393));
        assertFalse(story.sw(394));
        assertFalse(view.interrupted(story, 9));
    }
}
