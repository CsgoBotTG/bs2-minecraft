package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.data.RObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Original pages and common events. Walking, facing, equipment and the T183 win are simulated. */
class OxwardRouteTest implements Interpreter.Host {
    private record Landing(int map, int x, int y, int dir) {}
    private final List<Landing> transfers = new ArrayList<>();
    private final List<Integer> speakers = new ArrayList<>();
    private StoryState state = new StoryState();
    private int map = 153, facing = 8, battles;
    private boolean ring;

    @BeforeEach void game() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    @AfterEach void reset() { EventMotion.reset(); }

    @Override public StoryState state() { return state; }
    @Override public int currentMap() { return map; }
    @Override public void transfer(int dest, int x, int y, int dir) {
        transfers.add(new Landing(dest, x, y, dir));
        map = dest;
    }
    @Override public java.util.function.BooleanSupplier route(int target, RObject route, int on, int id) {
        if (target <= 0 || on != 153 || id != 20) return null;
        var actor = StoryData.event(on, target);
        return EventMotion.start(on, actor, state.page(on, actor), route);
    }

    @Override public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {
        if (map != 153) return;
        var speaker = SpeakerView.jackSpeaker(state, face);
        if (state.sw(90)) {
            assertNull(speaker); // CE12
            return;
        }
        assertNotNull(speaker);
        speakers.add(speaker.event());
        var actor = StoryData.event(map, speaker.event());
        var page = state.page(map, actor);
        var motion = EventMotion.of(map, actor, page);
        assertEquals(speaker.sheet(), motion.graphic == null ? page.characterName() : motion.graphic);
        assertEquals(speaker.index(), motion.graphic == null ? page.characterIndex() : motion.graphicIndex);
        assertArrayEquals(new int[] {14, speaker.event() == 37 ? 7 : 6}, EventMotion.cell(map, speaker.event()));
    }
    @Override public int gameData(int type, int a, int b, int on, int event) {
        return type == 5 && a == -1 && b == 2 ? facing : 0;
    }
    @Override public boolean actorCondition(int actor, int test, int value) {
        return actor == 2 && test == 5 && value == 141 && ring;
    }
    @Override public Interpreter.Battle battle(int troop, boolean escape, boolean lose, boolean boss, int on, int id) {
        assertEquals(183, troop);
        assertFalse(escape);
        assertTrue(lose);
        battles++;
        return () -> 0;
    }

    private void play(int on, int id, int trigger, int choice, Landing... expected) {
        assertEquals(on, map);
        var page = state.page(on, StoryData.event(on, id));
        assertEquals(trigger, page.trigger());
        transfers.clear();
        var scene = new Interpreter(this, on, id, page.list());
        for (int tick = 0; tick < 1800 && scene.running(); tick++) {
            scene.tick();
            if (scene.awaiting()) scene.answer(choice);
            if (on == 153 && id == 20) EventMotion.tick(on, state, List.of());
        }
        assertFalse(scene.running(), scene::where);
        assertEquals(List.of(expected), transfers, on + "/e" + id);
    }

    private void reload() {
        var codec = StoryState.TYPE.codecFactory().create(null);
        var saved = codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
        state = codec.parse(NbtOps.INSTANCE, saved).getOrThrow();
    }

    private void rewards(int count) {
        assertEquals(count == 1, state.sw(92));
        assertEquals(count, state.count('a', 116));
        assertEquals(count, state.count('i', 326));
        assertEquals(count, state.count('i', 332));
    }

    @Test void jackSpeaksAfterLandingAndFromHisRematchPositionAtBothSenLevels() {
        for (int sen : List.of(30, 31)) {
            for (boolean retry : List.of(false, true)) {
                EventMotion.reset();
                speakers.clear();
                state = new StoryState();
                state.setVar(38, sen);
                state.setSw(385, retry);
                state.setSw(386, retry);
                play(153, 20, 1, 1);
                if (retry) assertEquals(List.of(37, 37, 37), speakers);
                else assertEquals(sen == 30 ? List.of(35, 19, 19) : List.of(35, 35, 19, 19), speakers);
            }
        }
    }

    @Test void jackToChapelAndBack() {
        for (int id : List.of(2, 3, 4)) {
            var closed = state.page(9, StoryData.event(9, id));
            assertEquals(1, closed.priority());
            assertEquals(0, closed.trigger());
        }
        play(153, 20, 1, 0);
        assertEquals(1, battles);
        reload();
        assertTrue(state.sw(90));
        assertFalse(state.sw(7));
        for (int id : List.of(2, 3, 4)) {
            state.setSw(46, true);
            play(153, 9, 1, 0, new Landing(9, 19, 88, 8));
            assertFalse(state.sw(46)); // CE6
            play(9, id, 1, 0, new Landing(153, 14, 3, 2));
        }
        play(153, 9, 1, 0, new Landing(9, 19, 88, 8));
        state.add('a', 141, 1);
        state.setSw(390, true);
        play(9, 11, 1, 0);
        assertFalse(state.sw(390));
        ring = true;
        play(9, 11, 1, 0, new Landing(9, 19, 78, 8));
        assertTrue(state.sw(390));
        facing = 2;
        play(9, 13, 0, 0);
        facing = 8;
        for (int id : List.of(3, 4, 5)) {
            play(9, 13, 0, 0, new Landing(155, 40, 36, 8));
            play(155, 2, 0, 1);
            reload();
            rewards(id == 3 ? 0 : 1);
            play(155, 2, 0, 0);
            reload();
            rewards(1);
            play(155, id, 1, 0, new Landing(9, 18, 66, 0));
        }
        play(9, 4, 1, 0, new Landing(153, 14, 3, 2));
        assertTrue(state.sw(90));
        rewards(1);
    }
}
