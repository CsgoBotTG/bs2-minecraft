package dev.bs2mc.client;

import dev.bs2mc.map.VoxMap;
import java.util.List;
import net.neoforged.neoforge.client.model.quad.BakedColors;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ParkGroundTest {
    private static VoxMap.Free prop(boolean light) {
        return new VoxMap.Free(10, light ? 4 : 1, 15, 0, true, light, false,
                new float[12], new float[8], new float[]{0, 0, 1});
    }

    @Test
    void continuousAcrossEdgesOnlyAtGroundLevel() {
        var ground = new ParkGround(List.of());
        for (int z = 0; z < 149; z++) {
            for (int x = 0; x < 149; x++) {
                var cell = ground.surface(x, -1, z);
                assertEquals(cell.color(1), ground.surface(x, -1, z+1).color(0));
                assertEquals(cell.color(3), ground.surface(x+1, -1, z).color(0));
                assertEquals(255, cell.color(0) >>> 24);
            }
        }
        assertSame(BakedColors.DEFAULT, ground.surface(20, 1, 30));
        assertSame(BakedColors.DEFAULT, ground.surface(150, -1, 2));
    }

    @Test
    void crossingTreePlanesDoNotDoubleTheShadowAndLightIsLocal() {
        var plain = new ParkGround(List.of());
        var shade = new ParkGround(List.of(prop(false)));
        var crossed = new ParkGround(List.of(prop(false), prop(false)));
        var light = new ParkGround(List.of(prop(true)));
        int normal = plain.surface(10, -1, 15).color(0);
        assertTrue(shade.surface(10, -1, 15).color(0) < normal);
        assertTrue(light.surface(10, -1, 15).color(0) > normal);
        assertEquals(shade.surface(10, -1, 15), crossed.surface(10, -1, 15));
        assertEquals(plain.surface(18, -1, 15), light.surface(18, -1, 15));
    }
}
