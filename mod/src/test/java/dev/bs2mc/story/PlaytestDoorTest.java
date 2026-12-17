package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.data.RObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PlaytestDoorTest {
    private StoryData.Event red;

    @BeforeEach void game() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        red = StoryData.event(51, 3);
    }

    private void runDoor(StoryState story, StoryData.Page page) {
        var transfers = new ArrayList<List<Integer>>();
        var host = new Interpreter.Host() {
            public StoryState state() { return story; }
            public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {
                fail("unexpected prompt on red door");
            }
            public void transfer(int map, int x, int y, int dir) { transfers.add(List.of(map, x, y, dir)); }
        };
        var in = new Interpreter(host, 51, 3, page.list());
        for (int i = 0; i < 100 && in.running(); i++) in.tick();
        assertFalse(in.running(), in::where);
        assertEquals(List.of(List.of(53, 23, 78, 8)), transfers);
    }

    @Test void personalPassageDoesNotUnlockTheDoorForAGuestOrAfterReload() {
        var story = new StoryState();
        story.add('i', 11, 2);
        var codec = StoryState.TYPE.codecFactory().create(null);
        var before = codec.encodeStart(NbtOps.INSTANCE, story).getOrThrow();
        for (int i = 0; i < 2; i++) {
            var active = story.page(51, red);
            assertSame(red.pages().getFirst(), active);
            assertNull(PlaytestDoor.passage(51, red, active, false, false));
            assertNull(PlaytestDoor.passage(51, red, active, true, true));
            var passage = PlaytestDoor.passage(51, red, active, true, false);
            assertSame(red.pages().get(2), passage);
            runDoor(story, passage);
            var saved = codec.encodeStart(NbtOps.INSTANCE, story).getOrThrow();
            assertEquals(before, saved);
            story = codec.parse(NbtOps.INSTANCE, saved).getOrThrow();
            assertFalse(story.self(51, 3, "C"));
            assertEquals(0, story.count('i', 47));
        }
    }

    @Test void onlyTheRealKeyUnlocksPermanentlyAndCostsOneItem() {
        var story = new StoryState();
        story.add('i', 47, 2);
        var keyed = story.page(51, red);
        assertSame(red.pages().get(1), keyed);
        assertNull(PlaytestDoor.passage(51, red, keyed, true, true));
        runDoor(story, PlaytestDoor.passage(51, red, keyed, true, false));
        assertEquals(2, story.count('i', 47));
        assertFalse(story.self(51, 3, "C"));
        assertNull(PlaytestDoor.passage(51, red, keyed, false, false));
        runDoor(story, story.page(51, red));
        assertEquals(1, story.count('i', 47));
        assertTrue(story.self(51, 3, "C"));
        var open = story.page(51, red);
        assertNull(PlaytestDoor.passage(51, red, open, true, false));
        runDoor(story, open);
        assertEquals(1, story.count('i', 47));
    }

    @Test void unrelatedLocksAndExtraStoryCommandsAreNeverBypassed() {
        for (var pair : List.of(List.of(1, 6), List.of(2, 60), List.of(51, 20), List.of(63, 25))) {
            var event = StoryData.event(pair.getFirst(), pair.getLast());
            for (var page : event.pages())
                assertNull(PlaytestDoor.passage(pair.getFirst(), event, page, true, false));
        }
        assertRejected(2, new StoryData.Cmd(117, 0, List.of(6)));
        assertRejected(1, new StoryData.Cmd(126, 0, List.of(48, 1, 0, 1)));
        var route = new RObject("RPG::MoveRoute");
        route.fields.putAll(((RObject) red.pages().get(1).list().get(3).params().get(1)).fields);
        var moves = new ArrayList<>(route.list("list"));
        var script = new RObject("RPG::MoveCommand");
        script.fields.put("code", 45);
        moves.set(0, script);
        route.fields.put("list", moves);
        assertRejected(3, new StoryData.Cmd(205, 0, List.of(0, route)));
    }

    @Test void cityPassageKeepsTheOriginalOpenPageWithoutConsumingAKey() {
        for (int[] t : new int[][] {{3,13,59}, {8,48,151}}) {
            var event = StoryData.event(t[0], t[1]);
            assertEquals(t[2], PlaytestDoor.keyedDestination(t[0], event));
            for (var active : event.pages().subList(0, 2)) {
                assertSame(event.pages().getLast(), PlaytestDoor.cityPassage(t[0], event, active, true, false, true));
                assertNull(PlaytestDoor.cityPassage(t[0], event, active, false, false, true));
                assertNull(PlaytestDoor.cityPassage(t[0], event, active, true, true, true));
                assertNull(PlaytestDoor.cityPassage(t[0], event, active, true, false, false));
            }
        }
    }

    private void assertRejected(int index, StoryData.Cmd replacement) {
        var p = red.pages().get(1);
        var list = new ArrayList<>(p.list());
        list.set(index, replacement);
        var changed = new StoryData.Page(p.cond(), p.characterName(), p.characterIndex(), p.direction(), p.pattern(),
                p.tileId(), p.trigger(), p.priority(), p.through(), p.directionFix(), p.moveSpeed(), p.moveType(),
                p.moveFrequency(), p.moveRoute(), list);
        var event = new StoryData.Event(3, red.name(), 23, 58, List.of(red.pages().getFirst(), changed, red.pages().getLast()));
        assertNull(PlaytestDoor.passage(51, event, changed, true, false));
    }
}
