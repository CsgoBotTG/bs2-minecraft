package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class Walk2_4dTest {
    @Test void onlyTheSwitchGripAndShaftLeaveSpaceAboveTheSocket() {
        var lever = EventRelief.match("!_switches",1,384,512);
        assertSame(EventRelief.LEVER,lever);
        assertNull(EventRelief.match("!_switches",0,384,512));
        assertNull(EventRelief.match("!_switches",1,384,256));
        assertNull(EventRelief.match("Actor1",1,384,512));
        for (int row=0; row<4; row++) {
            var parts = lever.sections(row,(x,y) -> -1);
            assertEquals(3,parts.size());
            var grip = parts.getFirst();
            var shaft = parts.get(1);
            var socket = parts.getLast();
            assertEquals(0,grip.top());
            assertEquals(grip.bottom(),shaft.top());
            assertEquals(shaft.bottom(),socket.top());
            assertEquals(46,socket.top());
            assertEquals(64,socket.bottom());
            assertTrue(grip.back()<shaft.back() && grip.front()>shaft.front());
            assertTrue(socket.back()<grip.back() && socket.front()>grip.front());
            for (var part : parts) {
                assertEquals(4,part.edges().size());
                assertTrue(part.edges().stream().allMatch(edge ->
                        edge.y()>=part.top() && edge.endY()<=part.bottom()));
            }
        }
        for (var other : EventRelief.values()) {
            if (other==lever) continue;
            var parts = other.sections(0,(x,y) -> -1);
            assertEquals(1,parts.size());
            assertEquals(0F,parts.getFirst().back());
            assertEquals(2F,parts.getFirst().front());
        }
    }

    @Test void keepOnlyTheMeasuredDoorFrames() {
        for (int i : new int[]{0,2,4,5})
            assertSame(EventRelief.FRAMED,EventRelief.match("!_doors",i,1152,768));
        for (int i : new int[]{1,6,7})
            assertNull(EventRelief.match("!_doors",i,1152,768));
        assertNull(EventRelief.match("!_doors",4,1152,512));
        assertSame(EventRelief.LUTWIDGE,EventRelief.match("!_doors",3,1152,768));
    }

    @Test void everyLeafUsesTheCurrentSilhouetteAndFitsItsExistingFrame() throws Exception {
        var file = Path.of(System.getProperty("bs2mc.gameDir",""),"Graphics/Characters/!_doors.png");
        Assumptions.assumeTrue(Files.isRegularFile(file));
        var sheet = javax.imageio.ImageIO.read(file.toFile());
        for (int index : new int[]{0,2,4,5}) {
            var door = dev.bs2mc.entity.DoorFrame.of("!_doors",index);
            var relief = EventRelief.match("!_doors",index,sheet.getWidth(),sheet.getHeight());
            int left = Math.round(48-door.shift(1)*16-door.width(1)*8);
            int right = left+Math.round(door.width(1)*16);
            int bottom = Math.round(96-door.drop(1)*16);
            int top = bottom-Math.round(door.height(1)*16);
            for (int col=0; col<3; col++) for (int row=0; row<4; row++) {
                var image = sheet.getSubimage((index%4*3+col)*96,(index/4*4+row)*96,96,96);
                var part = relief.sections(row,image::getRGB).getFirst();
                assertFalse(part.edges().isEmpty());
                assertEquals(relief.outline(image::getRGB),part.edges());
                assertTrue(part.edges().stream().allMatch(e -> e.x()>=left && e.endX()<=right
                        && e.y()>=top && e.endY()<=bottom));
            }
        }
    }

    @Test void onlyClosedDoorsHaveAHandleWithFourReturns() {
        for (var kind : EventRelief.values()) {
            int count = switch (kind) {
                case MIRROR, LEVER, FRAMED -> 0;
                default -> 4;
            };
            for (int row=0; row<8; row++)
                assertEquals(row%4==0 ? count : 0,kind.handle(row).size());
        }
    }

    @Test void allTwelveSwitchFramesHaveTheSameFootAndAConnectedStem() throws Exception {
        var file = Path.of(System.getProperty("bs2mc.gameDir",""),"Graphics/Characters/!_switches.png");
        Assumptions.assumeTrue(Files.isRegularFile(file));
        var sheet = javax.imageio.ImageIO.read(file.toFile());
        for (int col=3; col<6; col++) for (int row=0; row<4; row++) {
            var frame = sheet.getSubimage(col*32,row*64,32,64);
            var parts = EventRelief.LEVER.sections(row,frame::getRGB);
            assertTrue(parts.getLast().edges().contains(new EventRelief.Edge(5,46,28,46,0,-1)));
            assertTrue(parts.getLast().edges().contains(new EventRelief.Edge(5,57,28,57,0,1)));
            for (int y : new int[]{parts.getFirst().bottom(),parts.getLast().top()}) {
                boolean connected = false;
                for (int x=0; x<32; x++) {
                    if ((frame.getRGB(x,y-1)>>>24)>=26 && (frame.getRGB(x,y)>>>24)>=26)
                        connected = true;
                }
                assertTrue(connected);
            }
        }
    }
}
