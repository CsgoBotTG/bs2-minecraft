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

    private static List<?> animations() throws IOException {
        String dir = System.getProperty("bs2mc.gameDir", "");
        Assumptions.assumeTrue(!dir.isEmpty() && Files.isDirectory(Path.of(dir, "Data")));
        return (List<?>) GameFiles.open(Path.of(dir), null).loadData("Animations");
    }

    @Test void mixedSheetsAndAuthoredGaps() throws IOException {
        var animations = animations();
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
        var heal = (RObject) animations.get(37);
        assertTrue(AnimationCells.needsParticles(heal, 9, new int[] {960, 960}, MISSING));
        assertFalse(AnimationCells.needsParticles(heal, 9, FULL, MISSING));
        assertFalse(AnimationCells.needsParticles(heal, 10, MISSING, MISSING));
    }

    @Test void flashesUseTheLocalTimingAndTheWeaponArtClock() {
        var c = new RObject("Color");
        c.fields.put("red", 255D);
        c.fields.put("green", 100D);
        c.fields.put("alpha", 200D);
        var hit = new RObject("RPG::Animation::Timing");
        hit.fields.put("frame", 2);
        hit.fields.put("flash_scope", 1);
        hit.fields.put("flash_duration", 5);
        hit.fields.put("flash_color", c);
        var animation = new RObject("RPG::Animation");
        animation.fields.put("timings", List.of(hit));
        assertNull(AnimationCells.flash(animation, 1.99F, 4));
        var peak = AnimationCells.flash(animation, 2, 4);
        assertEquals(0xFF6400, peak.rgb());
        assertEquals(200 / 255F, peak.alpha());
        assertEquals(peak.alpha() / 2, AnimationCells.flash(animation, 3.875F, 4).alpha());
        assertNull(AnimationCells.flash(animation, 5.75F, 4));
        assertNotNull(AnimationCells.flash(animation, 5.75F, 2));
        assertNull(AnimationCells.flash(animation, 7, 2));
        hit.fields.put("flash_scope", 2);
        assertNull(AnimationCells.flash(animation, 2, 4));
    }

    @Test void graverobberSwordKeepsBothSweepsWhilePoisonPlays() throws IOException {
        var animations = animations();
        var sword = (RObject) animations.get(243);
        var venom = (RObject) animations.get(299);
        assertEquals(SpellLight.Shape.SWORD, SpellLight.shape(243));
        assertEquals(SpellLight.Shape.VENOM, SpellLight.shape(299));
        assertEquals(0x009632, AnimationCells.flash(venom, 0, 4).rgb());
        for (int frame = 0; frame < 12; frame++) {
            // Skill 35 begins ten game ticks before T42p1 command 337 on the same actor.
            int poisonFrame = frame + 7;
            assertTrue(AnimationCells.needsParticles(sword, frame, MISSING, MISSING));
            assertTrue(AnimationCells.needsParticles(venom, poisonFrame, MISSING, MISSING));
            assertFalse(AnimationCells.needsParticles(sword, frame, FULL, MISSING));
            assertFalse(AnimationCells.needsParticles(venom, poisonFrame, FULL, FULL));
            var cell = ((RObject) sword.list("frames").get(frame)).table("cell_data");
            assertEquals(frame % 6, cell.get(0));
            assertEquals(frame < 6 ? 315 : 180, cell.get(0, 4, 0));
        }
        assertEquals(0xFF6400, AnimationCells.flash(sword, 2, 4).rgb());
        assertNull(AnimationCells.flash(sword, 6, 4));
        assertEquals(0xFF6400, AnimationCells.flash(sword, 8, 4).rgb());
    }

    @Test void backstabKeepsTheImpactOnFrameOneAndTheLastSingleSheetFrame() throws IOException {
        var backstab = (RObject) animations().get(218);
        assertEquals(SpellLight.Shape.BACKSTAB, SpellLight.substitute(218, true));
        assertNull(SpellLight.substitute(218, false));
        assertNull(AnimationCells.flash(backstab, 0, 4));
        assertEquals(0xFF0000, AnimationCells.flash(backstab, 1, 4).rgb());
        assertEquals(7, backstab.list("frames").size());
        for (int f = 0; f < 7; f++) {
            assertTrue(AnimationCells.needsParticles(backstab, f, MISSING, MISSING));
            assertFalse(AnimationCells.needsParticles(backstab, f, FULL, MISSING));
            assertEquals(f == 6, AnimationCells.needsParticles(backstab, f, MISSING, FULL));
        }
    }

    @Test void throneRoomMapCuesKeepTheDeliberateGapInTheLightning() throws IOException {
        assertEquals(SpellLight.Shape.BOLT, SpellLight.substitute(65, false));
        assertEquals(SpellLight.Shape.FIRE, SpellLight.substitute(57, false));
        assertNull(SpellLight.substitute(299, false));
        assertNull(SpellLight.substitute(31, false));
        var animations = animations();
        var bolt = (RObject) animations.get(65);
        var fire = (RObject) animations.get(57);
        assertNull(AnimationCells.column(bolt, 1));
        assertEquals(new AnimationCells.Column(16, 288), AnimationCells.column(bolt, 3));
        assertEquals(new AnimationCells.Column(0, 176), AnimationCells.column(fire, 3));
        for (int i = 0; i < 8; i++) {
            assertEquals(i < 7 && i != 1, AnimationCells.needsParticles(bolt, i, MISSING, MISSING));
            assertTrue(AnimationCells.needsParticles(fire, i, MISSING, MISSING));
            assertFalse(AnimationCells.needsParticles(bolt, i, FULL, MISSING));
            assertFalse(AnimationCells.needsParticles(fire, i, FULL, MISSING));
        }
    }
}
