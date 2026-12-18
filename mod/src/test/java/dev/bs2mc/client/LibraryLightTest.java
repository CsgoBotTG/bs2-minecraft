package dev.bs2mc.client;

import dev.bs2mc.map.MapLayout;
import dev.bs2mc.map.VoxMap;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LibraryLightTest {
    private static MapLayout layout(int id) {
        return new MapLayout(id, 4, 1024, 64, -512, 44, 50, new int[0], new int[0], new int[0], true);
    }

    @Test
    void glowFollowsTheTenLitRowsAndNoOtherTorch() {
        var map = layout(101);
        for (int i = 0; i < 10; i++) {
            double x = 1024 + 35 + 2*i;
            assertTrue(LibraryLight.torch(map, x, 72.25, -487.92, 6));
            assertFalse(LibraryLight.torch(map, x, 72.25, -487.92, 8));
            assertFalse(LibraryLight.torch(map, x, 72.25, -490, 6));
            assertFalse(LibraryLight.torch(layout(1), x, 72.25, -487.92, 6));
        }
    }

    @Test
    void minimumLightOnlyOnTheFloorAndStairs() {
        assertEquals(7, LibraryLight.landing(new VoxMap.Face(29,3,29,1,null)));
        assertEquals(0, LibraryLight.landing(new VoxMap.Face(29,3,29,2,null)));
        assertEquals(0, LibraryLight.landing(new VoxMap.Face(29,7,29,1,null)));
        var pos = new float[]{-1,1, -1, -1,-0.33F,1, 1,-0.33F,1, 1,1,-1};
        var ramp = new VoxMap.Free(29,3,31,0,true,false,false,pos,null,new float[]{0,1,0});
        assertTrue(LibraryLight.flight(ramp));
        pos[1] = pos[4];
        assertFalse(LibraryLight.flight(ramp));
    }
}
