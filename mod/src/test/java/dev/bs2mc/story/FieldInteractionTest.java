package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.entity.MapEventEntity;
import dev.bs2mc.map.MapLayout;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class FieldInteractionTest {
    @BeforeEach void game() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    @Test void onlyNorthAndAlreadyOpenDoorsAllowPursuitToEnd() {
        var story = new StoryState();
        for (int[] t : new int[][] {{5,23,12}, {66,21,67}, {67,32,69}, {69,14,85}}) {
            var p = story.page(t[0], StoryData.event(t[0], t[1]));
            assertTrue(EscapeDoor.facesNorth(p));
            assertEquals(0, EscapeDoor.exit(t[0], t[1], p, false));
            assertEquals(t[2], EscapeDoor.exit(t[0], t[1], p, true));
        }
        var lock = StoryData.event(8, 48);
        assertEquals(0, EscapeDoor.exit(8, 48, story.page(8, lock), true));
        story.add('i', 47, 1);
        assertEquals(0, EscapeDoor.exit(8, 48, story.page(8, lock), true));
        story.setSelf(8, 48, "C", true);
        assertEquals(151, EscapeDoor.exit(8, 48, story.page(8, lock), true));
        assertEquals(0, EscapeDoor.exit(8, 48, story.page(8, lock), false));
        assertEquals(1, story.count('i', 47));
        assertEquals(0, EscapeDoor.exit(66, 24, story.page(66, StoryData.event(66, 24)), true));
    }

    @Test void bridgeReturnIncludesASpecificLandingRoute() {
        var story = new StoryState();
        var p = story.page(131, StoryData.event(131, 2));
        assertEquals(56, EscapeDoor.exit(131, 2, p, false));
        assertEquals(0, EscapeDoor.exit(131, 3, p, false));
        assertTrue(EscapeDoor.ordinary(story.page(131, StoryData.event(131, 4))));
    }

    @Test void onlyTheBuriedLibrarySparkleMovesToTheConfirmedDeskHeight() {
        int[] tops = new int[44 * 50];
        var m = new MapLayout(154, 4, 1000, 64, 800, 44, 50, new int[0], tops, new int[0], true);
        var event = StoryData.event(154, 10);
        var plane = new MapEvents.Place(10, 63.95, 0, 73, MapEventEntity.PLANE, 90, 1);
        tops[31 + 36 * 44] = 63;
        tops[32 + 36 * 44] = 63;
        assertSame(plane, MapEvents.libraryPickup(m, plane, event));
        tops[32 + 36 * 44] = 64;
        var item = MapEvents.libraryPickup(m, plane, event);
        assertEquals(new MapEvents.Place(10, 65, 1.02, 73, MapEventEntity.BILLBOARD, 0, 1), item);
        assertSame(item, MapEvents.libraryPickup(m, item, event));
        assertSame(plane, MapEvents.libraryPickup(m, plane, StoryData.event(154, 5)));
        var state = new StoryState();
        assertTrue(FieldPickup.available(state, 154, event, state.page(154, event)));
        state.setSelf(154, 10, "A", true);
        assertTrue(state.page(154, event).characterName().isEmpty());
    }

    @Test void sparkleRunsOnceEvenWithTwoRequestsOnTheSamePage() {
        var story = new StoryState();
        var host = new Interpreter.Host() {
            public StoryState state() { return story; }
            public int gameData(int type, int a, int b, int map, int event) {
                return type == 5 && b == 2 ? (a == -1 ? 8 : 2) : 0;
            }
            public Interpreter.Battle battle(int troop, boolean escape, boolean lose, boolean boss, int map, int id) {
                assertEquals(19, troop);
                return () -> -1;
            }
            public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {
                fail("pickup started dialogue");
            }
            public void transfer(int map, int x, int y, int dir) { fail("pickup transferred the party"); }
        };
        var bundle = StoryData.event(56, 28);
        assertTrue(FieldPickup.take(host, 56, bundle, story.page(56, bundle)));
        assertEquals(1, story.count('w', 222));
        assertEquals(1, story.count('a', 6));
        assertEquals(1, story.count('a', 65));

        var patrol = story.page(5, StoryData.event(5, 8));
        var encounter = new Interpreter(host, 5, 8, patrol.list());
        encounter.tick();
        assertTrue(encounter.fighting());
        var saved = encounter.checkpoint(5, 0, 19);
        story.setBattle(saved);
        for (int[] t : new int[][] {{5,120}, {5,28}, {5,151}}) {
            var e = StoryData.event(t[0], t[1]);
            var p = story.page(t[0], e);
            assertTrue(FieldPickup.take(host, t[0], e, p), t[0] + "/" + t[1]);
            assertSame(e.pages().getLast(), story.page(t[0], e));
            assertFalse(FieldPickup.take(host, t[0], e, p));
        }
        assertEquals(1, story.count('i', 13));
        assertEquals(1, story.count('i', 36));
        assertEquals(1, story.count('a', 5));
        encounter.tick();
        assertTrue(encounter.fighting());
        assertSame(saved, story.battle());
        assertTrue(EscapeDoor.matches(patrol, saved));
        assertFalse(story.self(5, 8, "B"));
        assertFalse(story.self(5, 8, "D"));

        for (int[] t : new int[][] {{5,115}, {54,4}, {8,48}}) {
            var e = StoryData.event(t[0], t[1]);
            assertFalse(FieldPickup.take(host, t[0], e, story.page(t[0], e)));
            assertFalse(story.self(t[0], t[1], "A"));
        }
    }
}
