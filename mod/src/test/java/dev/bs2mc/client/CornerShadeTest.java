package dev.bs2mc.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CornerShadeTest {
    private final CornerShade floor = new CornerShade(new float[][]{
            {0,1,0}, {0,1,1}, {1,1,1}, {1,1,0}
    });

    @Test void flatFloorHasNoDarkGridAndAFullWallShadesOnlyItsEdge() {
        assertEquals(0, floor.mask((x,y,z) -> y<=-1, 0,-1,0));
        assertEquals(0x02020000, floor.mask((x,y,z) -> x>0, 0,-1,0));
        assertEquals(0x01000000, floor.mask((x,y,z) -> x>0 && z<0, 0,-1,0));
        assertEquals(0x03030303, floor.mask((x,y,z) -> true, 0,-1,0));
    }

    @Test void wallFootMeetsTheFloorWithoutASeam() {
        var wall = new CornerShade(new float[][]{
                {0,1,0}, {0,0,0}, {0,0,1}, {0,1,1}
        });
        LightMath.Solid corner = (x,y,z) -> x>0 || y<0;
        assertEquals(0x00020200, wall.mask(corner, 1,0,0));
        assertEquals(floor.mask(corner,0,-1,0)>>>24, wall.mask(corner,1,0,0)>>>8&255);
    }

    @Test void boundedDimmingPreservesAlphaAndTextureContrast() {
        int tint = 0x9190bfed;
        assertEquals(tint, CornerShade.dim(tint,0));
        for (int shift=0;shift<32;shift+=8) {
            int original = tint>>>shift&255;
            int shaded = CornerShade.dim(tint,3)>>>shift&255;
            if (shift==24) assertEquals(original,shaded);
            else assertTrue(shaded>=original*.65 && shaded<original);
        }
    }

    @Test void skipPrologueAndExpansionArt() {
        for (int id : new int[]{7,110,97,188,203,304,310,117,353,389}) assertFalse(CornerShade.applies(id));
        for (int id : new int[]{51,62,66,101,157,201,311}) assertTrue(CornerShade.applies(id));
    }
}
