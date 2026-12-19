package dev.bs2mc.story;

import dev.bs2mc.map.MapLayout;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class PatrolPursuitTest {
    @Test void useOnlyTheVisibleLeaderWithoutGrantingAFirstStrikeOrShowingReinforcements() {
        assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var rat = StoryData.event(56, 42).pages().getFirst();
        assertFalse(PatrolGroup.strikeable(56, 42, rat));
        assertEquals(17, MapEvents.patrolArt(rat, false));
        for (int id = 4; id <= 8; id++)
            assertEquals(17, MapEvents.patrolArt(StoryData.event(131, id).pages().getFirst(), false));
        assertEquals(14, MapEvents.patrolArt(StoryData.event(5, 116).pages().getFirst(), true));
        assertEquals(13, MapEvents.patrolArt(StoryData.event(5, 127).pages().getFirst(), true));
        assertEquals(0, MapEvents.patrolArt(StoryData.event(1, 6).pages().getFirst(), false));
        assertEquals(0, MapEvents.patrolArt(StoryData.event(2, 58).pages().getFirst(), false));
    }

    @Test void onlyTheVisiblePartOfADodgeIsRememberedByThisEncounter() {
        var player = new UUID(1, 1);
        var corner = new Vec3(5, 1, 2);
        var notice = new MapEvents.Notice(player, 12, new Vec3(3, 1, 2))
                .track(corner, true).track(new Vec3(6, 1, 4), false);
        assertEquals(corner, notice.forBattle(player, 12)); // Additional patrol.
        assertEquals(corner, notice.forBattle(player, 13)); // First event starts on the next tick.
        assertNull(notice.forBattle(new UUID(2, 2), 12));
        assertNull(notice.forBattle(player, 14));
    }

    @Test void unsprintedDodgeCrossesOnlyTheOuterCellBetweenOldSamples() {
        assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var patrol = StoryData.event(51, 14);
        var set = Symbols.setting(Symbols.symbolId(patrol.pages().getFirst()));
        assertEquals(3, MapEvents.noticeRange(set, false, false, false));
        assertEquals(4, MapEvents.noticeRange(set, true, false, false));
        // Along row 36, pass the edge of e14's diamond at x=17 in four EvadeKey steps.
        List<Integer> seen = new ArrayList<>();
        for (int tick = 0; tick <= 4; tick++) {
            int x = (int) ((33 + tick * 0.95) / MapLayout.BLOCKS);
            int steps = Math.abs(x - patrol.x()) + Math.abs(36 - patrol.y());
            assertTrue(steps > set.range());
            if (steps <= MapEvents.noticeRange(set, false, true, false)) seen.add(tick);
        }
        assertEquals(List.of(2, 3), seen);
    }

    @Test void oneTickDashIsSeenAtItsLastVisibleIntermediateCellOnly() {
        var set = new Symbols.Setting(3, 4, 1, 0, 0, 1);
        var m = new MapLayout(51, 1, 0, 64, 0, 60, 60, new int[0], new int[0], new int[0], true);
        var patrol = new Vec3(35, 64, 65);
        var edge = new Vec3(35, 64, 73);
        var end = new Vec3(37, 64, 73);
        var seen = MapEvents.sighting(m, 17, 32, set, false, true, 2, patrol,
                false, end, List.of(edge), at -> at.equals(edge));
        assertEquals(new MapEvents.Sighting(17, 36, 4, 4, edge), seen);
        assertNull(MapEvents.sighting(m, 17, 32, set, false, true, 2, patrol,
                false, end, List.of(edge), at -> false));
        assertNull(MapEvents.sighting(m, 17, 32, set, false, false, 2, patrol,
                false, end, List.of(edge), at -> true));
        assertNull(MapEvents.sighting(m, 17, 32, set, false, true, 2, patrol,
                false, end, List.of(), at -> true));
    }

    @Test void onlyQuietRearApproachGetsTheMeleeWindow() {
        var set = new Symbols.Setting(3, 4, 1, 0, 0, 1);
        assertEquals(0, MapEvents.noticeRange(set, false, false, MapEvents.behind(2, 0, -2)));
        assertEquals(3, MapEvents.noticeRange(set, false, false, MapEvents.behind(2, 0, 2)));
        assertEquals(4, MapEvents.noticeRange(set, false, true, true));
        assertEquals(4, MapEvents.noticeRange(set, true, false, true));
    }

    @Test void crossingTheOldBoundaryWithAPursuerOrAnAllyLeftBehindKeepsTheBattle() {
        var escape = new StoryBattle.Escape();
        assertFalse(StoryBattle.Escape.clear(28 * 28, 30 * 30));
        assertFalse(StoryBattle.Escape.clear(31 * 31, 20 * 20));
        assertTrue(StoryBattle.Escape.clear(31 * 31, 21 * 21));
        for (int tick = 0; tick < 80; tick++) {
            boolean leader = StoryBattle.Escape.clear(40 * 40, 30 * 30);
            boolean guest = StoryBattle.Escape.clear(32 * 32, 3 * 3);
            assertFalse(escape.tick(tick, leader && guest));
        }
        for (int tick = 80; tick < 109; tick++) {
            assertFalse(escape.tick(tick, true));
            assertFalse(escape.tick(tick, true)); // Interpreter.fighting can poll again.
        }
        assertTrue(escape.tick(109, true));
    }

    @Test void renewedContactOrAPausedInterpreterBreaksTheGracePeriod() {
        var escape = new StoryBattle.Escape();
        for (int i = 0; i < 29; i++) assertFalse(escape.tick(i, true));
        assertFalse(escape.tick(29, false));
        for (int i = 30; i < 59; i++) assertFalse(escape.tick(i, true));
        assertFalse(escape.tick(100, true));
        for (int i = 101; i < 129; i++) assertFalse(escape.tick(i, true));
        assertTrue(escape.tick(129, true));
        assertFalse(new StoryBattle.Escape().tick(130, true));
    }
}
