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

    @Test
    void bothCrossingsShowTheOppositeLampsWithoutRepeatingTheCentre() {
        var west = new VoxMap.Free(1, 4, 51, 0, false, true, false,
                new float[12], new float[8], new float[]{1, 0, 0});
        var east = new VoxMap.Free(145, 4, 105, 0, false, true, false,
                new float[12], new float[8], new float[]{0, 0, 1});
        var centre = new VoxMap.Free(75, 4, 123, 0, false, true, false,
                new float[12], new float[8], new float[]{0, 0, 1});
        var ground = new ParkGround(List.of(west, east, centre));
        assertEquals(List.of(west), ground.across(149, 51));
        assertEquals(List.of(east), ground.across(0, 105));
        assertTrue(ground.across(0, 51).isEmpty());
        assertTrue(ground.across(149, 105).isEmpty());
        for (int x : new int[]{0, 149}) assertTrue(ground.across(x, 123).isEmpty());
        assertTrue(ParkGround.DEPTH >= 49);
        var plain = new ParkGround(List.of());
        assertTrue(ground.surface(149, -1, 51).color(0) > plain.surface(149, -1, 51).color(0));
        for (int z = 0; z < 150; z++) {
            var left = ground.surface(0, -1, z);
            var right = ground.surface(149, -1, z);
            assertEquals(left.color(0), right.color(3));
            assertEquals(left.color(1), right.color(2));
        }
    }

    @Test
    void glowFollowsTheNearestCopyAndFadesWithTheMist() {
        assertEquals(-14F, ParkGround.offset(145F - 9F));
        assertEquals(18F, ParkGround.offset(1F - 133F));
        assertEquals(20F, ParkGround.offset(41F - 21F));
        assertEquals(0F, ParkGround.intensity(1F));
        assertEquals(1F, ParkGround.intensity(24F));
        assertEquals(.5F, ParkGround.intensity(39F));
        assertEquals(0F, ParkGround.intensity(49F));
    }

    @Test
    void modelledTrunksCastOneContactShadowEvenAcrossTheSeam() {
        var pos = new float[12];
        pos[1] = pos[7] = .14F;
        var trunk = new VoxMap.Free(149, 0, 35, 0, false, false, false,
                pos, new float[8], new float[]{1, 0, 0});
        var plain = new ParkGround(List.of());
        var shade = new ParkGround(List.of(trunk));
        var repeat = new ParkGround(List.of(trunk, trunk));
        assertTrue(shade.surface(0, -1, 35).color(0) < plain.surface(0, -1, 35).color(0));
        assertEquals(shade.surface(0, -1, 35), repeat.surface(0, -1, 35));
        assertEquals(plain.surface(3, -1, 35), shade.surface(3, -1, 35));
    }
}
