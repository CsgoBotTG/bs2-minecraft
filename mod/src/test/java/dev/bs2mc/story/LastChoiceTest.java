package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.data.RObject;
import net.minecraft.nbt.NbtOps;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Simulates movement and the two independent equipment predicates, without granting R152. */
class LastChoiceTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private int map = 390, direction = 2, losses;
    private boolean choosing, actorWears, partyWears;
    private List<Integer> landing;
    private int x, y, jumps, resumes;
    private int[] tone, fade;

    public void screen(String op, int[] args, String name) {
        if (op.equals("tone")) tone = args;
        if (op.equals("fade")) fade = args;
    }

    private void reload() {
        var codec = StoryState.TYPE.codecFactory().create(null);
        var data = codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
        state = codec.parse(NbtOps.INSTANCE, data).getOrThrow();
    }

    @AfterEach void clear() { EventMotion.reset(); }

    public BooleanSupplier route(int target, RObject route, int on, int eventId) {
        if (target != -1 || on != 389) return null;
        for (Object step : route.list("list")) {
            if (!(step instanceof RObject c) || c.i("code") != 14) continue;
            x += ((Number) c.list("parameters").get(0)).intValue();
            y += ((Number) c.list("parameters").get(1)).intValue();
            jumps++;
        }
        return () -> true;
    }

    private void crossPlatforms() {
        x = landing.get(1);
        y = landing.get(2);
        var passage = StoryData.passage(389);
        for (int id = 17; id <= 34; id++) {
            var barrier = StoryData.event(389, id);
            assertEquals(EventMotion.Contact.BUMP, EventMotion.contact(389, barrier, state.page(389, barrier)));
            while (x > barrier.x() + 1) {
                assertTrue(passage.passable(x, y, 4) && passage.passable(x - 1, y, 6));
                x--;
            }
            assertEquals(List.of(barrier.x() + 1, barrier.y()), List.of(x, y));
            if (id < 34) play(id);
        }
        assertEquals(18, jumps); // e24 has two successive jumps
    }

    @BeforeEach void requireData() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    public StoryState state() { return state; }
    public int currentMap() { return map; }
    public int gameData(int type, int who, int what, int on, int id) {
        return type == 5 && who == -1 && what == 2 ? direction : 0;
    }
    public void transfer(int dest, int x, int y, int dir) {
        landing = List.of(dest, x, y, dir);
        map = dest;
        if (dir != 0) direction = dir;
    }
    public void message(String face, int index, int pos, String text, List<String> options, int cancel) {
        choosing = !options.isEmpty();
    }
    public Interpreter.Battle battle(int troop, boolean escape, boolean lose, boolean boss, int on, int id) {
        throw new AssertionError("unexpected battle " + troop);
    }
    public boolean actorCondition(int actor, int test, int value) {
        if (actor == 1 && test == 5 && value == 152) return actorWears;
        return Interpreter.Host.super.actorCondition(actor, test, value);
    }
    public boolean wears(char kind, int id) { return partyWears && kind == 'a' && id == 152; }
    public void gameOver() { losses++; }

    private Interpreter play(int id, int... answers) {
        var page = state.page(map, StoryData.event(map, id));
        var in = new Interpreter(this, map, id, page.list());
        state.beginPrologue(in, StoryData.event(map, id).pages().indexOf(page));
        boolean restored = false;
        int next = 0;
        for (int i = 0; in.running() && i < 7000; i++) {
            in.tick();
            state.checkpointPrologue(in);
            if (!restored && in.awaiting() && choosing && (map == 389 && id == 34 || map == 391 && id == 2)) {
                reload();
                assertNotNull(state.prologue());
                in = state.prologue().resume(this);
                assertNotNull(in);
                restored = true;
                resumes++;
                continue;
            }
            if (in.awaiting()) {
                if (choosing) assertTrue(next < answers.length, in::where);
                in.answer(choosing ? answers[next++] : 0);
            }
        }
        assertFalse(in.running(), in::where);
        assertEquals(answers.length, next);
        return in;
    }

    @ParameterizedTest @CsvSource({"0,0,false,false", "1,1,true,false", "0,2,true,true", "1,0,false,true"})
    void leavingTheLastRoom(int first, int second, boolean actor, boolean party) {
        actorWears = actor;
        partyWears = party;
        play(6, first);
        assertEquals(List.of(389, 59, 8, 4), landing);
        crossPlatforms();
        direction = 6;
        play(34);
        assertFalse(state.sw(785));
        direction = 4;
        var end = play(34, second);
        assertEquals(List.of(3, 5, 19), List.of(x, y, jumps));
        assertTrue(state.sw(785));
        assertEquals(actor, state.sw(26));
        assertEquals(0, state.count('a', 152));
        if (party) {
            assertEquals(List.of(391, 8, 6, 0), landing);
            end = play(2, first);
            assertTrue(state.sw(792));
        } else {
            assertEquals(389, map);
        }
        assertEquals(party ? 2 : 1, resumes);
        assertEquals(0, losses);
        assertArrayEquals(new int[] {0, 0, 0, 0, 10}, tone);
        assertArrayEquals(new int[] {255, 10}, fade);
        reload();
        assertNull(state.prologue());
        var terminal = StoryData.event(map, party ? 2 : 34);
        state.visitMap(0); // empty server
        state.visitMap(map);
        state.setVar(38, 45);
        assertNull(state.page(map, terminal));
        state.visitMap(390);
        assertNotNull(state.page(map, terminal));
        assertFalse(end.skippedKinds().containsKey("cmd 354"), end.skippedKinds()::toString);
    }

    @Test void surrenderEndsInGameOver() {
        map = 387;
        play(2);
        assertEquals(1, losses);
        assertFalse(state.sw(1050));
    }
}
