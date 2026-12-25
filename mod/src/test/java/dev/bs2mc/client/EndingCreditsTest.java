package dev.bs2mc.client;

import dev.bs2mc.net.StoryPayload;
import dev.bs2mc.story.Interpreter;
import dev.bs2mc.story.StoryData;
import dev.bs2mc.story.StoryState;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EndingCreditsTest implements Interpreter.Host {
    private final StoryState state = new StoryState();
    private StoryPayload message;

    public StoryState state() { return state; }
    public void transfer(int map, int x, int y, int dir) { fail(); }
    public void message(String face, int index, int position, String text, List<String> options, int cancel) {
        message = new StoryPayload(face, index, position, text, options, cancel, true, false, false, 1);
    }

    private Interpreter startCredits() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var in = new Interpreter(this, 121, 1, StoryData.common(212).list());
        in.tick();
        assertTrue(in.awaiting());
        assertEquals(242, message.text().lines().count());
        return in;
    }

    @Test void allRowsIncludingBlankLinesScrollBeforeTheEventReceivesItsReply() {
        var in = startCredits();
        assertEquals(StoryCard.NONE, StoryCard.of(message));
        var credits = EndingCredits.from(message);
        assertNotNull(credits);
        // (480 + 242 * 24 + 1) pixels at 1.5 pixels/tick.
        for (int i = 1; i < 4193; i++) assertFalse(credits.tick(false, false));
        assertTrue(credits.tick(false, false));
        in.answer(0);
        in.tick();
        assertFalse(in.running());
    }

    @Test void heldConfirmDoublesTheSpeedAndControlAdvances25PixelsPerVxFrame() {
        startCredits();
        var confirm = EndingCredits.from(message);
        var control = EndingCredits.from(message);
        for (int i = 1; i < 2097; i++) assertFalse(confirm.tick(true, false));
        assertTrue(confirm.tick(true, false));
        for (int i = 1; i < 84; i++) assertFalse(control.tick(true, true));
        assertTrue(control.tick(true, true));
    }

    @Test void onlyTheCompleteRollUsesTheFullScreen() {
        startCredits();
        assertNotNull(EndingCredits.from(message.forReader(false, 2)));
        String text = message.text();
        message("", 0, 1, text, List.of("A"), 0);
        assertNull(EndingCredits.from(message));
        message("", 0, 1, text + "!", List.of(), 0);
        assertNull(EndingCredits.from(message));
        // A different 105 command, the order list on 80/e19, still has its own presentation.
        var order = new Interpreter(this, 80, 19, StoryData.event(80, 19).pages().getFirst().list());
        order.tick();
        assertTrue(order.awaiting());
        assertNull(EndingCredits.from(message));
    }

    @Test void everyEndingWaitsForItsOwnerAndOnlyOnTheEndingMap() {
        startCredits();
        var list = StoryData.event(121, 1).pages().getFirst().list();
        int endings = 0;
        for (int i = 80; i < list.size(); i++) {
            var cmd = list.get(i);
            if (cmd.code() != 101) continue;
            message(cmd.s(0), cmd.i(1), cmd.i(3), list.get(i + 1).s(0), List.of(), 0);
            assertEquals(StoryCard.ENDING, StoryCard.of(message, 121));
            assertEquals(StoryCard.NONE, StoryCard.of(message, 101));
            assertFalse(StoryCard.advance(message, 600, StoryCard.ENDING.timeout(message), false));
            var reader = message.forReader(false, 2);
            assertEquals(StoryCard.ENDING, StoryCard.of(reader, 121));
            assertFalse(StoryCard.advance(reader, 600, 0, true));
            endings++;
        }
        assertEquals(14, endings);
        message("", 0, 2, "Unrelated", List.of(), 0);
        assertEquals(StoryCard.NONE, StoryCard.of(message, 121));
    }

    @Test void viewportAndWideRowsKeepTheirAspectRatio() {
        assertEquals(1F, EndingCredits.scale(640, 480));
        assertEquals(2.25F, EndingCredits.scale(1920, 1080));
        assertEquals(0.5F, EndingCredits.scale(320, 480));
        assertEquals(23F / 9, EndingCredits.lineScale(50, 9));
        assertEquals(608F, 800 * EndingCredits.lineScale(800, 9), 0.001F);
    }
}
