package dev.bs2mc.client;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class LocationTitleTest {
    @Test void onlyGameDisplayNamesAreUsed() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        assertEquals("Лютвидж", LocationTitle.read(2));
        assertEquals(LocationTitle.read(2), LocationTitle.read(5));
        assertEquals("Библиотека", LocationTitle.read(154));
        for (int id : new int[]{29, 99, 110, 185, 204}) assertEquals("", LocationTitle.read(id));
    }

    @Test void adjacentRoomsDoNotRestartTheClockAndHiddenFramesDoNotConsumeIt() {
        var title = new LocationTitle();
        for (int i = 0; i < 80; i++) assertFalse(title.update("A", false));
        for (int i = 0; i < 60; i++) assertTrue(title.update("A", true));
        assertFalse(title.update("A", true));
        assertFalse(title.update("", true));
        assertFalse(title.update("A", true));
        assertTrue(title.update("B", true));
        assertTrue(title.update("A", true));
        assertFalse(title.update("", true));
    }
}
