package dev.bs2mc.client;

import dev.bs2mc.map.VoxMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WaterMeshTest {
    @Test
    void selectedWatersFollowTheirVrLevelsAndSkipTheHolds() {
        int[] tops = {-1,-1,-15, VoxMap.NO_TOP,-9,-1};
        assertEquals(-8.9F, WaterMesh.riverLevel(3,tops,i -> i==3));
        assertEquals(-.9F, WaterMesh.riverLevel(3,tops,i -> false));
        assertEquals(-.9F, WaterMesh.riverLevel(2,new int[]{0,VoxMap.NO_TOP},i -> i==1));
        for (int id : new int[]{9,31,32,107,108,130,146,304}) assertEquals(WaterMesh.RIVER, WaterMesh.material(id));
        for (int id : new int[]{11,13}) assertEquals(WaterMesh.HARBOUR, WaterMesh.material(id));
        for (int id : new int[]{1,14,15,65,101,175}) assertEquals(0, WaterMesh.material(id));
    }

    @Test
    void shoreDistanceUsesSharedCornersAndDoesNotWrapAcrossRows() {
        boolean[] wet = new boolean[25];
        Arrays.fill(wet,true);
        wet[12] = false;
        int[] d = WaterMesh.depth(5,5,wet);
        assertEquals(0, d[14]);
        assertEquals(32, d[13]);
        assertEquals(45, d[7]);
        assertEquals(90, d[0]);
        for (int i=0; i<d.length; i++) assertEquals(d[i], d[d.length-1-i]);
        Arrays.fill(wet,true);
        wet[0] = false;
        assertEquals(128, WaterMesh.depth(5,5,wet)[5]);
    }

    @Test
    void stripsExactlyCoverWetCellsIncludingNarrowChannels() {
        Random random = new Random(31);
        for (int w=1; w<17; w++) for (int h=1; h<12; h++) {
            boolean[] wet = new boolean[w*h];
            for (int i=0; i<wet.length; i++) wet[i] = random.nextInt(5)>0;
            var out = new ArrayList<WaterMesh.Patch>();
            WaterMesh.patches(out,w,h,0,WaterMesh.BEACH,wet,List.of());
            int[] count = new int[wet.length];
            int[] d = WaterMesh.depth(w,h,wet);
            for (var q : out) {
                int a = q.x()/2 + q.z()/2*(w+1), b = a + (q.endX()-q.x())/2;
                assertTrue(a<b);
                assertEquals(d[a], q.nw()>>16);
                assertEquals(d[b], q.ne()>>16);
                assertEquals(d[b+w+1], q.se()>>16);
                assertEquals(d[a+w+1], q.sw()>>16);
                for (int x=q.x()/2; x<q.endX()/2; x++) count[x+q.z()/2*w]++;
            }
            for (int i=0; i<wet.length; i++) assertEquals(wet[i]?1:0, count[i]);
        }
    }

    @Test
    void hiddenRiverCellsAndAnimatedCompositeBridgeUseDifferentRules() {
        int[] art = {WaterMesh.HIDDEN,WaterMesh.DRY,WaterMesh.HIDDEN};
        int[] top = {VoxMap.NO_TOP,-1,0};
        assertArrayEquals(new boolean[]{true,false,false},WaterMesh.mask(108,3,art,top,0));
        int[] bank = new int[3*36], floors = new int[bank.length];
        Arrays.fill(bank,7);
        Arrays.fill(floors,-1);
        bank[16] = 9; // animated boards on top of A1
        for (int id : new int[]{109,180}) {
            var wet = WaterMesh.mask(id,3,bank,floors,0);
            assertTrue(wet[15]);
            assertFalse(wet[16]);
        }
        assertNull(WaterMesh.mask(109,3,art,top,0));
    }

    @Test
    void poolIsDrawnOnceAtEachLevelAndDoesNotCoverThePath() {
        int[] art = new int[16*6], floors = new int[art.length];
        Arrays.fill(art,4);
        Arrays.fill(floors,-1);
        floors[0] = 9;
        art[1] = WaterMesh.DRY;
        var low = WaterMesh.mask(37,16,art,floors,0);
        var high = WaterMesh.mask(37,16,art,floors,10);
        assertTrue(high[0] && low[2]);
        assertFalse(high[1] || low[1]);
        for (int i=0; i<art.length; i++) assertFalse(high[i] && low[i]);
    }
}
