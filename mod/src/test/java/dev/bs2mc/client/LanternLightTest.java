package dev.bs2mc.client;

import dev.bs2mc.map.VoxMap;
import java.util.List;
import net.neoforged.neoforge.client.model.quad.BakedColors;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LanternLightTest {
    private static VoxMap.Free glass(float offset, boolean lit) {
        return new VoxMap.Free(4,3,6,0,false,lit,false,
                new float[]{-.2F,0,offset, -.2F,.6F,offset, .2F,.6F,offset, .2F,0,offset},
                new float[8],new float[]{0,0,1});
    }

    @Test void onlyOneLightPerLamp() {
        var lamps = LanternLight.sources(List.of(glass(.2F,true), glass(-.2F,true), glass(2,false)));
        assertEquals(1, lamps.size());
        assertEquals(6, lamps.getFirst().z(),.001);
        assertEquals(3.3, lamps.getFirst().y(),.001);
        assertFalse(LanternLight.supports(6)); // loop has its own wrapped lighting
        assertFalse(LanternLight.supports(99));
        assertTrue(LanternLight.supports(9));
    }

    @Test void wallStopsLightAndCornerOfFloorIsShared() {
        var scene = new LanternLight(20,14,-3,10, List.of(glass(0,true)), (x,y,z)->x==6 && y>=0);
        assertTrue(scene.light(4,0,6)>scene.light(2,0,6));
        assertTrue(scene.light(5,0,6)>0);
        assertEquals(0,scene.light(7,0,6));
        assertEquals(0,scene.light(4,8,6));
        assertEquals(0,scene.light(-1,0,6));
        int warm = scene.colour(4,0,6,-1);
        assertTrue((warm>>16&255)>(warm&255));
        int cold = scene.colour(10,0,6,-1);
        assertTrue((cold>>16&255)<(cold&255));
        var vs = new Vector3f[]{new Vector3f(),new Vector3f(1,0,0),new Vector3f(1,0,1),new Vector3f(0,0,1)};
        var a = scene.surface(4,0,6,vs,BakedColors.DEFAULT);
        var b = scene.surface(5,0,6,vs,BakedColors.DEFAULT);
        assertEquals(a.color(1), b.color(0));
        assertEquals(a.color(2), b.color(3));
    }

    @Test void figuresMoveContinuouslyAndHaveFillLightAboveTheWaist() {
        var scene = new LanternLight(20,14,-3,20,List.of(glass(0,true)),(x,y,z)->false);
        int warm = SpriteLighting.tint(scene,4,0,6,false);
        int cold = SpriteLighting.tint(scene,16,0,6,false);
        int face = SpriteLighting.tint(scene,16,0,6,true);
        assertTrue((warm>>16&255)>(warm&255));
        assertTrue((cold>>16&255)<(cold&255));
        assertTrue((face>>16&255)>(cold>>16&255));
        assertEquals(255,face>>>24);
        for (int x=4; x<15; x++) {
            int before = SpriteLighting.tint(scene,x-.0001F,1,6,false);
            int after = SpriteLighting.tint(scene,x+.0001F,1,6,false);
            for (int shift : new int[]{0,8,16})
                assertTrue(Math.abs((before>>shift&255)-(after>>shift&255))<=1);
        }
        assertTrue(scene.light(4,15,6)>0);
    }

    @Test void shadeByStoneAndRoofStaysOnItsFloor() {
        var scene = new LanternLight(20,14,-3,10,List.of(),(x,y,z)->x==6 && y>=0);
        assertTrue((scene.colour(7,0,3,-1)&255)<(scene.colour(4,0,3,-1)&255));
        assertEquals(scene.colour(7,6,3,-1),scene.colour(4,6,3,-1));
        assertEquals(0xff,scene.colour(7,0,3,-1)>>>24);
    }
}
