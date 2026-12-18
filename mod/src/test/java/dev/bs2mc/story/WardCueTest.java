package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.data.RObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class WardCueTest implements Interpreter.Host {
    private final StoryState story = new StoryState();
    private int sounds, flashes;

    @Override public StoryState state() { return story; }
    @Override public void transfer(int map, int x, int y, int dir) { fail("unexpected transfer"); }
    @Override public void message(String face, int index, int position, String text, List<String> choices, int cancel) {
        fail("unexpected prompt");
    }
    @Override public void audio(String kind, RObject file, int fade) { assertEquals("se",kind); sounds++; }
    @Override public void screen(String op, int[] args, String name) { assertEquals("flash",op); flashes++; }

    @Test void hallucinationsFireOnceAcrossEachStripAndLeaveTheDoorToThePlayer() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        for (int id : new int[]{46,47,48,49,50,52,53,54}) {
            var e = StoryData.event(66,id);
            int flag = id < 50 ? 225 : 455, condition = id < 50 ? 84 : 14;
            story.setSw(condition,false);
            story.setSw(flag,false);
            sounds = flashes = 0;
            assertEquals(0,WardCue.trigger(this,e.x(),e.y()));
            story.setSw(condition,true);
            assertEquals(id,WardCue.trigger(this,e.x(),e.y()));
            assertTrue(story.sw(flag));
            assertEquals(0,WardCue.trigger(this,e.x(),e.y()));
            assertEquals(0,WardCue.trigger(this,id < 50 ? 57 : 10,id < 50 ? 11 : 19));
            assertEquals(id < 50 ? 2 : 1,sounds);
            assertEquals(1,flashes);
            assertEquals(0,WardCue.trigger(this,57,6));
            assertEquals(0,story.var(11));
        }
    }

    @Test void rejectOtherEventsTransfersAndWaitingFlashes() {
        var list = new ArrayList<StoryData.Cmd>();
        list.add(new StoryData.Cmd(121,0,List.of(455,455,0)));
        list.add(new StoryData.Cmd(250,0,List.of()));
        list.add(new StoryData.Cmd(224,0,List.of(0,30,false)));
        list.add(new StoryData.Cmd(0,0,List.of()));
        assertTrue(WardCue.safe(52,list));
        assertFalse(WardCue.safe(51,list));
        assertFalse(WardCue.safe(46,list));
        list.set(2,new StoryData.Cmd(224,0,List.of(0,30,true)));
        assertFalse(WardCue.safe(52,list));
        list.set(2,new StoryData.Cmd(201,0,List.of()));
        assertFalse(WardCue.safe(52,list));
    }
}
