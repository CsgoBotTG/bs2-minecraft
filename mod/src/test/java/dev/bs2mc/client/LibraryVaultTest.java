package dev.bs2mc.client;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LibraryVaultTest {
    @Test void galleryClearsThePlayableShelvesAndProgressLights() {
        for (var panel : LibraryVault.PANELS) {
            for (var point : List.of(panel.a(), panel.b(), panel.c(), panel.d())) {
                if (point.y() == .012F) {
                    assertTrue(LibraryVault.onRunner(point.x(), point.z()));
                } else {
                    assertTrue(point.y() >= 3.95F);
                    if (point.z() < 25 && point.x() > 22 && point.x() < 66)
                        assertTrue(point.y() >= 13.95F, point::toString);
                }
            }
        }
    }

    @Test void carpetStopsAtTheStairsAndLeavesTheCentreClear() {
        for (int x : new int[]{36, 38, 40, 48, 50, 52}) {
            assertTrue(LibraryVault.onRunner(x, 38));
            assertTrue(LibraryVault.onRunner(x, 74));
            assertFalse(LibraryVault.onRunner(x, 37));
            assertFalse(LibraryVault.onRunner(x, 75));
        }
        assertFalse(LibraryVault.onRunner(44, 56));
    }
}
