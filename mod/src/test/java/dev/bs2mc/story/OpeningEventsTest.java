package dev.bs2mc.story;

import static dev.bs2mc.story.EventMotion.Contact.*;
import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.data.RObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class OpeningEventsTest {
    @AfterEach
    void clear() {
        EventMotion.reset();
    }

    @Test
    void openingABarrierDoesNotDisableFloorTriggersOrAuthoredPassages() {
        var door = page(1, false);
        var event = new StoryData.Event(1, "", 0, 0, List.of(door));
        assertEquals(BUMP, EventMotion.contact(1, event, door));
        EventMotion.of(1, event, door).through = true;
        assertEquals(NONE, EventMotion.contact(1, event, door));
        assertEquals(STEP, EventMotion.contact(1, event, page(0, true)));
        assertEquals(STEP, EventMotion.contact(1, event, page(1, true)));
        EventMotion.forget(1);
        assertEquals(BUMP, EventMotion.contact(1, event, door));
    }

    private static StoryData.Page page(int layer, boolean through) {
        return new StoryData.Page(null, "", 0, 2, 0, 0, 1, layer, through, false, 3, 0, 3, null, List.of());
    }

    @Test
    void mistRefusalAcceptanceAndBossRetry() {
        var scene = new Scene();
        var door = StoryData.event(1, 6);
        assertEquals(BUMP, EventMotion.contact(1, door, scene.state.page(1, door)));
        var fog = StoryData.event(52, 22);
        var boss = StoryData.event(52, 23);
        scene.play(52, 22, 1);
        assertEquals(BUMP, EventMotion.contact(52, fog, scene.state.page(52, fog)));
        scene.play(52, 22, 0);
        assertEquals(NONE, EventMotion.contact(52, fog, scene.state.page(52, fog)));
        assertEquals(STEP, EventMotion.contact(52, boss, scene.state.page(52, boss)));
        assertEquals(0, scene.battles);
        scene.result = 2;
        scene.play(52, 23, 0);
        assertEquals(1, scene.battles);
        assertTrue(scene.state.sw(57));
        assertTrue(scene.state.self(52, 23, "A"));
        assertEquals(101, scene.transferred);
        EventMotion.forget(52);
        assertEquals(BUMP, EventMotion.contact(52, fog, scene.state.page(52, fog)));
        assertSame(boss.pages().get(1), scene.state.page(52, boss));
        scene.play(52, 22, 0);
        scene.result = 0;
        scene.play(52, 23, 0);
        assertEquals(2, scene.battles);
        assertTrue(scene.state.sw(56));
        assertEquals(1, scene.state.var(11));
        assertEquals(NONE, EventMotion.contact(52, fog, scene.state.page(52, fog)));
        assertEquals(NONE, EventMotion.contact(52, boss, scene.state.page(52, boss)));
    }

    @Test
    void examineCheshireOnTheLutwidgeFacade() {
        assertEquals(46, StoryRunner.examineDrawing(2, 47));
        assertEquals(59, StoryRunner.examineDrawing(51, 95));
        assertEquals(47, StoryRunner.examineDrawing(51, 47));
        assertEquals(95, StoryRunner.examineDrawing(2, 95));
        Vec3 base = new Vec3(51, 4, 110.05); // Map002_events.json, e46
        Vec3 eye = new Vec3(51, 1.62 * 1.6, 113); // scaled player, street cell (25,56)
        Vec3 look = base.add(0, 2.5, 0).subtract(eye).normalize();
        assertTrue(StoryRunner.lutwidgeCatHit(eye, look, base, 1.25F) > 3.6);
        assertEquals(-1, StoryRunner.lutwidgeCatHit(eye, new Vec3(0, 0, -1), base, 1.25F));
        assertEquals(-1, StoryRunner.lutwidgeCatHit(eye.add(2, 0, 0), look, base, 1.25F));
        Vec3 side = eye.add(2, 0, -2);
        assertTrue(StoryRunner.lutwidgeCatHit(side, base.add(0, 1.6, 0).subtract(side).normalize(), base, 1.25F) > 0);
        for (double y : new double[]{0.4, 2.8})
            assertEquals(-1, StoryRunner.lutwidgeCatHit(eye, base.add(0, y, 0).subtract(eye).normalize(), base, 1.25F));
        Vec3 behind = eye.add(0, 0, -4);
        assertEquals(-1, StoryRunner.lutwidgeCatHit(behind, base.add(0, 2, 0).subtract(behind).normalize(), base, 1.25F));
        Vec3 far = eye.add(0, 0, 2);
        assertEquals(-1, StoryRunner.lutwidgeCatHit(far, base.add(0, 1.6, 0).subtract(far).normalize(), base, 1.25F));
    }

    @Test
    void lutwidgeCheshireKeepsTheOriginalConversationPages() {
        var scene = new Scene();
        var drawing = StoryData.event(2, StoryRunner.examineDrawing(2, 47));
        var talk = StoryData.event(2, 47);
        assertNull(scene.state.page(2, talk));
        scene.state.setSw(107, true);
        assertSame(drawing.pages().get(0), scene.state.page(2, drawing));
        assertSame(talk.pages().get(0), scene.state.page(2, talk));
        scene.play(2, 47, 0);
        assertFalse(scene.state.sw(7));
        scene.state.setVar(38, 30);
        assertSame(talk.pages().get(1), scene.state.page(2, talk));
        scene.state.setSw(59, true);
        assertSame(drawing.pages().get(1), scene.state.page(2, drawing));
        assertSame(talk.pages().get(2), scene.state.page(2, talk));
        scene.state.setVar(38, 0);
        assertSame(drawing.pages().get(2), scene.state.page(2, drawing));
        assertSame(talk.pages().get(3), scene.state.page(2, talk));
    }

    @Test
    void cheshireReturnsWithOneSixWayGift() {
        var scene = new Scene();
        scene.play(51, 93, 0);
        scene.play(51, 95, 0);
        assertTrue(scene.state.sw(108));
        assertEquals(List.of(200, 150, 100, 50, 0), scene.fade);
        scene.play(51, 96, 0);
        assertTrue(scene.state.sw(109));
        assertEquals(255, scene.fade.getLast());
        scene.play(51, 95, 5);
        assertEquals(List.of(3, 6), scene.menus);
        assertEquals(1, scene.state.count('i', 49));
        assertTrue(scene.state.self(51, 95, "A"));
        scene.play(51, 95, 2);
        assertEquals(List.of(3, 6, 3), scene.menus);
        assertEquals(1, scene.state.count('i', 49));
    }

    @Test
    void cheshireOffersAllSixGiftsOnceOnTheSouthernRoute() {
        int[] ids = {79, 47, 18, 23, 20, 49};
        for (int pick = 0; pick < ids.length; pick++) {
            EventMotion.forget(51);
            var scene = new Scene();
            scene.state.setVar(38, 101);
            scene.play(51, 94, 0);
            scene.play(51, 95, 0);
            scene.play(51, 97, 0);
            assertTrue(scene.state.sw(107) && scene.state.sw(108) && scene.state.sw(109));
            assertFalse(scene.state.self(51, 95, "A"));
            for (int i = 0; i < ids.length; i++)
                assertEquals(0, scene.state.count(i == 0 ? 'a' : 'i', ids[i]));
            scene.play(51, 95, pick);
            assertTrue(scene.state.self(51, 95, "A"));
            scene.play(51, 95, 2);
            assertEquals(List.of(3, 6, 3), scene.menus);
            assertFalse(scene.state.sw(7));
            for (int i = 0; i < ids.length; i++)
                assertEquals(i == pick ? 1 : 0, scene.state.count(i == 0 ? 'a' : 'i', ids[i]),
                        "pick " + pick + ", gift " + i);
        }
    }

    @Test void waitingForTheSoldierNeverHidesTheDoorAsAnEnemy() {
        var scene = new Scene();
        EventMotion.forget(1);
        var door = StoryData.event(1, 6);
        scene.state.setSelf(1, 6, "B", true);
        var page = scene.state.page(1, door);
        assertSame(door.pages().get(2), page);
        var event = new Interpreter(scene, 1, 6, page.list());
        int visible = 0;
        for (int i = 0; i < 150 && event.running(); i++) {
            event.tick();
            if (event.awaiting()) event.answer(0);
            EventMotion.tick(1, scene.state, List.of());
            int[] soldier = EventMotion.cell(1, 8);
            if (soldier != null && soldier[1] > 45 && !scene.state.sw(27)) {
                assertFalse(event.fighting(), "map events would hide 1/e6 during 205");
                assertEquals("!Door3", scene.state.page(1, door).characterName());
                visible++;
            }
        }
        assertTrue(visible > 10);
        assertTrue(scene.state.sw(27));
        assertFalse(event.running());
    }

    /** Real pages and forced event routes. Stand in for the player's movement and the fight result. */
    private static final class Scene implements Interpreter.Host {
        final StoryState state;
        final List<Integer> menus = new ArrayList<>(), fade = new ArrayList<>();
        int result, battles, transferred;

        Scene() {
            Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
            state = new StoryState();
            state.setVar(38, 100);
        }

        @Override public StoryState state() { return state; }

        @Override public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {
            if (!choices.isEmpty()) menus.add(choices.size());
        }

        @Override public void transfer(int map, int x, int y, int dir) { transferred = map; }

        @Override public BooleanSupplier route(int target, RObject route, int map, int id) {
            if (target < 0) return null;
            var event = StoryData.event(map, target == 0 ? id : target);
            return EventMotion.start(map, event, state.page(map, event), route);
        }

        @Override public Interpreter.Battle battle(int troop, boolean escape, boolean lose, boolean boss, int map, int id) {
            assertEquals(174, troop);
            assertTrue(lose);
            assertArrayEquals(new int[] {18, 24}, EventMotion.cell(52, 17));
            battles++;
            return () -> result;
        }

        void play(int map, int id, int answer) {
            var event = StoryData.event(map, id);
            var runner = new Interpreter(this, map, id, state.page(map, event).list());
            int jumps = 0;
            boolean airborne = false;
            for (int t = 0; t < 1000 && runner.running(); t++) {
                runner.tick();
                if (runner.awaiting()) runner.answer(answer);
                EventMotion.tick(map, state, List.of());
                if (map == 51 && EventMotion.cell(51, 59) != null) {
                    var cat = StoryData.event(51, 59);
                    int alpha = EventMotion.of(51, cat, state.page(51, cat)).opacity;
                    if (fade.isEmpty() || fade.getLast() != alpha) fade.add(alpha);
                }
                if (map == 52 && id == 23) {
                    var rabbit = StoryData.event(52, 17);
                    double height = EventMotion.of(52, rabbit, state.page(52, rabbit)).jumpHeight();
                    if (!airborne && height > 0) jumps++;
                    airborne = height > 0;
                }
            }
            assertFalse(runner.running(), runner::where);
            if (map == 52 && id == 23) assertEquals(3, jumps);
        }
    }
}
