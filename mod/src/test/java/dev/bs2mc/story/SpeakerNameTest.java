package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SpeakerNameTest {
    private final StoryState state = new StoryState();

    @BeforeEach void gameData() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    private String label(int map, int event, int page, int at) {
        return StoryData.speaker(state, StoryData.event(map, event).pages().get(page).list(), at);
    }

    @Test void portraitsResolveTheCurrentNameAndKeepUnlabelledLinesAnonymous() {
        assertEquals("Ведьма Дороти", label(21, 6, 0, 3));
        assertEquals("Чеширская Кошечка", label(2, 47, 0, 3));
        assertEquals("Шалтай-Болтай", label(146, 5, 4, 0));
        state.setName(63, "Второе имя");
        assertEquals("Второе имя", label(146, 5, 4, 19));
        assertEquals("", label(146, 5, 4, 22));
        assertEquals("", label(57, 65, 0, 0));
    }

    @Test void commentsUseLocalizedAliasesAndStayOnOneMessageAfterReopening() {
        assertEquals("Неучтённая блоха", label(8, 3, 0, 1));
        assertEquals("Пациент-скиталец", label(310, 14, 0, 2));
        var troop = StoryData.troop(197).pages().getFirst().list();
        var masked = StoryData.speaker(state, troop, 4);
        assertTrue(masked.startsWith("g╢R"), masked);
        assertEquals(masked, StoryData.speaker(state, troop, 4));
        assertEquals("Герцогиня Маргарет Тирольская", StoryData.speaker(state, troop, 16));
        var face = new StoryData.Cmd(101, 0, List.of("doro", 0));
        for (String text : List.of("NW名前指定 ", "ネームウィンドウ off")) {
            var commands = List.of(new StoryData.Cmd(108, 0, List.of(text)), face);
            assertEquals("", StoryData.speaker(state, commands, 1));
        }
        var commands = List.of(new StoryData.Cmd(108, 0, List.of("NW名前指定 トゥイードル・ダム")), face, face);
        assertEquals("Твидлдам", StoryData.speaker(state, commands, 1));
        assertEquals("Ведьма Дороти", StoryData.speaker(state, commands, 2));
    }
}
