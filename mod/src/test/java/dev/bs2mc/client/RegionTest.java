package dev.bs2mc.client;

import dev.bs2mc.map.MapLayout;
import dev.bs2mc.map.VoxMap;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RegionTest {
    @Test void finalApproachFollowsOnlyTheTwoBlockCorridor() {
        assertFalse(LastCorridor.PANELS.isEmpty());
        for (var q : LastCorridor.PANELS) for (var p : List.of(q.a(), q.b(), q.c(), q.d())) {
            assertTrue(p.x() > 20 && p.x() < 22 && p.z() >= 0 && p.z() <= 50);
            assertTrue(p.y() < .02 || Math.abs(p.x() - 21) > .99);
            assertEquals(255, p.colour() >>> 24);
        }
    }

    @Test
    void sceneryHasOneOwnerAndNeverReplacesTheOpening() {
        for (int i=1; i<=410; i++) {
            int layers = (Region.at(i)!=null ? 1 : 0) + (RoomCeiling.at(i)!=null ? 1 : 0)
                    + (CityBackdrop.city(i) ? 1 : 0) + (CottageBackdrop.outside(i) ? 1 : 0)
                    + (PanoramaImage.MAPS.contains(i) ? 1 : 0);
            assertTrue(layers<=1,"map "+i);
        }
        for (int id : new int[]{1,7,51,55,66,85,101,389}) {
            assertNull(Region.at(id));
            assertNull(RoomCeiling.at(id));
        }
    }

    @Test
    void horizonsCloseAndStayInsideTheFarPlane() {
        for (var region : Region.values()) {
            var sky = RegionSky.build(region);
            assertEquals(sky,RegionSky.build(region));
            assertTrue(sky.size()>=480 && sky.size()<3000,region.name());
            assertEquals(sky.getFirst().a(),sky.stream().filter(q -> q.b().equals(sky.getFirst().a()))
                    .findFirst().orElseThrow().b());
            for (var q : sky) {
                for (var p : List.of(q.a(),q.b(),q.c(),q.d())) {
                    assertEquals(255,p.colour()>>>24);
                    assertTrue(Math.sqrt(p.x()*p.x()+p.y()*p.y()+p.z()*p.z())*.0058<1);
                }
            }
        }
    }

    @Test
    void noWorldSpacePanelIntrudesIntoTheMap() {
        for (int id : new int[]{9,13,25,26,33,35,36,37,41,46,57,64,86,201}) {
            var panels = RegionLandmarks.build(id,60,140);
            assertFalse(panels.isEmpty());
            assertEquals(panels,RegionLandmarks.build(id,60,140));
            for (var q : panels) {
                var vertices = List.of(q.a(),q.b(),q.c(),q.d());
                assertTrue(vertices.stream().allMatch(p -> p.x()<=0)
                        || vertices.stream().allMatch(p -> p.x()>=60)
                        || vertices.stream().allMatch(p -> p.z()<=0)
                        || vertices.stream().allMatch(p -> p.z()>=140),"map "+id);
            }
        }
        assertTrue(RegionLandmarks.build(34,60,140).isEmpty());
    }

    @Test
    void aPropOnlyShadesTheSupportingFloorAndDoesNotStack() {
        var prop = new VoxMap.Free(5,2,6,0,true,false,false,
                new float[]{-1,0,0,-1,3,0,1,3,0,1,0,0},new float[8],new float[]{0,0,1});
        var light = new RegionLight(Region.SPORES,10,10,List.of(prop),(x,y,z)->y==1);
        var pair = new RegionLight(Region.SPORES,10,10,List.of(prop,prop),(x,y,z)->y==1);
        int base = light.colour(0,2,0);
        assertTrue((light.colour(5,2,6)&255)<(base&255));
        assertEquals(light.colour(5,2,6),pair.colour(5,2,6));
        assertEquals(base,light.colour(5,3,6));
        assertEquals(base,new RegionLight(Region.SPORES,10,10,List.of(prop),(x,y,z)->false).colour(5,2,6));
    }

    @Test
    void ceilingLightsRequireGroundAndLeaveHeadroom() {
        int[] tops = new int[24*21];
        Arrays.fill(tops,MapLayout.NO_TOP);
        tops[3+3*24] = 63;
        for (int id : new int[]{27,61,77,106,138,143,168,172}) {
            var layout = new MapLayout(id,4,0,64,0,24,21,new int[0],tops,new int[0],true);
            var room = RoomCeiling.at(id);
            assertEquals(List.of(new RoomCeiling.Lamp(7,7)),
                    RoomCeiling.lamps(24,21,(x,z) -> layout.top(x,z)==63));
            var panels = room.build(layout);
            assertFalse(panels.isEmpty());
            for (var q : panels) for (var p : List.of(q.a(),q.b(),q.c(),q.d())) {
                assertTrue(p.y()>=3.5F && p.y()<=room.height());
                assertEquals(255,p.colour()>>>24);
            }
        }
        for (int id : new int[]{23,34,129,155,158,165}) assertNull(RoomCeiling.at(id));
    }
}
