package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.data.RObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PlaytestFallTest {
    @BeforeEach void game() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    private static final class Host implements Interpreter.Host {
        final StoryState story = new StoryState();
        boolean god, ring;
        int steps, destination;

        Host() { addGold(35924); }
        public StoryState state() { return story; }
        public boolean protectsFall() { return god; }
        public boolean actorCondition(int actor, int test, int value) {
            return ring && actor == 1 && test == 5 && value == 101;
        }
        public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {}
        public void transfer(int map, int x, int y, int dir) { destination = map; }
        public BooleanSupplier route(int target, RObject route, int map, int event) {
            if (target == -1) for (Object move : route.list("list"))
                if (move instanceof RObject cmd && cmd.i("code") == 1) steps++;
            return null;
        }

        void play(int map, int event, List<StoryData.Cmd> list) {
            var runner = new Interpreter(this, map, event, list);
            for (int t = 0; t < 500 && runner.running(); t++) {
                runner.tick();
                if (runner.awaiting()) runner.answer(0);
            }
            assertFalse(runner.running(), runner::where);
        }
    }

    @Test void sewerKeepsBothSlidesWithoutFakingTheRingOrDisablingDeath() {
        for (int region : new int[] {7, 8}) {
            int ce = StoryData.regionCalls(56).get(region)[0];
            assertEquals(region == 7 ? 78 : 79, ce);
            var list = StoryData.common(ce).list();
            var h = new Host();
            h.god = true;
            h.play(56, 0, list);
            assertEquals(region == 7 ? 11 : 21, h.steps);
            assertEquals(35924, h.gold());
            assertEquals(0, h.destination);
            assertFalse(h.story.sw(23));

            h.god = false;
            h.ring = true;
            h.play(56, 0, list);
            assertTrue(h.story.sw(23));
            assertEquals(35924, h.gold());
            assertEquals(0, h.destination);

            h.ring = false;
            h.play(56, 0, list);
            assertFalse(h.story.sw(23));
            assertEquals(0, h.gold());
            assertEquals(101, h.destination);
        }
    }

    @Test void otherFallsKeepTheirOwnMovementAndTransfer() {
        var h = new Host();
        h.god = true;
        h.play(1, 72, StoryData.event(1, 72).pages().getFirst().list());
        assertTrue(h.steps > 0);
        assertEquals(0, h.destination);
        h.play(159, 0, StoryData.common(197).list());
        assertEquals(156, h.destination);
        assertEquals(35924, h.gold());
    }

    @Test void dialogueAndScriptedDeathsStayUnchangedInGodMode() {
        assertFalse(PlaytestFall.matches(StoryData.event(80, 14).pages().get(4).list(), 2));
        assertFalse(PlaytestFall.matches(StoryData.event(152, 71).pages().get(4).list(), 3));
        var h = new Host();
        h.god = true;
        h.play(56, 0, StoryData.common(11).list());
        assertEquals(0, h.gold());
        assertEquals(101, h.destination);
    }
}
