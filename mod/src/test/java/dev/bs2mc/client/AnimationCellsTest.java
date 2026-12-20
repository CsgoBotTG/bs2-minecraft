package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.RObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class AnimationCellsTest {
    private static final int[] MISSING = {1, 1}, FULL = {960, 1152};

    @Test void cellBoundsCheckBothAxesBeforeSampling() {
        assertTrue(AnimationCells.fits(129, FULL));
        assertFalse(AnimationCells.fits(130, FULL));
        assertFalse(AnimationCells.fits(4, new int[] {959, 192}));
        assertFalse(AnimationCells.fits(-1, FULL));
        assertFalse(AnimationCells.fits(200, FULL));
    }

    @Test void lightUsesCellOpacityOnceAndDimsNearTheViewer() {
        assertEquals(0x64808080, AnimationCells.color(100, 1, true, false));
        assertEquals(0x644D4D4D, AnimationCells.color(100, 1, true, true));
        assertEquals(0x64FFFFFF, AnimationCells.color(100, 1, false, false));
        assertEquals(0, AnimationCells.color(0, 0, true, false) >>> 24);
    }

    @Test void mixedSheetsAndAuthoredGaps() throws IOException {
        String dir = System.getProperty("bs2mc.gameDir", "");
        Assumptions.assumeTrue(!dir.isEmpty() && Files.isDirectory(Path.of(dir, "Data")));
        var animations = (List<?>) GameFiles.open(Path.of(dir), null).loadData("Animations");
        var disarm = (RObject) animations.get(135);
        assertEquals("Sword11", disarm.s("animation1_name"));
        assertEquals("Special13", disarm.s("animation2_name"));
        for (int frame = 0; frame < 11; frame++) {
            assertEquals(frame >= 6, AnimationCells.needsParticles(disarm, frame, FULL, MISSING));
            assertFalse(AnimationCells.needsParticles(disarm, frame, FULL, FULL));
        }
        var dagger = (RObject) animations.get(155);
        for (int frame = 8; frame <= 10; frame++)
            assertFalse(AnimationCells.needsParticles(dagger, frame, MISSING, MISSING));
        var backstab = (RObject) animations.get(218);
        assertTrue(AnimationCells.needsParticles(backstab, 1, MISSING, MISSING));
        assertFalse(AnimationCells.needsParticles(backstab, 1, MISSING, FULL));
        var heal = (RObject) animations.get(37);
        assertTrue(AnimationCells.needsParticles(heal, 9, new int[] {960, 960}, MISSING));
        assertFalse(AnimationCells.needsParticles(heal, 9, FULL, MISSING));
        assertFalse(AnimationCells.needsParticles(heal, 10, MISSING, MISSING));
    }
}
