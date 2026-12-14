package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.data.RObject;
import dev.bs2mc.map.MapLayout;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class DoorStepTest {
    // 1/e6: the two-block opening at x=40..42, with a wall on each side.
    private static final StoryData.Event DOOR = new StoryData.Event(6, "", 20, 53, List.of());
    private static final AABB FLOOR = new AABB(36, 63, 104, 46, 64, 112);
    private static final AABB LEFT = new AABB(38, 64, 106, 40, 70, 108);
    private static final AABB RIGHT = new AABB(42, 64, 106, 44, 70, 108);
    private static final AABB HERO = new AABB(40.52, 64, 108.52, 41.48, 66.88, 109.48);
    private static final MapLayout ROOM = room(63);

    private static MapLayout room(int top) {
        int[] tops = new int[40 * 75];
        Arrays.fill(tops, 63);
        tops[20 + 53 * 40] = top;
        return new MapLayout(1, 0, 0, 64, 0, 40, 75, new int[0], tops, new int[0], true);
    }

    private static boolean clear(MapLayout room, AABB body, AABB... blocks) {
        return PlayerRoute.clearDoorStep(room, DOOR, 8, null, body,
                box -> Arrays.stream(blocks).noneMatch(box::intersects));
    }

    @Test void checkEachPlayerAtTheirOwnOffsetFromTheDoor() {
        assertTrue(clear(ROOM, HERO, FLOOR, LEFT, RIGHT));
        assertFalse(clear(ROOM, HERO.move(0.75, 0, 0), FLOOR, LEFT, RIGHT));
        assertFalse(clear(ROOM, HERO.move(-0.75, 0, 0), FLOOR, LEFT, RIGHT));
        assertFalse(clear(ROOM, HERO.move(0, 0, 2), FLOOR)); // distant guest
        assertFalse(clear(ROOM, HERO.move(0, 0, -2), FLOOR)); // already in the doorway
        assertFalse(PlayerRoute.clearDoorStep(ROOM, DOOR, 2, null, HERO, box -> !box.intersects(FLOOR)));
    }

    @Test void checkTheApproachAndSweptBodyInEveryDirection() {
        AABB floor = new AABB(36, 63, 102, 46, 64, 112);
        // Destination centre is (41, 107); start one two-block cell away.
        for (int[] direction : new int[][] {{2, 0, 1}, {4, -1, 0}, {6, 1, 0}, {8, 0, -1}}) {
            int dir = direction[0], dx = direction[1], dz = direction[2];
            double x = 41 - 2 * dx, z = 107 - 2 * dz;
            AABB body = new AABB(x - .48, 64, z - .48, x + .48, 66.88, z + .48);
            AABB obstruction = new AABB(40.75, 65, 106.75, 41.25, 66, 107.25);
            assertTrue(PlayerRoute.clearDoorStep(ROOM, DOOR, dir, null, body,
                    box -> !box.intersects(floor)), "direction " + dir);
            assertFalse(PlayerRoute.clearDoorStep(ROOM, DOOR, dir, null, body,
                    box -> !box.intersects(floor) && !box.intersects(obstruction)), "direction " + dir);
            assertFalse(PlayerRoute.clearDoorStep(ROOM, DOOR, dir, null, body.move(-2 * dx, 0, -2 * dz),
                    box -> !box.intersects(floor)), "distant player, direction " + dir);
        }
    }

    @Test void testTheWholePathAtStandingHeightAndRequireARealFloor() {
        AABB lintel = new AABB(40, 66.5, 107.75, 42, 68, 108.25);
        assertFalse(HERO.intersects(lintel));
        assertFalse(HERO.move(0, 0, -2).intersects(lintel));
        assertFalse(clear(ROOM, HERO, FLOOR, lintel));
        assertFalse(clear(ROOM, HERO));
        assertFalse(clear(room(MapLayout.NO_TOP), HERO, FLOOR));
        assertFalse(clear(room(71), HERO, FLOOR));
        assertFalse(clear(ROOM, HERO.move(0, 1, 0), FLOOR));
    }

    @Test void matchTheSourceCommandEvenIfTheDoorChangesPageOrAnotherMapHasTheSameId() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        for (int[] source : new int[][] {{1,6,4}, {1,6,5}, {1,6,6}, {1,31,0}, {1,85,0}, {51,33,0}, {52,18,0}, {29,5,0}}) {
            int map = source[0], id = source[1];
            var event = StoryData.event(map, id);
            RObject move = playerMove(event, source[2]);
            assertSame(event, PlayerRoute.transferDoor(map, id, move));
            assertNull(PlayerRoute.transferDoor(map, 0, move));
            assertNull(PlayerRoute.transferDoor(map == 1 ? 51 : 1, id, move));
        }
        // A forward step within a cutscene, without a transfer in the same branch.
        var cutscene = StoryData.event(352, 12).pages().get(0).list().get(65);
        assertNull(PlayerRoute.transferDoor(352, 12, (RObject) cutscene.params().get(1)));
        assertNull(PlayerRoute.transferDoor(52, 23, playerMove(StoryData.event(52, 23), 1)));
    }

    private static RObject playerMove(StoryData.Event e, int page) {
        return (RObject) e.pages().get(page).list().stream()
                .filter(c -> c.code() == 205 && c.i(0) == -1).findFirst().orElseThrow().params().get(1);
    }
}
