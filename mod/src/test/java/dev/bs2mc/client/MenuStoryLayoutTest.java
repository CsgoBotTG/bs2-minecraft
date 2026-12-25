package dev.bs2mc.client;

import dev.bs2mc.story.Interpreter;
import dev.bs2mc.story.StoryData.Cmd;
import dev.bs2mc.story.StoryState;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MenuStoryLayoutTest {
    @Test void thePortraitDoesNotPushAnswersBelowShortText() {
        var layout = new StoryLayout(10, 28, 4, 9, new int[] {1, 1}, 0, 200);
        assertEquals(40, layout.visible);
        assertEquals(-1, layout.choiceAt(11, 0));
        assertEquals(0, layout.choiceAt(12, 0));
        assertEquals(0, layout.choiceAt(24, 0));
        assertEquals(1, layout.choiceAt(25, 0));
        assertEquals(-1, layout.choiceAt(38, 0));
        assertEquals(28, new StoryLayout(10, 28, 4, 9, new int[0], 0, 200).visible);
        assertEquals(27, new StoryLayout(10, 0, 4, 9, new int[0], 13, 200).visible);
    }

    @Test void wrappedAnswersShareTheHighlightHitAreaAfterScrolling() {
        var layout = new StoryLayout(180, 32, 4, 9, new int[] {3, 0, 2}, 0, 150);
        assertEquals(253, layout.height);
        assertEquals(-1, layout.choiceAt(182, 0));
        int scroll = layout.reveal(2, 0);
        assertEquals(103, scroll);
        assertEquals(-1, layout.choiceAt(78, scroll));
        assertEquals(0, layout.choiceAt(79, scroll));
        assertEquals(0, layout.choiceAt(111, scroll));
        assertEquals(1, layout.choiceAt(112, scroll));
        assertEquals(2, layout.choiceAt(125, scroll));
        assertEquals(-1, layout.choiceAt(150, scroll));
        assertEquals(0, layout.clamp(-90));
        assertEquals(scroll, layout.clamp(500));
    }

    @Test void keyboardCanReturnToTheFirstChoiceAndReadAnOversizedOne() {
        var layout = new StoryLayout(0, 0, 4, 9, new int[] {1, 40, 1}, 0, 160);
        assertEquals(0, layout.reveal(0, layout.height));
        assertEquals(11, layout.reveal(1, 0));
        assertEquals(1, layout.choiceAt(153, 11));
        assertEquals(2, layout.choiceAt(148, layout.reveal(2, 11)));
    }

    @Test void aWrappedChoiceAfterAHiddenBranchReachesTheSameStoryCommand() {
        var story = new StoryState();
        var script = new Interpreter(new Interpreter.Host() {
            public StoryState state() { return story; }
            public void transfer(int mapId, int x, int y, int dir) { fail(); }
            public void message(String face, int index, int position, String text, List<String> choices, int cancel) {
                assertEquals(List.of("First", "Last"), choices);
                assertEquals(2, cancel);
            }
        }, 1, 1, List.of(
                new Cmd(102, 0, List.of(List.of("First", "Hidden if(s[11])", "Last"), 3)),
                new Cmd(402, 0, List.of(0)), new Cmd(121, 1, List.of(1, 1, 0)),
                new Cmd(402, 0, List.of(1)), new Cmd(121, 1, List.of(2, 2, 0)),
                new Cmd(402, 0, List.of(2)), new Cmd(121, 1, List.of(3, 3, 0)),
                new Cmd(404, 0, List.of()), new Cmd(0, 0, List.of())));
        script.tick();
        assertTrue(script.awaiting());
        var layout = new StoryLayout(0, 0, 4, 9, new int[] {2, 2}, 0, 180);
        script.answer(layout.choiceAt(36, 0));
        script.tick();
        assertFalse(story.sw(1));
        assertFalse(story.sw(2));
        assertTrue(story.sw(3));
    }
}
