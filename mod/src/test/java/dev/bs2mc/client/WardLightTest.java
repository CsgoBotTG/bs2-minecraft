package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.map.VoxMap;
import java.util.List;
import org.junit.jupiter.api.Test;

class WardLightTest {
    private static VoxMap.Free lamp(boolean diffuser) {
        return new VoxMap.Free(10,5,10,0,false,false,diffuser,new float[12],null,new float[]{0,-1,0});
    }

    @Test void wallsCutTheLightAndOrdinaryDetailsNeverBecomeFixtures() {
        var unlit = new WardLight(30,20,List.of(lamp(false)),(x,y,z)->false);
        var room = new WardLight(30,20,List.of(lamp(true)),(x,y,z)->x==13 && y==2);
        assertTrue(room.colour(10,10) > room.colour(12,10));
        assertTrue(room.colour(12,10) > room.colour(14,10));
        assertEquals(unlit.colour(14,10),room.colour(14,10));
        assertEquals(unlit.colour(20,10),room.colour(20,10));
        assertEquals(0xFFFFFFFF,room.colour(-1,0));
    }
}
