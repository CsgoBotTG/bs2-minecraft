package dev.bs2mc.client;

import dev.bs2mc.map.MapLayout;
import java.util.HashSet;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ClientMapsTest {
    private record Section(int x, int y, int z) {}

    private static MapLayout map(int x, int z, int w, int h) {
        return new MapLayout(5,1,x,64,z,w,h,new int[0],new int[0],new int[0],true);
    }

    @Test void directLookupRespectsTheMapAndTheGapsBetweenMaps() {
        var all = new java.util.ArrayList<MapLayout>();
        for (int id=1; id<=410; id++)
            all.add(new MapLayout(id,1,id%32*1024,64,id/32*1024,54,112,new int[0],new int[0],new int[0],true));
        var index = new ClientMaps.Index(all);
        for (var map : all) {
            assertSame(map,index.find(map.mapId()));
            assertSame(map,index.at(map.ox(),map.oz()));
            assertSame(map,index.at(map.ox()+107,map.oz()+223));
            assertNull(index.at(map.ox()+108,map.oz()));
            assertNull(index.at(map.ox(),map.oz()+224));
        }
        all.clear();
        assertNotNull(index.find(409));
        assertNull(index.find(-1));
        assertNull(index.at(-1,1024));
        assertNull(index.at(32*1024,0));
        assertNull(index.at(0,Integer.MAX_VALUE));
        assertNull(index.at(0,0));
    }

    @Test void legacyPlacementKeepsServerOrderIncludingNegativeCoordinates() {
        var first = map(-2,-34,18,23);
        var second = map(-9,-42,6,12);
        var index = new ClientMaps.Index(java.util.List.of(first,second));
        assertSame(first,index.at(0,-29));
        assertSame(second,index.at(-8,-40));
        assertSame(first,index.find(5));
        assertNull(index.at(-10,-49));
    }

    @Test void borderMatchesBlockUpdateAcrossZeroAndSectionEdges() {
        for (int origin : new int[]{-32,-17,-1,0,1,14,15,16}) {
            var m = map(origin,-origin,8,7);
            var expected = new HashSet<Section>();
            for (int z = m.oz()-1; z <= m.oz()+15; z++)
                for (int x = m.ox()-1; x <= m.ox()+17; x++)
                    for (int y = -17; y <= 16; y++)
                        expected.add(new Section(Math.floorDiv(x,16),Math.floorDiv(y,16),Math.floorDiv(z,16)));
            ClientMaps.invalidate(m,-16,15,(x,y,z)->assertTrue(expected.remove(new Section(x,y,z))));
            assertTrue(expected.isEmpty());
        }
    }

    @Test void cityNotifiesOncePerSection() {
        int[] calls = {0};
        ClientMaps.invalidate(map(5120,0,102,72),-64,319,(x,y,z)->calls[0]++);
        assertEquals(14*11*26,calls[0]);
    }
}
