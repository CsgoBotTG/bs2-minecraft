package dev.bs2mc.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CreditsRebuildTest {
    @Test void oldCreditsSupportSurvivesBackgroundPlacement(@TempDir Path dir) throws IOException {
        for (int id : new int[]{121, 51}) {
            var file = VoxMap.fileOf(dir, id);
            try (var out = new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(file)))) {
                out.writeBytes("BS2V");
                for (int n : new int[]{VoxMap.VERSION, id, 30, 29, 60, 4, 58, -2, 0}) out.writeInt(n);
                for (int i = 0; i < 30 * 29; i++) out.writeInt(VoxMap.NO_TOP);
                for (int i = 0; i < 60 * 58; i++) out.writeShort(0);
                out.writeInt(0);
                out.writeInt(0);
            }
            var map = VoxMap.loadForBuild(file);
            var plan = new VoxColumns(map);
            plan.slice(map.y0, map.y0 + map.sy + MapBuilder.CLEAR);
            for (int z = 21; z <= 30; z++) for (int x = 25; x <= 32; x++) {
                long floor = 1L << (-1 - map.y0);
                assertEquals(0, plan.column(x, z, false, false), "no new platform on a fresh build");
                assertEquals(floor, plan.column(x, z, false, true) & floor);
                assertEquals(0, plan.barriers, "rebuild must not generate new barriers");
                boolean support = id == 121 && x >= 26 && x < 32 && z >= 22 && z < 30;
                assertEquals(support, plan.creditsSupport(x, -1, z), id + " at " + x + "," + z);
                assertFalse(plan.creditsSupport(x, 0, z));
            }
            map.tops[14 + 12 * map.width] = 0;
            assertFalse(plan.creditsSupport(29, -1, 22));
            assertEquals(id == 121, plan.creditsSupport(29, -1, 29));
        }
    }
}
