package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.data.RObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class FlyoverTest {
    @Test void nestApproachClearsTheParapetAndLandsOnTheDialogueCell() {
        var pl = new MapEvents.Place(5, 31, 0, 15, 0, 0, 1);
        double previous = pl.z();
        for (int i = 0; i <= 256; i++) {
            var pos = MapEvents.nestApproach(pl, i / 32.0);
            assertTrue(pos.z() >= previous && pos.z() <= 31);
            if (pos.z() <= 30.3) assertTrue(pos.y() > 4);
            previous = pos.z();
        }
        var end = MapEvents.nestApproach(pl, 8);
        assertEquals(31, end.z());
        assertEquals(0, end.y());
    }

    @Test void onlyLutwidgeBirdUsesTheElevatedPath() {
        assertTrue(MapEvents.flyover(2, 87));
        assertFalse(MapEvents.flyover(2, 88));
        assertFalse(MapEvents.flyover(1, 87));
        var pl = new MapEvents.Place(87, 111, 12.02, 63, 0, 0, 1.25F);
        var middle = MapEvents.flightAt(pl, 8);
        assertEquals(141, middle.x());
        assertTrue(middle.y() > MapEvents.flightAt(pl, 0).y());
        assertTrue(middle.y() > MapEvents.flightAt(pl, 16).y());
        int[] patterns = {0, 1, 2, 1};
        for (int i = 1; i <= 16; i++) {
            var before = MapEvents.flightAt(pl, i - 1);
            var after = MapEvents.flightAt(pl, i);
            assertTrue(after.x() < before.x() && after.z() < before.z());
            assertEquals(patterns[i % 4], MapEvents.wingPattern(i));
        }
    }

    @AfterEach void reset() { EventMotion.reset(); }

    @Test void originalRouteIsSixteenStepsNorthThenHide() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var bird = StoryData.event(2, 87).pages().getFirst();
        assertEquals("$ジャブジャブ", bird.characterName());
        assertEquals(2, bird.priority());
        var scene = StoryData.event(2, 88).pages().getFirst();
        assertEquals(4, scene.trigger());
        var route = scene.list().stream().filter(c -> c.code() == 205).findFirst().orElseThrow();
        assertEquals(87, route.i(0));
        var commands = ((RObject) route.params().get(1)).list("list");
        assertEquals(16, commands.stream().filter(o -> o instanceof RObject r && r.i("code") == 4).count());
        assertEquals(5, commands.stream().filter(o -> o instanceof RObject r && r.i("code") == 44).count());
        assertTrue(scene.list().stream().anyMatch(c -> c.code() == 121 && c.i(0) == 458 && c.i(2) == 0));
    }

    @Test void northboundRouteDrivesTheDrawingUntilTheBlankPageWins() { flight(false); }

    @Test void multiplayerAfterReadinessUsesTheSameRoute() { flight(true); }

    private void flight(boolean multiplayer) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var state = new StoryState();
        state.setVar(38, 100);
        var bird = StoryData.event(2, 87);
        var scene = StoryData.event(2, 88);
        assertNull(state.page(2, bird));
        assertNull(state.page(2, scene));
        state.setSw(457, true);
        var st = EventMotion.of(2, bird, state.page(2, bird));
        var host = new Interpreter.Host() {
            @Override public StoryState state() { return state; }
            @Override public void transfer(int map, int x, int y, int dir) { fail(); }
            @Override public void message(String face, int index, int pos, String text, List<String> choices, int cancel) { fail(); }
            @Override public BooleanSupplier route(int target, RObject route, int map, int id) {
                assertEquals(87, target);
                return EventMotion.start(map, bird, state.page(map, bird), route);
            }
        };
        var in = Interpreter.parallelPage(host, 2, 88, state.page(2, scene), multiplayer);
        for (int tick = 0; tick < (multiplayer ? 22 : 32); tick++) {
            in.tick();
            assertNull(st.route);
            assertFalse(state.sw(458));
        }
        double steps = 0;
        for (int i = 0; i < 90 && in.running(); i++) {
            in.tick();
            EventMotion.tick(2, state, List.of(new int[] {70, 26}));
            double now = MapEvents.flightSteps(bird, st);
            assertTrue(now >= steps && now - steps <= 0.375);
            if (now < 16) assertFalse(state.sw(458));
            steps = now;
        }
        assertEquals(16, steps);
        assertArrayEquals(new int[] {55, 15}, EventMotion.cell(2, 87));
        assertTrue(state.sw(458));
        assertSame(bird.pages().get(1), state.page(2, bird));
        assertSame(scene.pages().get(1), state.page(2, scene));
        state.setSw(458, false);
        state.setSw(14, true);
        assertSame(bird.pages().get(2), state.page(2, bird));
        assertSame(scene.pages().get(2), state.page(2, scene));
    }
}
