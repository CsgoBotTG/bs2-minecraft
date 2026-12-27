package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.data.RObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Checks access to the offer. Stops at the unanswered dialogue before the item command. */
class PrickettRouteTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private int map = 169, balance = 11000;
    private List<Integer> landing;
    private boolean choice;

    public StoryState state() { return state; }
    public int currentMap() { return map; }
    public int gold() { return balance; }
    public void addGold(int delta) { balance += delta; }
    public int gameData(int type, int a, int b, int on, int event) {
        return type == 5 && a == -1 && b == 2 ? 8 : 0;
    }
    public void transfer(int dest, int x, int y, int dir) {
        EventMotion.forget(map);
        map = dest;
        landing = List.of(dest, x, y, dir);
    }
    public void message(String face, int index, int pos, String text, List<String> options, int cancel) {
        choice = !options.isEmpty();
    }
    public Interpreter.Battle battle(int troop, boolean escape, boolean lose, boolean boss, int on, int event) {
        throw new AssertionError("unexpected troop " + troop);
    }
    public BooleanSupplier route(int target, RObject route, int on, int id) {
        if (target < 0) return null;
        var e = StoryData.event(on, target == 0 ? id : target);
        return EventMotion.start(on, e, state.page(on, e), route);
    }
    @AfterEach void clear() { EventMotion.reset(); }

    private void play(int id, int... answers) {
        var page = state.page(map, StoryData.event(map, id));
        var scene = new Interpreter(this, map, id, page.list());
        int next = 0;
        for (int tick = 0; tick < 1000 && scene.running(); tick++) {
            EventMotion.tick(map, state, map == 57 ? List.of(new int[] {14, 54}) : List.of());
            scene.tick();
            if (scene.awaiting()) {
                if (choice) assertTrue(next < answers.length, scene::where);
                scene.answer(choice ? answers[next++] : 0);
            }
        }
        assertFalse(scene.running(), scene::where);
        assertEquals(answers.length, next);
    }

    @ParameterizedTest @ValueSource(ints = {20, 21})
    void finishingTheDateOpensTheOfferAfterReturningThroughTheMirror(int exit) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        play(10);
        assertTrue(state.sw(466));
        play(61);
        assertEquals(List.of(169, 8, 11, 2), landing);
        var queen = StoryData.event(169, 8);
        play(8, 0);
        play(8, 0);
        assertSame(queen.pages().get(2), state.page(map, queen));
        play(8); // #54–73 is a one-time conversation before the covenant menu
        assertTrue(state.sw(451));
        play(8, 0);
        assertTrue(state.sw(634));
        for (int rank = 1; rank <= 3; rank++) {
            play(8, 0, 0, 0);
            assertEquals(rank, state.var(113));
        }
        assertEquals(0, balance);
        play(8, 0);
        assertTrue(state.sw(636));
        assertFalse(state.sw(637));
        play(8, 0, 0);
        assertEquals(List.of(57, 14, 54, 2), landing);
        assertTrue(state.sw(637));
        assertFalse(state.sw(638));
        var date = StoryData.event(57, 100);
        assertEquals(3, state.page(map, date).trigger());
        play(100, 0);
        assertTrue(state.sw(638) && state.sw(639));
        assertSame(date.pages().getLast(), state.page(map, date));
        play(exit, 0);
        assertFalse(state.sw(637) || state.sw(639));
        assertTrue(state.sw(638));
        var codec = StoryState.TYPE.codecFactory().create(null);
        state = codec.parse(NbtOps.INSTANCE, codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow()).getOrThrow();
        EventMotion.reset();
        play(61);
        assertEquals(List.of(169, 8, 11, 2), landing);
        var active = state.page(map, queen);
        assertSame(queen.pages().get(2), active);
        var offer = new Interpreter(this, map, 8, active.list());
        offer.tick();
        assertTrue(offer.awaiting(), offer::where);
        assertEquals(39, offer.cursors().getFirst().index());
        var item = active.list().get(43);
        assertEquals(List.of(128, 152, 0, 1), List.of(item.code(), item.i(0), item.i(1), item.i(3)));
        assertEquals(0, state.count('a', 152));
    }
}
