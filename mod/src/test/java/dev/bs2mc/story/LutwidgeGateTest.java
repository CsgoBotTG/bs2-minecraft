package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.map.MapLayout;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LutwidgeGateTest {
    @BeforeEach void game() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    private static StoryState closed(int map, int keys) {
        var story = new StoryState();
        if (map == 2) {
            story.setSw(179, true);
            story.setSw(180, true);
        }
        story.add('i', 47, keys);
        return story;
    }

    private static List<String> visit(StoryState story, int map, StoryData.Event event) {
        var messages = new ArrayList<String>();
        var used = new ArrayList<Integer>();
        int before = story.count('i', 47);
        var host = new Interpreter.Host() {
            public StoryState state() { return story; }
            public void itemUsed(int id, int count) {
                assertEquals(1, count);
                used.add(id);
            }
            public void info(char kind, int id, int n) { fail("duplicate item notice"); }
            public void transfer(int mapId, int x, int y, int dir) { fail("unexpected transfer"); }
            public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {
                messages.add(text);
            }
        };
        var in = new Interpreter(host, map, event.id(), story.page(map, event).list());
        for (int i = 0; i < 50 && in.running(); i++) {
            in.tick();
            if (in.awaiting()) in.answer(0);
        }
        assertFalse(in.running(), in::where);
        assertEquals(story.count('i', 47) == before ? List.of() : List.of(47), used);
        return messages;
    }

    @Test void onlyOneSharedKeyIsSpentAcrossVisitsAndReloads() {
        var codec = StoryState.TYPE.codecFactory().create(null);
        for (int map : List.of(5, 2, 6)) for (int keys = 0; keys <= 2; keys++) {
            var gate = StoryData.event(map, map == 5 ? 21 : map == 6 ? 3 : 60);
            var story = closed(map, keys);
            story.setSw(Interpreter.INFO_SWITCH, keys == 2);
            for (int visit = 0; visit < 3; visit++) {
                var messages = visit(story, map, gate);
                assertEquals(keys == 0 ? List.of("Заперто.") : List.of(), messages);
                assertEquals(keys > 0, story.self(map, gate.id(), "A"));
                assertEquals(Math.max(0, keys - 1), story.count('i', 47));
                assertEquals(map == 2, story.sw(179));
                assertEquals(map == 2, story.sw(180));
                if (keys > 0) {
                    var open = story.page(map, gate);
                    assertSame(gate.pages().getLast(), open);
                    assertFalse(PlaytestDoor.gate(story, map, gate, open, true, false));
                }
                var saved = codec.encodeStart(NbtOps.INSTANCE, story).getOrThrow();
                story = codec.parse(NbtOps.INSTANCE, saved).getOrThrow();
            }
        }
    }

    @Test void onlyTheGodInitiatorMayCrossWithoutChangingTheLockOrTheBag() {
        var codec = StoryState.TYPE.codecFactory().create(null);
        for (int map : List.of(5, 2, 6)) for (int keys = 0; keys <= 2; keys++) {
            var gate = StoryData.event(map, map == 5 ? 21 : map == 6 ? 3 : 60);
            var story = closed(map, keys);
            var before = codec.encodeStart(NbtOps.INSTANCE, story).getOrThrow();
            var active = story.page(map, gate);
            assertFalse(PlaytestDoor.gate(story, map, gate, active, true, true));
            int[] tops = new int[10000];
            Arrays.fill(tops, 64);
            var layout = new MapLayout(map, 0, 0, 64, 0, 100, 100, new int[0], tops, new int[0], true);
            var centre = new Vec3(gate.x() * 2 + 1, 65, gate.y() * 2 + 1);
            for (int step : List.of(-2, 2)) {
                assertTrue(PlaytestDoor.gate(story, map, gate, active, true, false));
                assertEquals(centre.add(0, 0, step), PlaytestDoor.landing(layout, gate, centre.add(0, 0, -step)));
                assertFalse(PlaytestDoor.gate(story, map, gate, active, false, false));
            }
            assertNull(PlaytestDoor.landing(layout, gate, centre.add(2, 0, 0)));
            assertNull(PlaytestDoor.landing(layout, gate, centre.add(0, 0, 4)));
            tops[gate.x() + 100 * (gate.y() + 1)] = MapLayout.NO_TOP;
            assertNull(PlaytestDoor.landing(layout, gate, centre.add(0, 0, -2)));
            assertEquals(before, codec.encodeStart(NbtOps.INSTANCE, story).getOrThrow());
        }
    }

    @Test void godNeverSkipsClosingTheGateOrChangesPendingStoryFlags() {
        var gate = StoryData.event(2, 60);
        var story = new StoryState();
        assertSame(gate.pages().getFirst(), story.page(2, gate));
        assertFalse(PlaytestDoor.gate(story, 2, gate, story.page(2, gate), true, false));
        story.add('i', 47, 1);
        assertFalse(PlaytestDoor.gate(story, 2, gate, story.page(2, gate), true, false));
        story.setSw(180, true);
        assertFalse(PlaytestDoor.gate(story, 2, gate, story.page(2, gate), true, false));
        story.setSw(179, true);
        story.setSw(7, true);
        assertFalse(PlaytestDoor.gate(story, 2, gate, story.page(2, gate), true, false));
    }
}
