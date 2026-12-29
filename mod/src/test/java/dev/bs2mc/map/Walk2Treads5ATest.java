package dev.bs2mc.map;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class Walk2Treads5ATest {
    // 356 x20 rows 10..13. Each tile records just the higher of its two treads.
    private final MapLayout map = new MapLayout(356, 0, 40, 64, 20, 1, 4,
            new int[0], new int[]{78,76,72,69}, new int[0], true);
    private final int[] feet = {79,79,77,75,73,71,70,70};
    private final Vec3 start = new Vec3(41,79,22.26);
    private final Vec3 end = new Vec3(41,70,26.67);
    private final TreadPath.Support floor = (x,y,z) -> feet[z-20] == y;

    @Test void rearFootOnLipAndIntermediateLandings() {
        assertTrue(TreadPath.descent(map,start,end,.33,floor));
        assertTrue(TreadPath.descent(map,start,new Vec3(41,75,24.2),.33,floor));
        assertTrue(TreadPath.descent(map,new Vec3(41,75,24.2),end,.33,floor));
        assertTrue(TreadPath.descent(map,start,new Vec3(41,75,24.6),.33,floor));
        assertFalse(TreadPath.descent(map,start,new Vec3(41,75,24.6),.33,
                (x,y,z) -> z != 24 && floor.clearTread(x,y,z)));
        assertFalse(TreadPath.descent(map,start,end.add(0,2,0),.33,floor));
    }

    @Test void gapCeilingCliffAndVoidRemainDangerous() {
        assertFalse(TreadPath.descent(map,start,end,.33,(x,y,z) -> z != 23 && floor.clearTread(x,y,z)));
        feet[3]--;
        assertFalse(TreadPath.descent(map,start,end,.33,floor));
        feet[3]++;
        map.tops()[1] = MapLayout.NO_TOP;
        assertFalse(TreadPath.descent(map,start,end,.33,floor));
    }
}
