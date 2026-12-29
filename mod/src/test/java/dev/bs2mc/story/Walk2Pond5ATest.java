package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.map.MapLayout;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class Walk2Pond5ATest {
    @Test void localRouteIsNotAnEscapeOrAKeyedDoor() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var slide = StoryData.event(37,29).pages().getFirst();
        assertNotNull(EscapeDoor.pondSlide(37,29,slide));
        assertNull(EscapeDoor.pondSlide(37,28,slide));
        assertEquals(0, EscapeDoor.exit(37,29,slide,false));
        for (var p : StoryData.event(37,35).pages().subList(0,2)) {
            assertTrue(PatrolGroup.soloExit(37,35,p));
            assertNull(EscapeDoor.pondSlide(37,29,p));
        }
        assertEquals(54, EscapeDoor.exit(51,20,StoryData.event(51,20).pages().getFirst(),false));
        var north = StoryData.event(5,23).pages().getFirst();
        assertEquals(12, EscapeDoor.exit(5,23,north,true));
        assertEquals(0, EscapeDoor.exit(5,23,north,false));
        for (var p : StoryData.event(51,3).pages()) assertNull(EscapeDoor.pondSlide(37,29,p));
    }

    @Test void onlyRidersAtTheLipFollowTheSlide() {
        var pond = new MapLayout(37,0,0,64,0,65,65,new int[0],new int[65*65],new int[0],true);
        assertTrue(PlayerRoute.pondApproach(pond,new Vec3(93,1,67)));
        assertTrue(PlayerRoute.pondApproach(pond,new Vec3(93,2,68.1)));
        assertFalse(PlayerRoute.pondApproach(pond,new Vec3(91,1,67)));
        assertFalse(PlayerRoute.pondApproach(pond,new Vec3(93,1,63)));
        pond.tops()[46+38*65] = MapLayout.NO_TOP;
        assertFalse(PlayerRoute.pondApproach(pond,new Vec3(93,1,67)));
    }
}
