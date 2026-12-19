package dev.bs2mc.client;

import dev.bs2mc.net.StoryPayload;
import dev.bs2mc.story.Interpreter;
import dev.bs2mc.story.StoryData;
import dev.bs2mc.story.StoryState;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StoryCardTest implements Interpreter.Host {
    private final StoryState state = new StoryState();
    private final List<StoryPayload> messages = new ArrayList<>();

    public StoryState state() { return state; }
    public void transfer(int map, int x, int y, int dir) {}
    public void message(String face, int index, int pos, String text, List<String> options, int cancel) {
        messages.add(new StoryPayload(face, index, pos, text, options, cancel, true, false, false, 1));
    }

    private void run(List<StoryData.Cmd> commands) {
        var runner = new Interpreter(this, 99, 2, commands);
        for (int tick = 0; tick < 500 && runner.running(); tick++) {
            runner.tick();
            if (runner.awaiting()) runner.answer(0);
        }
        assertFalse(runner.running());
    }

    @Test void onlyTheOriginalBattleAndPrologueMessagesPlayAutomatically() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        for (int id : new int[]{12, 51, 52}) run(StoryData.common(id).list());
        run(StoryData.event(99, 2).pages().getFirst().list());
        assertEquals(List.of(StoryCard.VICTORY, StoryCard.VICTORY, StoryCard.VICTORY,
                StoryCard.VERSE, StoryCard.COUPLET, StoryCard.TITLE), messages.stream().map(StoryCard::of).toList());
        for (var msg : messages) {
            var card = StoryCard.of(msg);
            assertFalse(StoryCard.advance(msg, card.ticks - 1, card.timeout(msg), false));
            assertTrue(StoryCard.advance(msg, card.ticks, card.timeout(msg), false));
            assertTrue(StoryCard.advance(msg, 1, 0, true));
            assertFalse(StoryCard.advance(msg.forReader(false, 2), card.ticks, card.timeout(msg), true));
        }
        String text = messages.getFirst().text();
        messages.clear();
        message("", 0, 1, text + "!", List.of(), 0);
        message("", 0, 2, text, List.of(), 0);
        message("Alice", 0, 1, text, List.of(), 0);
        message("", 0, 1, text, List.of("A"), 0);
        for (var msg : messages) assertEquals(StoryCard.NONE, StoryCard.of(msg));
    }

    @Test void sporeWarningOnTurnZeroIncludesTheFullWaitAndReleasesWithoutInput() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        run(StoryData.troop(184).pages().getFirst().list());
        assertEquals(1, messages.size());
        var warning = messages.getFirst();
        assertTrue(warning.text().endsWith("\\|\\^"));
        int timeout = StoryCard.of(warning).timeout(warning);
        assertEquals(31, timeout); // 31 letters and spaces + 60 wait frames
        assertFalse(StoryCard.advance(warning, 30, timeout, false));
        assertTrue(StoryCard.advance(warning, 31, timeout, false));
        assertFalse(StoryCard.advance(warning.forReader(false, 2), 31, timeout, false));
    }

    @Test void escapesWaitsAndChoicesAreDistinct() {
        message("", 0, 2, "\\\\^", List.of(), 0);
        message("", 0, 2, "\\!\\^", List.of(), 0);
        message("", 0, 2, "\\^", List.of("A"), 0);
        message("", 0, 2, "\\C[6]abc\\.\\^", List.of(), 0);
        message("", 0, 2, "\\>abcdef\\<\\^", List.of(), 0);
        assertEquals(List.of(0, 0, 0, 6, 1), messages.stream().map(StoryCard.NONE::timeout).toList());
    }

    @Test void heldControlStopsAtChoicesAndInputs() {
        message("Alice", 0, 2, "Hello", List.of(), 0);
        var line = messages.getFirst();
        assertFalse(StoryCard.advance(line, 1000, 0, false));
        assertTrue(StoryCard.advance(line, 1, 0, true));
        assertFalse(StoryCard.advance(line.forReader(false, 3), 1, 0, true));
        messages.clear();
        message("", 0, 2, "", List.of("A", "B"), 0);
        message("", 0, 2, "", List.of("8", "name"), Interpreter.NAME_INPUT);
        message("", 0, 2, "", List.of("1", "99", "2"), Interpreter.NUMBER_INPUT);
        messages.add(StoryPayload.closed());
        for (var msg : messages) assertFalse(StoryCard.advance(msg, 1000, 1, true));
    }
}
