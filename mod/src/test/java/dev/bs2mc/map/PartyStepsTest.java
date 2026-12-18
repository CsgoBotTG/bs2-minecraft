package dev.bs2mc.map;

import static dev.bs2mc.map.MapWorld.*;
import static org.junit.jupiter.api.Assertions.*;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class PartyStepsTest {
    @Test
    void onlyCountMovesToANeighbourOnTheSameMap() {
        long start = key(101, 21, 21);
        assertTrue(adjacent(start, key(101, 22, 21)));
        assertTrue(adjacent(start, key(101, 20, 22)));
        assertFalse(adjacent(start, start));
        assertFalse(adjacent(start, key(101, 23, 21)));
        assertFalse(adjacent(start, key(1, 21, 22)));
    }

    @Test
    void parkSeamCountsOneStepAndDoesNotBridgeOtherMaps() {
        assertTrue(adjacent(key(6, 0, 48), key(6, 74, 48)));
        assertTrue(adjacent(key(6, 74, 48), key(6, 0, 47)));
        assertFalse(adjacent(key(6, 0, 48), key(6, 74, 45)));
        assertFalse(adjacent(key(6, 0, 48), key(6, 73, 48)));
        assertFalse(adjacent(key(4, 0, 48), key(4, 74, 48)));
    }

    @Test
    void wrapOnlyWhenWalkingAcrossTheTwoHorizontalEdges() {
        var park = new MapLayout(6, 7, -100, 64, 40, 75, 75, new int[0], new int[0], new int[0], true);
        Vec3 west = new Vec3(-99.9,64,100), east = new Vec3(49.9,64,100);
        assertEquals(150, parkOffset(park, west, west.add(-0.2,0,0)));
        assertEquals(-150, parkOffset(park, east, east.add(0.2,0,0)));
        assertEquals(0, parkOffset(park, east, east.add(-0.2,0,0)));
        assertEquals(0, parkOffset(park, east, west.add(-0.2,0,0)));
        assertEquals(0, parkOffset(park, west, west.add(-0.2,-4,0)));
        var corner = new Vec3(-99.9,64,40.1);
        assertEquals(0, parkOffset(park, corner, corner.add(-0.2,0,-0.2)));
    }
}
