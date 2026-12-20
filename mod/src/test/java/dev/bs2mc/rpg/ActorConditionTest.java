package dev.bs2mc.rpg;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.bs2mc.story.Interpreter;
import dev.bs2mc.story.StoryData;
import dev.bs2mc.story.StoryData.Cmd;
import dev.bs2mc.story.StoryState;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class ActorConditionTest implements Interpreter.Host {
    private final StoryState state = new StoryState();
    private final Hero.Data hero = new Hero.Data();
    private int prompt, choices, deaths;

    public StoryState state() { return state; }
    public void transfer(int map, int x, int y, int dir) { fail("Unexpected transfer"); }
    public void gameOver() { deaths++; }
    public void message(String face, int index, int pos, String text, List<String> options, int cancel) {
        prompt = cancel;
        choices = options.size();
    }

    public boolean actorCondition(int actor, int test, int value) {
        return Hero.actorCondition(hero, actor, test, value, id -> id == 12);
    }

    // A second player wearing these items must not qualify the initiator.
    public boolean wears(char kind, int id) { return true; }

    private boolean check(int actor, int test, Object value) {
        state.setSw(23, false);
        var in = new Interpreter(this, 0, 0, List.of(
                new Cmd(111, 0, List.of(4, actor, test, value)),
                new Cmd(121, 1, List.of(23, 23, 0)),
                new Cmd(412, 0, List.of())));
        in.tick();
        assertFalse(in.running());
        return state.sw(23);
    }

    @Test
    void nameIsSharedButGearAndStatesArePersonal() {
        hero.actor = 5;
        state.setName(1, "Алиса");
        assertTrue(check(1, 1, "Алиса"));
        assertFalse(check(1, 1, "алиса"));
        assertTrue(check(5, 0, 0));
        assertFalse(check(1, 0, 0));
        hero.equips[0] = 101;
        hero.equips[1] = 298;
        assertFalse(check(5, 4, 298));
        assertFalse(check(5, 5, 101));
        hero.equips[0] = 298;
        hero.equips[7] = 101;
        assertTrue(check(5, 4, 298));
        assertTrue(check(5, 5, 101));
        assertFalse(check(2, 5, 101));
        assertTrue(check(5, 6, 12));
        assertFalse(check(2, 6, 12));
        assertFalse(check(5, 6, 7));
        hero.learned.add(77);
        assertTrue(check(5, 3, 77));
        hero.forgotten.add(77);
        assertFalse(check(5, 3, 77));
    }

    private static void requireGame() {
        assumeTrue(Files.isRegularFile(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data", "Map007.rvdata2")));
    }

    @Test
    void prologueRetriesOrEndsBeforeOrdinaryConfirmation() {
        requireGame();
        assertTrue(check(17, 1, "Нод"));                  // database name until renamed by the story
        state.setName(17, "Тест");
        assertFalse(check(17, 1, "Нод"));
        var commands = StoryData.event(7, 1).pages().getFirst().list();
        for (String name : List.of("Алиса", "Нод", "Лиф", "Гримм", "Кэрролл", "Льюис")) {
            deaths = 0;
            var in = new Interpreter(this, 7, 1, commands.subList(7, 83));
            in.tick();
            assertEquals(Interpreter.NAME_INPUT, prompt);
            in.answerText(name);
            for (int i = 0; i < 5; i++) {
                in.tick();
                if (!in.running() || prompt == Interpreter.NAME_INPUT) break;
                assertEquals(0, choices, name);
                in.answer(0);
            }
            if (List.of("Гримм", "Кэрролл", "Льюис").contains(name)) {
                assertEquals(1, deaths, name);
                assertFalse(in.running());
                continue;
            }
            assertEquals(0, deaths);
            assertEquals(Interpreter.NAME_INPUT, prompt, name);
            in.answerText("Тест");
            in.tick();
            assertEquals(2, choices);
            in.answer(1);
            in.tick();
            assertEquals(Interpreter.NAME_INPUT, prompt);
            in.answerText("Тест");
            in.tick();
            in.answer(0);
            in.tick();
            assertFalse(in.running());
            assertEquals("Тест", state.name(1));
        }
    }

    @Test
    void edithRingIsCheckedAgainAtTheGateButJackRemembersIt() {
        requireGame();
        hero.actor = 10;
        state.add('a', 141, 1);
        state.setVar(38, 31);
        var gate = StoryData.common(196).list();
        new Interpreter(this, 9, 11, gate).tick();
        assertFalse(state.sw(390));
        assertEquals(2, jackOpening());
        assertFalse(state.sw(387));

        assertTrue(new Menus.Act(hero, 7, 141).exchange(state, hero, id -> hero.equips[7] = id));
        assertEquals(0, state.count('a', 141));
        state.setVar(38, 30);
        new Interpreter(this, 9, 11, gate).tick();
        assertTrue(state.sw(390));
        assertEquals(2, jackOpening());
        assertFalse(state.sw(387));
        state.setVar(38, 31);
        assertEquals(5, jackOpening());
        assertTrue(state.sw(387));
        assertEquals(2, jackOpening());

        assertTrue(new Menus.Act(hero, 7, 0).exchange(state, hero, id -> hero.equips[7] = id));
        new Interpreter(this, 9, 11, gate).tick();
        assertFalse(state.sw(390));
        assertTrue(state.sw(387));
        assertEquals(1, state.count('a', 141));
    }

    private int jackOpening() {
        var intro = StoryData.troop(183).pages().getFirst().list();
        var in = new Interpreter(this, 153, 20, intro).troop((code, cmd) -> {});
        int lines = 0;
        for (int i = 0; i < 10 && in.running(); i++) {
            in.tick();
            if (in.awaiting()) {
                lines++;
                in.answer(0);
            }
        }
        assertFalse(in.running());
        return lines;
    }

    @Test
    void ringAndSwordBranchesUseSelectedActorAndSen() {
        requireGame();
        hero.actor = 2;
        assertTrue(check(2, 2, 1));                       // the first statue gives actor 2, class 1
        assertFalse(check(2, 2, 2));
        hero.actor = 10;
        state.add('a', 101, 1);
        state.add('w', 298, 1);
        var ring = StoryData.common(77).list();
        var sword = StoryData.troop(174).pages().getFirst().list();
        for (boolean equipped : List.of(false, true, false)) {
            hero.equips[0] = equipped ? 298 : 0;
            hero.equips[4] = equipped ? 101 : 0;
            new Interpreter(this, 1, 50, ring).tick();
            assertEquals(equipped, state.sw(23));
            for (boolean low : List.of(true, false)) {
                state.setSw(15, low);
                state.setSw(576, false);
                var in = new Interpreter(this, 0, 0, sword).troop((code, cmd) -> {});
                in.tick();
                assertEquals(equipped && !low, in.awaiting());
                if (in.awaiting()) { in.answer(0); in.tick(); }
                assertFalse(in.running());
                assertEquals(equipped && !low, state.sw(576));
            }
        }
    }
}
