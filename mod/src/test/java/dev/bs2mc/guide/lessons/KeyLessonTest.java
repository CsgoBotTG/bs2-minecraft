package dev.bs2mc.guide.lessons;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class KeyLessonTest {
    @Test void crossingTheThresholdConsumesOneKeyAndCompletesOnce() {
        var lesson = new KeyLesson();
        assertFalse(lesson.unlock());
        assertTrue(lesson.pickUp());
        assertFalse(lesson.pickUp());
        assertTrue(lesson.unlock());
        assertFalse(lesson.unlock());
        assertFalse(lesson.throughDoor(.1,-3));
        assertFalse(lesson.throughDoor(.1,-4));
        assertTrue(lesson.throughDoor(0,-5.5));
        assertFalse(lesson.throughDoor(0,-6));
        assertEquals(KeyLesson.Stage.RETURNED, lesson.stage());
    }

    @Test void anotherPupilAndSideRoutesDoNotCompleteTheLesson() {
        var a = new KeyLesson();
        var b = new KeyLesson();
        a.pickUp();
        assertFalse(b.unlock());
        assertTrue(a.unlock());
        assertFalse(a.throughDoor(0,-6));
        assertFalse(a.throughDoor(0,-4));
        assertFalse(a.throughDoor(2,-5));
        assertFalse(a.throughDoor(0,-6));
        assertTrue(b.pickUp());
        assertTrue(b.unlock());
        assertFalse(b.throughDoor(0,-3));
        assertFalse(b.throughDoor(0,-4));
        assertTrue(b.throughDoor(0,-6));
        assertEquals(KeyLesson.Stage.OPEN, a.stage());
    }
}
