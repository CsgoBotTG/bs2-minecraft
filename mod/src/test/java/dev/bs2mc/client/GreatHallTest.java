package dev.bs2mc.client;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GreatHallTest {
    @Test void onlyExactPlansReceiveTheHandFittedVault() {
        assertSame(GreatHall.RIPON,GreatHall.at(34,60,70));
        assertNull(GreatHall.at(34,60,71));
        assertNull(GreatHall.at(33,60,70));
        assertNull(GreatHall.at(101,44,50));
        assertNull(GreatHall.at(175,23,25));
    }

    @Test void panelsStayAbovePlayersAndBelowTheSpectatorCutoff() {
        for (GreatHall hall : GreatHall.values()) {
            var mesh = hall.build();
            var panels = mesh.panels();
            for (var lamp : mesh.lamps()) {
                assertTrue(lamp.y() >= 4 && lamp.y() < hall.height);
                assertTrue(lamp.x() >= 0 && lamp.x() <= hall.width*2);
                assertTrue(lamp.z() >= 0 && lamp.z() <= hall.length*2);
            }
            assertTrue(!panels.isEmpty() && panels.size() < 3000, hall+" "+panels.size());
            for (var q : panels) for (var v : List.of(q.a(),q.b(),q.c(),q.d())) {
                assertTrue(v.y() >= 4 && v.y() <= hall.height, () -> hall+" "+v);
                assertTrue(v.x() >= 0 && v.x() <= hall.width*2, () -> hall+" "+v);
                assertTrue(v.z() >= 0 && v.z() <= hall.length*2, () -> hall+" "+v);
                assertEquals(255,v.colour()>>>24);
                if (hall == GreatHall.RIPON && (v.z()<40 || v.x()>=94 && v.z()<96))
                    assertTrue(v.y()>21, "crosswalk and gallery");
            }
        }
    }

    @Test void shaftsFadeBeforeTheyCrossTheCentralAisle() {
        var shafts = RiponVault.shafts();
        assertFalse(shafts.isEmpty());
        for (var q : shafts) {
            assertTrue(q.a().y() >= 7 && q.a().y() <= 13);
            assertTrue((q.a().colour()>>>24) > 0);
            assertEquals(0,q.c().colour()>>>24);
            assertTrue(Math.abs(q.c().x()-55) > 7);
            assertTrue(q.c().z() < q.a().z());
        }
    }

    @Test void workLightsAndColdStorageAreSeparate() {
        assertSame(GreatHall.MARKET, GreatHall.at(91,55,20));
        assertSame(GreatHall.FREEZER, GreatHall.at(92,40,20));
        assertNull(GreatHall.at(92,55,20));
        int lamp = GreatHall.MARKET.light(21,-4,22);
        int shadow = GreatHall.MARKET.light(29,-4,22);
        int frost = GreatHall.FREEZER.light(16,-4,30);
        assertTrue((lamp>>16&255) > (shadow>>16&255));
        assertTrue((frost&255) > (frost>>16&255));
        assertNotEquals(GreatHall.KITCHEN.light(31,0,42),GreatHall.KITCHEN.light(31,0,57));
    }

    @Test void gratesAndServicePipesLeaveHeadroomOnTheWalkway() {
        var panels = new ArrayList<CityBackdrop.Panel>();
        Slaughterhouse.corridors(new VaultMesh(panels));
        assertTrue(panels.stream().anyMatch(q -> q.a().y() < -3));
        assertTrue(panels.stream().anyMatch(q -> q.a().y() > 3));
        for (var q : panels) {
            var corners = List.of(q.a(),q.b(),q.c(),q.d());
            assertTrue(corners.stream().allMatch(v -> v.y() <= -3)
                    || corners.stream().allMatch(v -> v.y() > 3 && v.y() <= 4));
        }
        assertFalse(RegionLandmarks.build(96,110,80).isEmpty());
        assertTrue(RegionLandmarks.build(96,110,86).isEmpty());
    }

    @Test void movingFiguresKeepTheirFillLightAndCrossCellEdgesSmoothly() {
        var light = new RegionLight(GreatHall.RIPON);
        int foot = SpriteLighting.tint(light,54,0,90,false);
        int face = SpriteLighting.tint(light,54,0,90,true);
        assertTrue((face&255)>(foot&255));
        assertEquals(foot, SpriteLighting.tint(light,53.9999F,0,90,false));
        assertEquals(foot, SpriteLighting.tint(light,54.0001F,0,90,false));
    }

    @Test void lightFallsOnTheFloorFromTheClerestoryAndEntranceLamps() {
        var light = new RegionLight(GreatHall.RIPON);
        assertEquals(0xff000000, LightMath.mix(0,0xffffff,-1));
        assertEquals(0xffffffff, LightMath.mix(0,0xffffff,1.3F));
        assertEquals(0xff7f7f7f, LightMath.mix(0,0xffffff,.5F));
        assertTrue(light.lightsProps());
        assertEquals(-1,light.colour(-1,0,50));
        assertEquals(light.colour(41,0,70),light.colour(69,0,70));
        assertNotEquals(light.colour(41,0,70),light.colour(41,0,74));
        assertNotEquals(light.colour(55,0,119),light.colour(55,0,116));
    }
}
