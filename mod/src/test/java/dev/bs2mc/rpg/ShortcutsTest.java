package dev.bs2mc.rpg;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class ShortcutsTest {
    @Test void handIconsComeFromTheEquippedWeaponAndArmourTables() {
        Assumptions.assumeTrue(Files.isRegularFile(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data/Actors.rvdata2")));
        assertEquals(398, Shortcuts.equipmentIcon('w', 101)); // knight
        assertEquals(497, Shortcuts.equipmentIcon('a', 51));
        assertEquals(285, Shortcuts.equipmentIcon('w', 222)); // hunter
        assertEquals(706, Shortcuts.equipmentIcon('a', 65));
        assertEquals(0, Shortcuts.equipmentIcon('w', 0));
        assertEquals(0, Shortcuts.equipmentIcon('a', 0));
        assertEquals(-1, Shortcuts.equipmentIcon('w', 1)); // blank database record
        assertEquals(-1, Shortcuts.equipmentIcon('a', Integer.MAX_VALUE));
    }

    @Test void oldSaveGetsPersonalFlaskAndClearingItSurvivesReload() {
        var old = JsonParser.parseString("{\"actor\":1,\"level\":1,\"flasks\":2}");
        var first = Hero.Data.CODEC.parse(JsonOps.INSTANCE, old).getOrThrow();
        var second = Hero.Data.CODEC.parse(JsonOps.INSTANCE, old).getOrThrow();
        assertEquals(Shortcuts.code('i', 1), first.shortcuts[8]);
        Shortcuts.assign(first.shortcuts, 8, 0);
        var saved = Hero.Data.CODEC.encodeStart(JsonOps.INSTANCE, first).getOrThrow();
        var loaded = Hero.Data.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow();
        assertArrayEquals(new int[9], loaded.shortcuts);
        assertEquals(2, loaded.flasks);
        assertEquals(Shortcuts.FLASK, second.shortcuts[8]);
    }

    @Test void ninePositionsSwapWithoutCopyingOrConfusingEqualIds() {
        var data = new Hero.Data();
        for (int i = 0; i < 8; i++) Shortcuts.assign(data.shortcuts, i, Shortcuts.code("iwam".charAt(i % 4), 3 + i / 4));
        int previous = data.shortcuts[0];
        Shortcuts.assign(data.shortcuts, 0, Shortcuts.FLASK);
        assertEquals(previous, data.shortcuts[8]);
        assertEquals(9, Arrays.stream(data.shortcuts).distinct().count());
        assertEquals(Shortcuts.FLASK, data.shortcuts[0]);
        var saved = Hero.Data.CODEC.encodeStart(JsonOps.INSTANCE, data).getOrThrow();
        assertArrayEquals(data.shortcuts, Hero.Data.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow().shortcuts);
    }
}
