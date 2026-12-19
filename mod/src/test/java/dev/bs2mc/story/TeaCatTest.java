package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.entity.MapEventEntity;
import dev.bs2mc.entity.TeaCat;
import dev.bs2mc.map.MapLayout;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class TeaCatTest {
    @Test void onlyTheTeaTreeGetsTheCorrectedAnchor() {
        Assumptions.assumeTrue(Files.isRegularFile(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data/Map156.rvdata2")));
        var cat = StoryData.event(156, 45);
        var talk = StoryData.event(156, 46);
        assertEquals(45, StoryRunner.examineDrawing(156, 46));
        assertEquals(46, StoryRunner.examineDrawing(2, 46));
        assertEquals(36, talk.x());
        assertEquals(35, talk.y());
        var old = new MapEvents.Place(45, 73, 2, 67, MapEventEntity.BILLBOARD, 0, 1);
        var place = MapEvents.teaPartyCat(old, cat);
        assertEquals(new Vec3(72.25, 4.5, 71), new Vec3(place.x(), place.y(), place.z()));
        assertSame(place, MapEvents.teaPartyCat(place, cat));
        assertSame(old, MapEvents.teaPartyCat(old, talk));
        var state = new StoryState();
        assertNull(state.page(156, cat));
        assertNull(state.page(156, talk));
        state.setSw(107, true);
        assertSame(cat.pages().getFirst(), state.page(156, cat));
        assertEquals(1, cat.pages().getFirst().moveSpeed());
        assertEquals(0, cat.pages().getFirst().pattern());
        assertEquals(2, cat.pages().getFirst().direction());
        assertSame(talk.pages().getFirst(), state.page(156, talk));
        assertTrue(talk.pages().getFirst().list().stream().anyMatch(c -> c.code() == 101 && c.s(0).equals("チェシャ猫")));
        state.setVar(38, 30);
        assertSame(talk.pages().get(1), state.page(156, talk));
        state.setSw(406, true);
        assertEquals("", state.page(156, cat).characterName());
        assertSame(talk.pages().get(2), state.page(156, talk));
        state.setVar(38, 0);
        assertSame(cat.pages().get(2), state.page(156, cat));
        assertSame(talk.pages().get(3), state.page(156, talk));
    }

    @Test void idleFramesUseTheOriginalSeventeenFrameDelayAndKeepTheSameBranch() {
        var map = new MapLayout(156, 0, 1000, 64, 800, 50, 50, new int[0], new int[0], new int[0], true);
        assertTrue(TeaCat.perched(map, new Vec3(1072.25, 68.5, 871)));
        assertFalse(TeaCat.perched(map, new Vec3(1073, 66, 867)));
        assertFalse(TeaCat.perched(null, TeaCat.PERCH));
        int[] ticks = {0, 5, 6, 11, 12, 16, 17, 22, 23, 68};
        int[] frames = {0, 0, 1, 1, 2, 2, 1, 1, 0, 0};
        for (int i = 0; i < ticks.length; i++) assertEquals(frames[i], TeaCat.pattern(ticks[i]));
    }

    @Test void allThreeSourceFramesRestOnTheSameOpaqueRow() throws IOException {
        var path = Path.of(System.getProperty("bs2mc.gameDir", ""), "Graphics/Characters", TeaCat.SHEET + ".png");
        Assumptions.assumeTrue(Files.isRegularFile(path));
        var sheet = ImageIO.read(path.toFile());
        assertEquals(132, sheet.getWidth());
        assertEquals(192, sheet.getHeight());
        for (int frame = 0; frame < 3; frame++) {
            int top = 48, bottom = -1;
            for (int y = 0; y < 48; y++) for (int x = 0; x < 44; x++) {
                if ((sheet.getRGB(frame * 44 + x, y) >>> 24) <= 40) continue;
                top = Math.min(top, y);
                bottom = Math.max(bottom, y);
            }
            assertEquals(14, top);
            assertEquals(40, bottom);
        }
    }

    @Test void approachFromThePathAndTheTableTargetsTheCatNotTheTrunk() {
        var base = TeaCat.PERCH;
        var face = base.add(0, 1, 0);
        for (var eye : new Vec3[]{new Vec3(73, 1.62, 73), new Vec3(69, 1.62, 71)}) {
            assertTrue(TeaCat.hit(eye, face.subtract(eye).normalize(), base, 1, 3.6) > 3.6);
            assertEquals(-1, TeaCat.hit(eye, eye.subtract(face).normalize(), base, 1, 3.6));
            assertEquals(-1, TeaCat.hit(eye, base.add(0, -1, 0).subtract(eye).normalize(), base, 1, 3.6));
        }
        var south = base.add(0, -2, 2);
        assertEquals(-1, TeaCat.hit(south, face.add(1, 0, 0).subtract(south).normalize(), base, 1, 3.6));
        var far = base.add(0, -2, 4);
        assertEquals(-1, TeaCat.hit(far, face.subtract(far).normalize(), base, 1, 3.6));
    }
}
