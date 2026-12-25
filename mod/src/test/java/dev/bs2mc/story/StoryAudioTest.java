package dev.bs2mc.story;

import dev.bs2mc.net.AudioPayload;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StoryAudioTest {
    @Test void onlyIdenticalLoopCommandsAreCoalescedPerListener() {
        var host = new StoryAudio.Listener();
        var guest = new StoryAudio.Listener();
        var ward = new AudioPayload("bgs", "ward", 100, 100, 0);
        var music = new AudioPayload("bgm", "ward", 100, 100, 0);
        var effect = new AudioPayload("se", "footstep", 80, 100, 0);
        var fade = new AudioPayload("bgs", "", 0, 0, 2);
        var stop = new AudioPayload("bgs", "", 0, 0, 0);
        assertTrue(host.accepts(ward));
        assertTrue(host.accepts(music));
        for (int tick = 0; tick < 1000; tick++) {
            assertFalse(host.accepts(new AudioPayload("bgs", "ward", 100, 100, 0)));
            assertFalse(host.accepts(music));
        }
        assertTrue(guest.accepts(music));
        assertTrue(guest.accepts(ward));
        assertTrue(host.accepts(effect));
        assertTrue(host.accepts(effect));
        assertTrue(host.accepts(new AudioPayload("bgs", "ward", 100, 85, 0)));
        assertTrue(host.accepts(new AudioPayload("bgs", "ward", 80, 85, 0)));
        assertTrue(host.accepts(fade));
        assertTrue(host.accepts(stop));
        assertFalse(host.accepts(stop));
        assertFalse(host.accepts(music));
        assertTrue(host.accepts(ward));
        assertTrue(guest.accepts(stop));
        assertTrue(guest.accepts(ward));
    }
}
