package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class ScrollTest implements Interpreter.Host {
    private final StoryState state = new StoryState();
    private final List<String> cues = new ArrayList<>();
    private int tick;

    @Override public StoryState state() { return state; }
    @Override public void transfer(int map, int x, int y, int dir) { fail("unexpected transfer"); }
    @Override public void screen(String op, int[] args, String name) {
        if (op.equals("scroll")) {
            assertEquals(2, args[0]);
            assertEquals(58, args[1]);
            assertEquals(15, args[3]);
            assertEquals(20, args[4]);
            cues.add(tick + ":scroll:" + args[2] + ":" + args[5]);
        }
    }
    @Override public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {
        cues.add(tick + ":call");
    }
    @Override public int animation(int target, int id, int map, int event) {
        cues.add(tick + ":anim:" + target + ":" + id);
        return 40;
    }

    @Test
    void consecutiveScrollsWaitOnlyForThePreviousOne() {
        var runner = new Interpreter(this, 2, 58, List.of(
                new StoryData.Cmd(204, 0, List.of(2, 15, 6)),
                new StoryData.Cmd(204, 0, List.of(8, 15, 6))));
        for (tick = 0; tick <= 20; tick++) runner.tick();
        assertFalse(runner.running());
        assertEquals(List.of("0:scroll:2:0", "20:scroll:8:0"), cues);
    }

    @Test
    void mirrorCallOverlapsPanAndDoesNotAddAnotherWaitAfterReading() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var pages = StoryData.event(2, 58).pages();
        for (int page = 0; page <= 1; page++) {
            cues.clear();
            state.setVar(38, page == 0 ? 31 : 0);
            var list = pages.get(page).list();
            var runner = new Interpreter(this, 2, 58, list.subList(page == 0 ? 22 : 53, list.size()));
            for (tick = 0; tick < 150 && runner.running(); tick++) {
                runner.tick();
                if (runner.awaiting() && (page == 0 || tick == 36)) runner.answer(0);
            }
            assertFalse(runner.running());
            if (page == 0) assertEquals(List.of("0:scroll:2:0", "0:call", "20:scroll:8:0"), cues);
            else assertEquals(List.of("0:scroll:2:0", "0:call", "37:scroll:8:109", "37:anim:7:109"), cues);
        }
    }
}
