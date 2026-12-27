package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ActionFacingTest {
    @ParameterizedTest
    @CsvSource({"101,10,0,4","101,10,1,4","57,61,0,8","66,17,0,2","8,48,1,8"})
    void inscriptionFromTheCorrectSideOnly(int map, int event, int page, int dir) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var list = StoryData.event(map, event).pages().get(page).list();
        assertTrue(StoryRunner.actionFacing(list, dir));
        assertFalse(StoryRunner.actionFacing(list, 10 - dir));
        for (var p : StoryData.event(101, 9).pages())
            assertTrue(StoryRunner.actionFacing(p.list(), PlayerRoute.dirOf(-90)));
    }

    @Test void keepRealElseAndUnconditionalTail() {
        var action = new StoryData.Cmd(101, 1, List.of());
        var list = new ArrayList<>(List.of(new StoryData.Cmd(111, 0, List.of(6, -1, 4)), action,
                new StoryData.Cmd(0, 1, List.of()), new StoryData.Cmd(411, 0, List.of()),
                new StoryData.Cmd(0, 1, List.of()), new StoryData.Cmd(412, 0, List.of()),
                new StoryData.Cmd(0, 0, List.of())));
        assertFalse(StoryRunner.actionFacing(list, 6));
        list.add(4, action);
        assertTrue(StoryRunner.actionFacing(list, 6));
        list.remove(4);
        list.add(6, new StoryData.Cmd(117, 0, List.of(11)));
        assertTrue(StoryRunner.actionFacing(list, 6));
    }
}
