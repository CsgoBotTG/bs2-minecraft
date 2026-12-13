package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.story.StoryData.Cmd;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class CompanionTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private final List<String> changes = new ArrayList<>();

    public StoryState state() { return state; }
    public void transfer(int map, int x, int y, int direction) { fail("unexpected transfer"); }
    public void message(String face, int index, int position, String text, List<String> choices, int cancel) {
        fail("unexpected prompt");
    }
    public void hero(String what, int value, int op) { changes.add(what + " " + value); }
    public void recover(int actor) { changes.add("recover " + actor); }
    public boolean actorCondition(int actor, int test, int value) { return actor == 3 && test == 0; }

    private void play(int map, int event, List<Cmd> commands) {
        var runner = new Interpreter(this, map, event, commands);
        for (int i = 0; i < 50 && runner.running(); i++) runner.tick();
        assertFalse(runner.running());
    }

    private boolean present(int actor) {
        state.setSw(51, false);
        play(51, 0, List.of(new Cmd(111, 0, List.of(4, actor, 0)), new Cmd(121, 1, List.of(51, 51, 0)),
                new Cmd(0, 1, List.of()), new Cmd(412, 0, List.of())));
        return state.sw(51);
    }

    @Test void temporaryMemberSurvivesReloadWithoutChangingTheHero() throws Exception {
        assertTrue(present(3));
        assertFalse(present(52));
        var add = new Cmd(129, 0, List.of(52, 0, 0));
        play(51, 0, List.of(add, add));
        var codec = StoryState.TYPE.codecFactory().create(null);
        state = codec.parse(NbtOps.INSTANCE, codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow()).getOrThrow();
        assertTrue(present(52));
        assertTrue(present(3));
        assertTrue(changes.isEmpty(), changes.toString());
        state.beginNewGame(true, () -> {});
        assertFalse(present(52));
    }

    @Test void restoredActorAndVisitorDoNotResetTheClass() {
        var add = new Cmd(129, 0, List.of(3, 0, 0));
        play(202, 10, List.of(new Cmd(129, 0, List.of(11, 0, 1)), add));
        play(29, 21, List.of(add));
        assertTrue(changes.isEmpty(), changes.toString());
        play(7, 4, List.of(add));
        assertEquals(List.of("party 3"), changes);
    }

    @Test void storyProtagonistCanDifferFromTheGuestAnsweringAfterDeath() {
        state.setVar(14, 2); // this guest has actor 3
        play(101, 0, List.of(new Cmd(313, 0, List.of(1, 14, 0, 12)), new Cmd(314, 0, List.of(0, 0))));
        assertEquals(List.of("state 0", "recover 0"), changes);
    }

    @Test void pairsSummonsAndNewCycleKeepTheOriginalHero() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var twins = StoryData.troop(178).pages();
        play(51, 0, twins.get(0).list().subList(20, 22));
        assertTrue(present(51));
        assertTrue(present(52));
        play(51, 0, twins.get(1).list().subList(2, 3));
        assertFalse(present(51));
        assertTrue(present(52));
        play(101, 11, StoryData.common(201).list().subList(92, 94));
        assertFalse(present(62));
        play(51, 0, StoryData.common(345).list().subList(12, 14));
        assertTrue(present(111));
        play(51, 0, StoryData.troop(620).pages().get(1).list().subList(22, 27));
        play(51, 0, StoryData.common(346).list().subList(50, 52));
        assertFalse(present(111));
        assertTrue(changes.isEmpty(), changes.toString());
    }
}
