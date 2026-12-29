package dev.bs2mc.guide.practice;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class Walk2_4bTest {
    @Test void groupOpensOnTheRightOfTheWestFacingPupilAwayFromTheKeyBench() {
        Vec3 forward = Vec3.directionFromRotation(0,90);
        Vec3 right = Vec3.directionFromRotation(0,180);
        Vec3 target = Sparring.offset(false);
        Vec3 flank = Sparring.offset(true);
        assertEquals(3,forward.dot(target),1e-5);
        assertEquals(3,flank.length(),1e-5);
        assertTrue(forward.dot(flank) > 2 && right.dot(flank) > 1);
        assertTrue(target.distanceTo(flank) > 1.5);
        for (int origin : new int[]{0,128}) {
            Vec3 start = new Vec3(origin - 1.5,80,.5);
            Vec3 spawn = start.add(flank);
            // The western end of the bench is (origin - 2, 80, -3).
            assertTrue(spawn.x < origin - 3 && spawn.z > -2);
            assertEquals(3,start.distanceTo(spawn),1e-5);
        }
    }
}
