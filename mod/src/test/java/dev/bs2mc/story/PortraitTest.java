package dev.bs2mc.story;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PortraitTest implements Interpreter.Host {
    private final Telescope view = new Telescope();
    private final StoryState story = new StoryState();
    private final List<Integer> erased = new ArrayList<>();
    private int map, event, token, slot;
    private boolean cancel;

    public StoryState state() { return story; }
    public void message(String face, int index, int pos, String text, List<String> choices, int type) { fail(text); }
    public void transfer(int map, int x, int y, int dir) { fail(); }
    public boolean pressed(int button) { return button == 12 && cancel; }
    public void screen(String op, int[] args, String name) {
        if (op.equals("pic")) {
            assertFalse(name.isBlank());
            slot = args[0];
            token = view.portrait(map, event, slot);
        } else if (op.equals("erase")) erased.add(args[0]);
    }

    private void run(int mapId, int id) {
        map = mapId;
        event = id;
        var page = story.page(map, StoryData.event(map, event));
        var in = new Interpreter(this, map, event, page.list());
        in.tick();
        assertFalse(in.running(), in::where);
    }

    @Test void onlyActionOpensAndTheOriginalCancelBranchesEraseTheThreeSlots() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        for (int id : new int[]{160, 76}) {
            int open = id == 160 ? 9 : 84, poll = id == 160 ? 10 : 5;
            var action = StoryData.event(id, open);
            assertEquals(0, story.page(id, action).trigger());
            assertEquals(EventMotion.Contact.NONE, EventMotion.contact(id, action, story.page(id, action)));
            assertNull(story.page(id, StoryData.event(id, poll)));
            cancel = false;
            run(id, open);
            assertTrue(story.sw(407));
            assertTrue(view.showingPortrait());
            assertTrue(view.accepts(token));
            assertFalse(view.interrupted(story, id));
            assertTrue(view.interrupted(story, 2));
            cancel = true;
            erased.clear();
            run(id, poll);
            assertFalse(story.sw(407));
            assertEquals(List.of(1, 2, 3), erased);
            assertTrue(view.interrupted(story, id));
            view.close(story);
            assertFalse(view.accepts(token));
        }
    }

    @Test void clockChangesInPlaceAndAStaleRefreshCannotReopenAPortrait() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        run(160, 9);
        int first = token;
        assertEquals(1, slot);
        for (int stage : new int[]{2, 3}) {
            story.setSw(29 + stage, true);
            assertTrue(view.needsRefresh(story));
            run(160, 10);
            assertEquals(stage, slot);
            assertEquals(first, token);
            assertFalse(view.needsRefresh(story));
        }
        view.close(story);
        assertFalse(story.sw(407));
        assertEquals(0, view.portrait(160, 10, 3));
        assertFalse(view.active());
        run(160, 9);
        assertFalse(view.accepts(first));
        story.setSw(408, true);
        assertTrue(view.interrupted(story, 160));
        view.close(story);
        assertTrue(story.sw(408));
        assertTrue(story.page(160, StoryData.event(160, 9)).list().size() <= 1);
    }

    @Test void reloadNeverTurnsTheOrphanedFlagIntoAnAction() {
        story.setSw(407, true);
        assertTrue(view.interrupted(story, 160));
        view.close(story);
        assertFalse(story.sw(407));
        assertFalse(view.active());
        assertEquals(0, view.portrait(79, 19, 1));
    }
}
