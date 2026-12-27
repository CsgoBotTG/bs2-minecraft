package dev.bs2mc.client;

import dev.bs2mc.map.VoxMap;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class IndoorFigureTest {
    @Test void wardLightFallsAcrossFiguresKeepingFacesReadable() {
        var lamp = new VoxMap.Free(5,5,5,0,false,false,true,new float[12],null,new float[]{0,-1,0});
        var ward = new WardLight(20,20,List.of(lamp),(x,y,z)->false);
        int foot = SpriteLighting.tint(ward,14,5,false);
        int head = SpriteLighting.tint(ward,14,5,true);
        assertTrue(head > foot);
        assertTrue(SpriteLighting.tint(ward,5,5,true)>head);
        assertEquals(SpriteLighting.tint(ward,8.999F,5,false), SpriteLighting.tint(ward,9,5,false));
    }

    @Test void fittingsLightPassingCharactersButDoNotRecolourStaticSigns() {
        var light = new RegionLight(RoomCeiling.at(62),20,20,List.of(new RoomCeiling.Lamp(5,5)),(x,y,z)->false);
        assertTrue(light.lightsFigures());
        assertFalse(light.lightsProps());
        assertTrue(SpriteLighting.tint(light,5,1,5,true)>SpriteLighting.tint(light,14,1,5,true));
    }
}
