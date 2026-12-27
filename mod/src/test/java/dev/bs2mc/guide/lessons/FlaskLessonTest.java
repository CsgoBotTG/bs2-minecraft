package dev.bs2mc.guide.lessons;

import org.junit.jupiter.api.Test;
import static dev.bs2mc.guide.lessons.FlaskLesson.Stage.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

class FlaskLessonTest {
    @Test void drinkingFromTheBagAfterSelectingOneSlotIsNotATransfer() {
        var lesson = new FlaskLesson(true,3);
        lesson.observe(8,3,false);
        lesson.observe(-1,3,false);
        lesson.observe(8,3,false);
        assertEquals(MOVE,lesson.stage());
        lesson.observe(8,2,false);
        lesson.observe(2,2,true);
        assertEquals(RETRY,lesson.stage());
    }

    @Test void aSwapNeedsBothPaymentAndActualHealing() {
        var lesson = new FlaskLesson(true,3);
        lesson.observe(8,3,false);
        lesson.observe(1,3,false);
        assertEquals(USE,lesson.stage());
        lesson.observe(1,2,false);
        assertEquals(WAIT,lesson.stage());
        lesson.observe(-1,2,true);
        assertEquals(DONE,lesson.stage());
    }

    @Test void theBagLessonAllowsAnUnboundFlask() {
        var lesson = new FlaskLesson(false,3);
        lesson.observe(-1,3,true);
        assertEquals(USE,lesson.stage());
        lesson.observe(-1,2,true);
        assertEquals(DONE,lesson.stage());
    }
}
