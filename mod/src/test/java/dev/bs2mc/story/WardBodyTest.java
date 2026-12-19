package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.entity.MapEventEntity;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class WardBodyTest {
    @BeforeEach void game() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    private static boolean flat(int map, int id, StoryData.Page p) {
        return MapEvents.floorBody(map, id, p.characterName(), p.characterIndex(), MapEventEntity.BILLBOARD);
    }

    private static boolean solid(int map, StoryData.Page p) {
        return MapEvents.blocksPassage(map, p, p.through(), p.characterName(), p.characterIndex());
    }

    @Test void visibleBodiesRemainLowAfterSearchAndDisappearOnBOrS14() {
        for (int[] group : new int[][] {{66, 39, 41}, {67, 16, 17, 18, 19, 65, 86, 89}, {69, 55}}) {
            int map = group[0];
            for (int i = 1; i < group.length; i++) {
                int id = group[i];
                var event = StoryData.event(map, id);
                var state = new StoryState();
                if (map == 66 && id == 39) {
                    assertNull(state.page(map, event));
                    state.setVar(11, 5);
                }
                for (String change : new String[] {"", "A", "B", "S14"}) {
                    if (change.equals("S14")) {
                        state.setSelf(map, id, "B", false);
                        state.setSw(14, true);
                    } else if (!change.isEmpty()) state.setSelf(map, id, change, true);
                    var p = state.page(map, event);
                    boolean visible = change.isEmpty() || change.equals("A");
                    String label = map + "/" + id + " " + change;
                    assertEquals(visible, flat(map, id, p), label);
                    assertEquals(visible, solid(map, p), label);
                }
            }
        }
    }

    @Test void bloodAndNotesStayPassableAndTheDollStandsOnlyOnItsVisiblePage() {
        var state = new StoryState();
        for (int[] t : new int[][] {{66, 51}, {66, 55}, {67, 10}, {67, 40}}) {
            var p = StoryData.event(t[0], t[1]).pages().getFirst();
            assertFalse(flat(t[0], t[1], p));
            assertFalse(solid(t[0], p));
        }
        var doll = StoryData.event(12, 7);
        var p = state.page(12, doll);
        assertFalse(flat(12, 7, p));
        assertTrue(solid(12, p));
        state.setSelf(12, 7, "A", true);
        assertFalse(solid(12, state.page(12, doll)));
        state.setSelf(12, 7, "A", false);
        state.setSw(14, true);
        assertFalse(solid(12, state.page(12, doll)));
    }
}
