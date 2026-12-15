package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.entity.MapEventEntity;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class MapBodyTest {
    private static boolean flat(int map, int id, int page) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var p = StoryData.event(map, id).pages().get(page);
        return MapEvents.floorBody(map, id, p.characterName(), p.characterIndex(), MapEventEntity.BILLBOARD);
    }

    @Test void landingAndLootAreLowButFallingActorIsNot() {
        assertFalse(flat(1, 8, 0));
        assertTrue(flat(1, 9, 0));
        assertTrue(flat(1, 9, 1));
        assertTrue(flat(51, 55, 0));
        assertTrue(flat(2, 36, 0));
    }

    @Test void soldierIsTangibleBeforeAndAfterSearchAndWhenTheDoorOpens() {
        assertTrue(flat(1, 9, 2));
        var state = new StoryState();
        var soldier = StoryData.event(1, 9);
        assertNull(state.page(1, soldier));
        assertFalse(MapEvents.blocksPassage(1, 9, true, null, false));
        state.setSw(27, true);
        for (int i = 0; i < 3; i++) {
            if (i == 1) state.setSelf(1, 9, "A", true);
            if (i == 2) state.setSw(515, true);
            var active = state.page(1, soldier);
            assertSame(soldier.pages().get(i), active);
            assertTrue(MapEvents.blocksPassage(1, 9, flat(1, 9, i), active, active.through()));
            assertFalse(MapEvents.blocksPassage(1, 9, true, active, true));
            assertEquals(i < 2, active.list().stream().anyMatch(c -> c.code() == 101));
        }
    }

    @Test void bloodWithCharacterPriorityStillLeavesThePathOpen() {
        for (int id : new int[]{45, 46, 50}) {
            assertFalse(flat(51, id, 0));
            var blood = StoryData.event(51, id).pages().getFirst();
            assertEquals(1, blood.priority());
            assertFalse(MapEvents.blocksPassage(51, id, false, blood, false));
        }
    }

    @Test void rabbitBodyStillBlocksOnlyOnVisiblePages() {
        assertTrue(flat(51, 44, 0));
        var pages = StoryData.event(51, 44).pages();
        for (int i = 0; i < pages.size(); i++) {
            var page = pages.get(i);
            assertEquals(i < 2, MapEvents.blocksPassage(51, 44, true, page, page.through()));
            assertFalse(MapEvents.blocksPassage(51, 44, true, page, true));
            assertFalse(MapEvents.blocksPassage(51, 43, true, page, false));
        }
    }

    @Test void feedingScenesAndWritingKeepTheirOwnRules() {
        for (int id : new int[]{9, 10, 11, 12, 51, 52, 53}) assertFalse(flat(51, id, 0));
        assertFalse(flat(1, 14, 0));
        assertTrue(flat(51, 43, 0));
        assertFalse(MapEvents.floorBody(51, 43, "死体・血・サイン", 0, MapEventEntity.PLANE));
    }
}
