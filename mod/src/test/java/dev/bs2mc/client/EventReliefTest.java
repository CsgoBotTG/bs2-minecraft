package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.story.StoryData;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class EventReliefTest {
    @Test void onlyKnownArtAndDimensions() {
        assertNull(EventRelief.match("!door", 0, 384, 256)); // secret bookcase
        assertNull(EventRelief.match("!door", 2, 384, 512));
        assertNull(EventRelief.match("!Flame", 1, 384, 256));
        assertNull(EventRelief.match("Actor1", 1, 384, 256));
        assertNull(EventRelief.match("!$アイアンメイデン", 0, 96, 256)); // roaming enemy
    }

    @Test void onlyTheRecessedMirrorNeedsToClearTheWall() {
        assertTrue(EventRelief.MIRROR.recessed(65,7,199));
        assertFalse(EventRelief.MIRROR.recessed(65,7,200.04));
        assertFalse(EventRelief.MIRROR.recessed(65,9,199));
        assertFalse(EventRelief.MIRROR.recessed(66,7,199));
        assertFalse(EventRelief.LEVER.recessed(65,7,199));
    }

    @Test void onlyTheReturnGateFitsThisOpening() {
        var gate = EventRelief.match("!Doorh4",7,384,512);
        assertSame(EventRelief.GATE, gate);
        assertNull(EventRelief.match("!Doorh4",6,384,512));
        assertTrue(gate.fitsGate(51,47,118.02));
        assertFalse(gate.fitsGate(408,47,118.02));
        assertFalse(gate.fitsGate(51,47,119));
        assertEquals(31,gate.visibleWidth());
        assertEquals(57,gate.visibleHeight());
        assertEquals(64,EventRelief.PANEL.visibleHeight());
    }

    @Test void everyGateFrameHasTheSameLintelAndTheLeafClearsTheOpening() throws Exception {
        var file = Path.of(System.getProperty("bs2mc.gameDir",""),"Graphics/Characters/!Doorh4.png");
        Assumptions.assumeTrue(Files.isRegularFile(file));
        check(51,3,384,512,EventRelief.GATE);
        var sheet = javax.imageio.ImageIO.read(file.toFile());
        for (int col=9;col<=11;col++) {
            int previous = 32;
            for (int row=4;row<=7;row++) {
                var image = sheet.getSubimage(col*32,row*64,32,64);
                var edges = EventRelief.GATE.outline(image::getRGB);
                assertTrue(edges.contains(new EventRelief.Edge(0,7,31,7,0,-1)));
                assertTrue(edges.stream().allMatch(e -> e.y()>=7 && e.endX()<=31));
                int occupied = 0;
                for (int x=0;x<32;x++) if ((image.getRGB(x,30)>>>24)>=26) occupied++;
                assertTrue(occupied < previous);
                previous = occupied;
            }
            assertEquals(8,previous);
        }
    }

    @Test void joinsRunsAndLeavesTheOpeningEmpty() {
        var door = EventRelief.LIBRARY;
        assertTrue(door.outline((x,y) -> 0).isEmpty());
        assertEquals(4,door.outline((x,y) -> -1).size());
        var frame = door.outline((x,y) -> x<2 || x>=30 || y<2 ? -1 : 0);
        assertEquals(8,frame.size());
        assertTrue(frame.contains(new EventRelief.Edge(2,2,30,2,0,1)));
        assertTrue(frame.contains(new EventRelief.Edge(2,2,2,32,1,0)));
        assertTrue(frame.contains(new EventRelief.Edge(30,2,30,32,-1,0)));
    }

    @Test void bothMirrorPagesAndTheThreeDoorFamiliesKeepTheirOwnArt() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir",""),"Data")));
        check(65,2,96,256,EventRelief.MIRROR);
        check(101,6,384,256,EventRelief.LIBRARY);
        check(53,45,384,512,EventRelief.BRASS);
        check(53,65,1152,768,EventRelief.LUTWIDGE);
        check(51,20,384,512,EventRelief.PANEL);
        for (int id : new int[]{7,22,27}) check(157,id,384,512,EventRelief.LEVER);
    }

    private static void check(int map,int id,int w,int h,EventRelief expected) {
        for (var page : StoryData.event(map,id).pages())
            assertSame(expected, EventRelief.match(page.characterName(),page.characterIndex(),w,h));
    }
}
