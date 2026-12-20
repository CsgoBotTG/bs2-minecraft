package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.entity.MapEventEntity;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class MapBodyTest {
    @Test void oysterLaneHasNoSecondWallOnEitherPage() {
        for (String sheet : new String[]{"!Other_illust_5","触手"}) {
            assertTrue(MapEvents.oysterWall(117,59,MapEventEntity.PLANE,sheet,0));
            assertFalse(MapEvents.oysterWall(117,59,MapEventEntity.BILLBOARD,sheet,0));
            assertFalse(MapEvents.oysterWall(117,60,MapEventEntity.PLANE,sheet,0));
            assertFalse(MapEvents.oysterWall(118,59,MapEventEntity.PLANE,sheet,0));
        }
        assertFalse(MapEvents.oysterWall(117,59,MapEventEntity.PLANE,"!Door1",0));
    }

    private static boolean flat(int map, int id, int page) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var p = StoryData.event(map, id).pages().get(page);
        return MapEvents.floorBody(map, id, p.characterName(), p.characterIndex(), MapEventEntity.BILLBOARD);
    }

    private static boolean blocks(StoryData.Page page, boolean through) {
        return MapEvents.blocksPassage(page, through, page.characterName(), page.characterIndex());
    }

    @Test void streetBodiesAndRabbitHoleNeighboursUseLowObstaclesOnTheirOwnPages() {
        for (int[] event : new int[][]{{51, 43}, {51, 49}, {51, 54}, {52, 19}, {2, 21}, {2, 32}, {3, 27},
                {4, 29}, {5, 13}, {5, 14}, {5, 136}, {5, 142}, {6, 37}, {8, 35}, {8, 59}}) {
            assertTrue(flat(event[0], event[1], 0));
            var p = StoryData.event(event[0], event[1]).pages().getFirst();
            assertTrue(blocks(p, p.through()));
            assertFalse(blocks(p, true));
        }
        assertTrue(flat(2, 30, 0));
        assertFalse(blocks(StoryData.event(2, 30).pages().getFirst(), false));
        assertFalse(flat(5, 132, 0));
        assertFalse(flat(5, 134, 0));
    }

    @Test void landingAndLootAreLowButFallingActorIsNot() {
        assertFalse(flat(1, 8, 0));
        assertTrue(flat(1, 9, 0));
        assertTrue(flat(1, 9, 1));
        assertTrue(flat(51, 55, 0));
        assertTrue(flat(2, 36, 0));
    }

    @Test void searchableRemainsStayLowUntilRemovedButJacksActorKeepsItsRoute() {
        for (int[] t : new int[][]{{25, 26}, {153, 21}, {157, 63}, {159, 7}}) {
            for (int page = 0; page < 4; page++) {
                assertEquals(page < 2, flat(t[0], t[1], page), t[0] + "/e" + t[1] + "p" + page);
                var p = StoryData.event(t[0], t[1]).pages().get(page);
                assertEquals(page < 2, blocks(p, p.through()));
            }
        }
        assertFalse(flat(153, 35, 0));
        assertFalse(MapEvents.floorBody(153, 21, "Damage4", 3, MapEventEntity.PLANE));
    }

    @Test void soldierIsTangibleBeforeAndAfterSearchAndWhenTheDoorOpens() {
        assertTrue(flat(1, 9, 2));
        var state = new StoryState();
        var soldier = StoryData.event(1, 9);
        assertNull(state.page(1, soldier));
        assertFalse(MapEvents.blocksPassage(null, false, "", 0));
        state.setSw(27, true);
        for (int i = 0; i < 3; i++) {
            if (i == 1) state.setSelf(1, 9, "A", true);
            if (i == 2) state.setSw(515, true);
            var active = state.page(1, soldier);
            assertSame(soldier.pages().get(i), active);
            assertTrue(blocks(active, active.through()));
            assertFalse(blocks(active, true));
            assertEquals(i < 2, active.list().stream().anyMatch(c -> c.code() == 101));
        }
    }

    @Test void squarePickupLeavesTheAlleyOpenBeforeAndAfterTheAction() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var state = new StoryState();
        for (int id : new int[]{120, 135, 28, 141, 151, 154}) {
            var e = StoryData.event(5, id);
            var p = state.page(5, e);
            assertEquals(0, p.trigger());
            assertEquals(1, p.priority());
            assertFalse(MapEvents.blocksPassage(5, p, false, p.characterName(), p.characterIndex()));
            assertTrue(MapEvents.blocksPassage(5, p, false, "!Door1", 0));
            assertTrue(MapEvents.blocksPassage(6, p, false, p.characterName(), p.characterIndex()));
            state.setSelf(5, id, "A", true);
            assertTrue(state.page(5, e).characterName().isEmpty());
        }
        var scripted = StoryData.event(5, 115).pages().getFirst();
        assertTrue(MapEvents.blocksPassage(5, scripted, false, "!Flame", 6));
    }

    @Test void bloodWithCharacterPriorityStillLeavesThePathOpen() {
        for (int id : new int[]{45, 46, 50}) {
            assertFalse(flat(51, id, 0));
            var blood = StoryData.event(51, id).pages().getFirst();
            assertEquals(1, blood.priority());
            assertFalse(blocks(blood, false));
        }
    }

    @Test void rabbitBodyStillBlocksOnlyOnVisiblePages() {
        assertTrue(flat(51, 44, 0));
        var pages = StoryData.event(51, 44).pages();
        for (int i = 0; i < pages.size(); i++) {
            var page = pages.get(i);
            assertEquals(i < 2, blocks(page, page.through()));
            assertFalse(blocks(page, true));
            assertFalse(MapEvents.blocksPassage(page, false, "", 0));
            assertFalse(MapEvents.blocksPassage(page, false, "死体・血・サイン", 1));
        }
    }

    @Test void feedingScenesAndWritingKeepTheirOwnRules() {
        for (int id : new int[]{9, 10, 11, 12, 51, 52, 53}) assertFalse(flat(51, id, 0));
        assertFalse(flat(1, 14, 0));
        assertTrue(flat(51, 43, 0));
        assertFalse(MapEvents.floorBody(51, 43, "死体・血・サイン", 0, MapEventEntity.PLANE));
    }
}
