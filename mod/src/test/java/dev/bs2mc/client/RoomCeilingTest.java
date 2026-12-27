package dev.bs2mc.client;

import dev.bs2mc.map.MapLayout;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RoomCeilingTest {
    @Test void sanctuaryVaultClearsTheAltar() {
        var room = RoomCeiling.at(62);
        assertEquals(12, room.baseHeight());
        assertEquals(12, room.height());
    }

    @Test void aNarrowPassageOnABayBoundaryGetsOneFitting() {
        // The approach to the stairs on 77 runs down the two outermost columns of adjacent bays.
        var lamps = RoomCeiling.lamps(14,7,(x,z) -> (x==6 || x==7) && z>=2);
        assertEquals(1,lamps.size());
        assertEquals(7,lamps.getFirst().z());
        assertTrue(lamps.getFirst().x()==13 || lamps.getFirst().x()==15);
        assertTrue(RoomCeiling.lamps(14,7,(x,z) -> false).isEmpty());
        assertEquals(List.of(new RoomCeiling.Lamp(7,7),new RoomCeiling.Lamp(21,7)),
                RoomCeiling.lamps(14,7,(x,z) -> true));
    }

    @Test void aFlatCryptKeepsTheOriginalContinuousBeams() {
        int[] tops = new int[45*60];
        Arrays.fill(tops,63);
        var layout = new MapLayout(61,4,0,64,0,45,60,new int[0],tops,new int[0],true);
        var flat = RoomCeiling.at(63).build(layout);
        var stepped = RoomCeiling.at(61).build(layout);
        assertEquals(flat,stepped);
        assertTrue(stepped.stream().anyMatch(q -> q.a().y()<3.6F && q.b().x()-q.a().x()==90));
        assertTrue(stepped.stream().anyMatch(q -> q.a().y()<3.7F && q.b().z()-q.a().z()==120));
    }

    @Test void beamsClearBothSidesOfRaisedLandings() {
        // Map 30, north wall of the boiler room, and map 61, corner of a crypt bay.
        for (int[] point : new int[][]{{30,54,7},{61,14,20}}) {
            int w=70,h=30,x=point[1],z=point[2];
            int[] tops=new int[w*h];
            Arrays.fill(tops,63);
            tops[x+w*z]=65;
            var map=new MapLayout(point[0],4,0,64,0,w,h,new int[0],tops,new int[0],true);
            float lowest=Float.POSITIVE_INFINITY;
            for (var q : RoomCeiling.at(point[0]).build(map)) {
                var corners=List.of(q.a(),q.b(),q.c(),q.d());
                if (corners.stream().allMatch(p->p.x()<=x*2)
                        || corners.stream().allMatch(p->p.x()>=x*2+2)
                        || corners.stream().allMatch(p->p.z()<=z*2)
                        || corners.stream().allMatch(p->p.z()>=z*2+2)) continue;
                for (var p : corners) lowest=Math.min(lowest,p.y());
            }
            assertTrue(lowest>=5.5F && lowest<=6,"map "+point[0]+" ceiling at "+lowest);
        }
    }
}
