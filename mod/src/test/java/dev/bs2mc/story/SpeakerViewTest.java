package dev.bs2mc.story;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SpeakerViewTest {
    @Test void thresholdAndBothTwinsAreNotTheirSpeakers() {
        assertEquals(3, SpeakerView.actor(21, 6, "doro"));
        assertTrue(SpeakerView.matches("$ドロシー", "doro"));
        for (int event : new int[]{3, 4, 6}) {
            assertEquals(4, SpeakerView.actor(22, event, "トゥディ"));
            assertEquals(3, SpeakerView.actor(22, event, "トゥダム"));
        }
        assertFalse(SpeakerView.matches("トゥイードルディー", "トゥダム"));
        assertFalse(SpeakerView.matches("", ""));
        assertFalse(SpeakerView.matches("!_doors", "doro"));
        assertEquals(6, SpeakerView.actor(21, 6, ""));
    }
}
