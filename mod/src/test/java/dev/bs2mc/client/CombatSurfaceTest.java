package dev.bs2mc.client;

import dev.bs2mc.map.MapLayout;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CombatSurfaceTest {
    @Test void fogAndCircleFollowStairsButNeverClimbAWallOrDropIntoTheVoid() {
        for (int dy = -2; dy <= 2; dy++)
            assertEquals((float) dy, Telegraph.rise(61 + dy, 62));
        assertEquals(0F, Telegraph.rise(64, 62));
        assertEquals(0F, Telegraph.rise(54, 62));
        assertEquals(0F, Telegraph.rise(MapLayout.NO_TOP, 62));
        assertEquals(0F, Telegraph.rise(61, 62.0001));
    }
}
