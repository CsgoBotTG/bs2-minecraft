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

    @Test void onlyPlayersOnTheLaunchStripWithALandingCanJump() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var m = sewer();
        assertEquals(211, StoryData.regionCalls(56).get(9)[0]);
        for (int x = 5; x <= 14; x++)
            assertEquals(x != 12 && x != 14, PlayerRoute.sewerTakeoff(m, x, 26));
        assertFalse(PlayerRoute.sewerTakeoff(m, 10, 25));
        m.tops()[10 + 30 * 16] = MapLayout.NO_TOP;
        assertFalse(PlayerRoute.sewerTakeoff(m, 10, 26));
    }

    @Test void pursuitRequiresBothTheOriginalMoveAndContinuationLines() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var list = new ArrayList<>(StoryData.common(211).list());
        var original = (RObject) list.get(1).params().get(1);
        assertSame(original, PlayerRoute.sewerJump());
        var altered = new RObject(original.className);
        altered.fields.putAll(original.fields);
        altered.fields.put("repeat", true);
        var move = list.set(1, new StoryData.Cmd(205, 0, List.of(-1, altered)));
        assertNull(PlayerRoute.sewerJump(list));
        list.set(1, move);
        list.set(3, list.get(2));
        assertNull(PlayerRoute.sewerJump(list));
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
