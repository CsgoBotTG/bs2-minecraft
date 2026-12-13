package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.data.RObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class DoorAudioTest implements Interpreter.Host {
    private final StoryState state = new StoryState();
    private final List<String> signals = new ArrayList<>();

    @AfterEach
    void clear() { EventMotion.forget(1); }

    @Test void theShaftEndsDirectlyOverTheSearchableBody() {
        var start = new MapEvents.Place(8, 47, 16.36, 88.05, 1, 0, 1.25f);
        var body = new MapEvents.Place(9, 47, 0, 111, 0, 0, 1.25f);
        for (int step = 0; step <= 10; step++) {
            var pose = MapEvents.dropAt(start, body, step / 10.0);
            assertEquals(start.id(), pose.id());
            assertEquals(body.x(), pose.x());
            assertEquals(body.z(), pose.z());
            assertEquals(start.y() * (10 - step) / 10, pose.y(), 0.0001);
        }
    }

    @Test
    void command251StopsOnlyEffects() {
        var runner = new Interpreter(this, 1, 6, List.of(new StoryData.Cmd(251, 0, List.of())));
        runner.tick();
        assertEquals(List.of("se:stop"), signals);
    }

    @Test
    void thirdAttemptStopsFallBeforeImpactAndDoesNotRepeat() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var door = StoryData.event(1, 6);
        for (int attempt = 0; attempt < 4; attempt++) {
            var page = state.page(1, door);
            assertSame(door.pages().get(attempt), page);
            var runner = new Interpreter(this, 1, 6, page.list());
            for (int t = 0; t < 200 && runner.running(); t++) {
                runner.tick();
                if (runner.awaiting()) runner.answer(0);
                EventMotion.tick(1, state, List.of());
            }
            assertFalse(runner.running(), runner::where);
            assertEquals(attempt >= 2, state.sw(27));
        }
        String handle = "se:ドアノブ（がちゃがちゃ）02:100";
        assertEquals(List.of(handle, handle, handle, "se:主人公死ぬ:115", "fall", "se:stop", "se:gucha004a:100",
                "flash", handle), signals);
    }

    @Override public StoryState state() { return state; }
    @Override public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {}
    @Override public void transfer(int map, int x, int y, int dir) { fail("unexpected transfer"); }

    @Override public BooleanSupplier route(int target, RObject route, int map, int id) {
        assertEquals(8, target);
        signals.add("fall");
        var soldier = StoryData.event(map, target);
        return EventMotion.start(map, soldier, state.page(map, soldier), route);
    }

    @Override public void audio(String kind, RObject file, int fade) {
        if (file == null && signals.contains("fall")) {
            assertArrayEquals(new int[] {23, 55}, EventMotion.cell(1, 8));
            assertFalse(state.sw(27));
        }
        signals.add(kind + ":" + (file == null ? "stop" : file.s("name") + ":" + file.i("pitch")));
    }

    @Override public void screen(String op, int[] args, String name) {
        assertTrue(state.sw(27));
        assertArrayEquals(new int[] {255, 0, 0, 204, 10}, args);
        signals.add(op);
    }
}
