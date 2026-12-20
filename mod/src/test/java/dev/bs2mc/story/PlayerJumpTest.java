package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.data.RObject;
import dev.bs2mc.map.MapLayout;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class PlayerJumpTest {
    // Map 56: the R9 ledge at row 26 stands eight blocks above row 30.
    private static MapLayout sewer() {
        int[] tops = new int[16 * 32];
        Arrays.fill(tops, MapLayout.NO_TOP);
        for (int x = 5; x <= 14; x++) {
            tops[x + 26 * 16] = 71;
            tops[x + 30 * 16] = 63;
        }
        for (int y = 27; y <= 29; y++) tops[12 + y * 16] = 71 - 2 * (y - 26);
        return new MapLayout(56, 0, 100, 64, -120, 16, 32, new int[0], tops, new int[0], true);
    }

    @Test void oneArcAcrossThreeEmptyCellsOrIntermediateStairs() {
        var m = sewer();
        var from = new Vec3(121, 72, -67);
        var stairs = new Vec3(125, 72, -67);
        assertEquals(72, PlayerRoute.jumpY(m, from, 0, 4, 0, 2.8));
        assertEquals(70.8, PlayerRoute.jumpY(m, from, 0, 4, 0.5, 2.8), 1e-8);
        assertEquals(64, PlayerRoute.jumpY(m, from, 0, 4, 1, 2.8));
        for (int i = 0; i <= 32; i++) {
            double t = i / 32.0;
            double y = PlayerRoute.jumpY(m, from, 0, 4, t, 2.8);
            assertTrue(y >= 64 && y <= 74.8);
            assertEquals(y, PlayerRoute.jumpY(m, stairs, 0, 4, t, 2.8));
        }
        assertEquals(72, PlayerRoute.jumpY(m, new Vec3(121, 64, -59), 0, -4, 1, 2.8));
        assertEquals(72, PlayerRoute.jumpY(m, from, 0, 2, 1, 2)); // no floor at the target
    }

    // 34/e85-88: the voxel columns on rows 22-27 share a roof. Only its first row was tagged as floor.
    @Test void cathedralLedgeTakesTwoJumpsWithoutFallingThroughTheRoof() {
        int[] tops = new int[60 * 70];
        Arrays.fill(tops, MapLayout.NO_TOP);
        for (int x = 37; x <= 40; x++) {
            tops[x + 21 * 60] = 81;
            tops[x + 22 * 60] = 82;
            tops[x + 28 * 60] = tops[x + 29 * 60] = 63;
        }
        var m = new MapLayout(34, 0, 0, 64, 0, 60, 70, new int[0], tops, new int[0], true);
        for (int x : List.of(38, 39)) {
            assertEquals(82, m.top(x, 26));
            assertEquals(82, m.top(x, 27));
            assertTrue(PlayerRoute.cathedralLaunch(m, x, 21, 0, 5));
            assertTrue(PlayerRoute.cathedralLaunch(m, x, 26, 0, 3));
            assertFalse(PlayerRoute.cathedralLaunch(m, x, 26, 0, 5));
            assertFalse(PlayerRoute.cathedralLaunch(m, x, 21, 0, 3));
            var from = new Vec3(2 * x + 1, 82, 43);
            var roof = new Vec3(2 * x + 1, 83, 53);
            assertEquals(83, PlayerRoute.jumpY(m, from, 0, 5, 1, 3.2));
            assertEquals(64, PlayerRoute.jumpY(m, roof, 0, 3, 1, 2.4));
            for (int i = 0; i <= 100; i++) {
                double t = i / 100.0;
                // Include one third of a block for the scaled player's body.
                if (10 * t >= 1 - 1.0 / 3)
                    assertTrue(PlayerRoute.jumpY(m, from, 0, 5, t, 3.2) >= 83);
                double y = PlayerRoute.jumpY(m, roof, 0, 3, t, 2.4);
                if (6 * t <= 3 + 1.0 / 3) assertTrue(y >= 83);
                if (6 * t <= 5 + 1.0 / 3) assertTrue(y >= 69);
            }
        }
        assertEquals(MapLayout.NO_TOP, m.top(37, 26));
        assertEquals(MapLayout.NO_TOP, m.top(40, 27));
        assertEquals(MapLayout.NO_TOP, m.top(38, 25));
        assertEquals(MapLayout.NO_TOP, new MapLayout(35, 0, 0, 64, 0, 60, 70,
                new int[0], tops, new int[0], true).top(38, 26));
    }

    @Test void cathedralRoutesAreBumpsFromThePreviousRow() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        for (int id = 85; id <= 88; id++) {
            var event = StoryData.event(34, id);
            var page = event.pages().getFirst();
            assertEquals(1, page.priority());
            assertEquals(1, page.trigger());
            assertFalse(page.through());
            assertEquals(id <= 86 ? 22 : 27, event.y());
            assertEquals(id == 85 || id == 88 ? 38 : 39, event.x());
            var move = page.list().get(1);
            assertEquals(205, move.code());
            assertEquals(-1, move.i(0));
            var route = (RObject) move.params().get(1);
            var jump = (RObject) route.list("list").get(1);
            assertEquals(14, jump.i("code"));
            assertEquals(List.of(0, id <= 86 ? 5 : 3), jump.list("parameters"));
        }
    }

    @Test void onlyPlayersOnTheLaunchStripWithALandingCanJump() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var m = sewer();
        assertEquals(211, StoryData.regionCalls(56).get(9)[0]);
        for (int x = 5; x <= 14; x++)
            assertEquals(x != 12 && x != 14, RegionJump.SEWER.takeoff(m, x, 26));
        assertFalse(RegionJump.SEWER.takeoff(m, 10, 25));
        m.tops()[10 + 30 * 16] = MapLayout.NO_TOP;
        assertFalse(RegionJump.SEWER.takeoff(m, 10, 26));
    }

    @Test void forestJumpUsesItsOwnStripAndTwoRowLanding() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var original = (RObject) StoryData.common(195).list().get(1).params().get(1);
        assertSame(original, RegionJump.FOREST.route());
        assertNull(RegionJump.SEWER.route(StoryData.common(195).list()));
        assertNull(RegionJump.FOREST.route(StoryData.common(211).list()));
        for (int map : List.of(44, 161)) {
            int x = map == 44 ? 9 : 55, y = map == 44 ? 4 : 74;
            int[] tops = new int[60 * 80];
            Arrays.fill(tops, MapLayout.NO_TOP);
            tops[x + y * 60] = tops[x + (y - 1) * 60] = 65;
            var m = new MapLayout(map, 0, 0, 64, 0, 60, 80, new int[0], tops, new int[0], true);
            assertNull(RegionJump.at(m, x, y)); // the gap has no far bank
            tops[x + (y + 2) * 60] = 63;
            assertSame(RegionJump.FOREST, RegionJump.at(m, x, y));
            assertNull(RegionJump.at(m, x, y - 1)); // companion one row behind
            assertNull(RegionJump.at(m, x, y + 2));
            assertFalse(RegionJump.SEWER.takeoff(m, x, y));
        }
    }

    @Test void pursuitRequiresBothTheOriginalMoveAndContinuationLines() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var list = new ArrayList<>(StoryData.common(211).list());
        var original = (RObject) list.get(1).params().get(1);
        assertSame(original, RegionJump.SEWER.route());
        var altered = new RObject(original.className);
        altered.fields.putAll(original.fields);
        altered.fields.put("repeat", true);
        var move = list.set(1, new StoryData.Cmd(205, 0, List.of(-1, altered)));
        assertNull(RegionJump.SEWER.route(list));
        list.set(1, move);
        list.set(3, list.get(2));
        assertNull(RegionJump.SEWER.route(list));
        try {
            var done = PlayerRoute.start(null, 56, original, 0);
            assertTrue(PlayerRoute.active());
            assertFalse(done.getAsBoolean());
            PlayerRoute.reset();
            assertFalse(PlayerRoute.active());
            assertTrue(done.getAsBoolean());
        } finally {
            PlayerRoute.reset();
        }
    }
}
