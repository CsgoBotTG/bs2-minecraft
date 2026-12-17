package dev.bs2mc.rpg;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class ShortcutsTest {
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
