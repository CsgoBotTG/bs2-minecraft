package dev.bs2mc.story;

import dev.bs2mc.story.StoryData.Cmd;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class WalkSceneTest implements Interpreter.Host {
    private final StoryState state = new StoryState();
    private final List<String> lines = new ArrayList<>();
    private final List<List<String>> prompts = new ArrayList<>();
    private final List<Integer> transfers = new ArrayList<>();

    @BeforeEach void originalData() {
        assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    public StoryState state() { return state; }
    public boolean battleLine(String line) { lines.add(line); return true; }
    public void message(String face, int index, int position, String text, List<String> choices, int cancel) {
        prompts.add(choices);
    }
    public void transfer(int map, int x, int y, int dir) { transfers.add(map); }

    private static List<Cmd> page(int map, int event) {
        return StoryData.event(map, event).pages().getFirst().list();
    }

    private int direction;
    public int gameData(int type, int p1, int p2, int map, int event) {
        return type == 5 && p1 == -1 && p2 == 2 ? direction : 0;
    }

    @Test void turningAfterTheActionDoesNotCancelTheAcceptedNorthDoor() {
        var list = page(5, 23);
        var page = StoryData.event(5, 23).pages().getFirst();
        assertEquals(12, EscapeDoor.exit(5, 23, page, true));
        assertEquals(0, EscapeDoor.exit(5, 23, page, false));
        for (int initial : new int[]{2, 8}) {
            state.setSw(46, true);
            var in = new Interpreter(this, 5, 23, list);
            direction = initial;
            in.checkDoorFacing();
            direction = 10 - initial;
            for (int tick = 0; tick < 200 && in.running(); tick++) in.tick();
            assertFalse(in.running(), in::where);
            assertEquals(initial == 2, state.sw(46)); // CE6 only on a successful crossing
            assertEquals(initial == 2 ? List.of() : List.of(12), transfers);
        }
    }

    @Test void onlyAcceptingMistStartsTheFadeAndNoneArePursuitExits() {
        for (int[] pair : new int[][] {{52,22}, {85,2}, {172,46}}) {
            var fog = StoryData.event(pair[0], pair[1]).pages().getFirst();
            assertEquals(0, EscapeDoor.exit(pair[0], pair[1], fog, true));
            var moves = new ArrayList<Integer>();
            var host = new WalkSceneTest() {
                @Override public java.util.function.BooleanSupplier route(int target, dev.bs2mc.data.RObject r, int map, int event) {
                    moves.add(target);
                    return () -> true;
                }
            };
            for (int answer : new int[]{1, 0}) {
                var in = new Interpreter(host, pair[0], pair[1], fog.list());
                in.tick();
                assertTrue(in.awaiting());
                in.answer(answer);
                for (int i = 0; i < 10 && in.running(); i++) in.tick();
                assertFalse(in.running());
                assertEquals(answer == 1 ? List.of() : List.of(0), moves);
            }
        }
        var gate = StoryData.event(175, 6);
        assertNull(state.page(175, gate));
        for (int choice = 1; choice <= 3; choice++) {
            state.setVar(8, choice);
            assertSame(gate.pages().get(choice - 1), state.page(175, gate));
        }
    }

    @Test void theDoorBehindTheMistIsNotReachableThroughTheLastFrameOfItsFade() {
        var door = StoryData.event(172, 45);
        var page = state.page(172, door);
        var mist = StoryData.event(172, 46);
        EventMotion.forget(172);
        try {
            assertEquals(EventMotion.Contact.NONE, EventMotion.contact(172, door, page));
            var route = (dev.bs2mc.data.RObject) StoryData.common(40).list().getFirst().params().get(1);
            var done = EventMotion.start(172, mist, state.page(172, mist), route);
            for (int tick = 0; tick < 60 && !done.getAsBoolean(); tick++) {
                if (!EventMotion.of(172, mist, state.page(172, mist)).through)
                    assertEquals(EventMotion.Contact.NONE, EventMotion.contact(172, door, page));
                EventMotion.tick(172, state, List.of());
            }
            assertEquals(EventMotion.Contact.BUMP, EventMotion.contact(172, door, page));
        } finally {
            EventMotion.forget(172);
        }
    }

    @Test void silentIntroductionsHideHandsWithoutTakingOverMovement() {
        for (int[] pair : new int[][] {{85,9}, {158,10}}) {
            var pages = StoryData.event(pair[0], pair[1]).pages();
            assertEquals(1, StoryRunner.sceneMode(pair[0], pair[1], pages.getFirst().list()));
            assertEquals(0, StoryRunner.sceneMode(pair[0], pair[1], pages.getLast().list()));
        }
        assertEquals(1, StoryRunner.sceneMode(130, 7, page(130, 7)));
        for (int[] pair : new int[][] {{130,8}, {85,2}, {158,9}, {51,15}, {5,82}})
            assertEquals(0, StoryRunner.sceneMode(pair[0], pair[1], page(pair[0], pair[1])));
    }

    @Test void dorothyTakesOverAtTheBalloonAndKeepsBothChoices() {
        var list = page(21, 6);
        assertEquals(2, StoryRunner.sceneMode(21, 6, list));
        assertEquals(0, StoryRunner.sceneMode(51, 20, page(51, 20)));
        assertEquals(0, StoryRunner.sceneMode(5, 23, page(5, 23)));
        assertEquals(1, StoryRunner.sceneMode(274, 4, page(274, 4)));
        var in = new Interpreter(this, 21, 6, list);
        for (int i = 0; i < 500 && in.running(); i++) {
            in.tick();
            if (in.awaiting()) in.answer(0);
        }
        assertFalse(in.running(), in::where);
        assertEquals(List.of(1, 2), prompts.stream().map(List::size).filter(n -> n != 0).toList());
        assertEquals(List.of(70), transfers);
        assertTrue(state.sw(224));
        assertEquals(1, state.count('i', 213));
    }

    @Test void troopNoticeContinuesButTheAnswerStillOwnsItsBranch() {
        var list = List.of(new Cmd(101, 0, List.of("", 0, 0, 2)), new Cmd(401, 0, List.of("Go!")),
                new Cmd(121, 0, List.of(10, 10, 0)), new Cmd(101, 0, List.of("", 0, 0, 2)),
                new Cmd(401, 0, List.of("Ready?")), new Cmd(102, 0, List.of(List.of("Yes"), 0)),
                new Cmd(402, 0, List.of(0, "Yes")), new Cmd(121, 1, List.of(48, 48, 0)),
                new Cmd(0, 1, List.of()), new Cmd(404, 0, List.of()), new Cmd(0, 0, List.of()));
        var in = new Interpreter(this, 0, 0, list).troop((code, command) -> {});
        in.tick();
        assertEquals(1, lines.size());
        assertTrue(state.sw(10));
        assertEquals(List.of(List.of("Yes")), prompts);
        assertTrue(in.awaiting());
        assertFalse(state.sw(48));
        in.answer(0);
        in.tick();
        assertTrue(state.sw(48));
        assertFalse(in.running());
    }

    @Test void unrelatedBusyPagesNeverQualifyForVoidDelay() {
        for (int[] pair : new int[][] {{51,20}, {5,23}, {21,6}, {52,22}, {85,2}, {172,46}, {175,6}})
            assertFalse(new Interpreter(this, pair[0], pair[1], page(pair[0], pair[1])).scriptedFall());
        assertTrue(new Interpreter(this, 130, 7, page(130, 7)).scriptedFall());
        assertTrue(new Interpreter(this, 99, 2, page(99, 2)).scriptedFall());
    }

    @Test void mirrorOnlyRunsAfterTheSwitchAndKeepsItsOriginalTransfer() {
        var mirror = StoryData.event(65, 2);
        var page = state.page(65, mirror);
        assertEquals(0, StoryRunner.sceneMode(65, 2, page.list()));
        assertTrue(page.list().stream().allMatch(c -> c.code() == 0));
        state.setSw(471, true);
        var active = state.page(65, mirror);
        assertEquals(1, StoryRunner.sceneMode(65, 2, active.list()));
        assertEquals(0, EscapeDoor.exit(65, 2, active, true));
        var in = new Interpreter(this, 65, 2, active.list());
        for (int tick = 0; tick < 100 && transfers.isEmpty(); tick++) in.tick();
        assertEquals(List.of(44), transfers);
    }

    @Test void cinemaSkipMustNotLeaveFilmGrainOnTheStreet() {
        var scripts = new ArrayList<String>();
        var host = new WalkSceneTest() {
            @Override public java.util.function.BooleanSupplier script(String code, int map, int event) {
                scripts.add(code);
                state().setFlag("noise", code.equals("start_noise") ? "1" : null);
                return null;
            }
            @Override public void transfer(int map, int x, int y, int dir) {
                assertNull(state().flag("noise"));
                assertEquals(List.of(260, 18, 25), List.of(map, x, y));
                transfers.add(map);
            }
        };
        var list = page(274, 4);
        assertEquals(261, list.get(23).code());
        var in = new Interpreter(host, 274, 4, list.subList(23, list.size()));
        for (int i = 0; i < 80 && in.running(); i++) in.tick();
        assertFalse(in.running(), in::where);
        assertEquals(List.of("start_noise", "end_noise"), scripts);
        assertEquals(List.of(260), transfers);
        assertTrue(host.state().sw(649));
    }

    @Test void threeMapFlashesAndNoBattleTone() {
        var list = page(158, 10);
        var flashes = list.stream().filter(c -> c.code() == 224).toList();
        assertEquals(3, flashes.size());
        var packets = new ArrayList<String>();
        var host = new WalkSceneTest() {
            @Override public void screen(String op, int[] args, String name) {
                packets.add(op);
                assertArrayEquals(new int[]{255, 255, 255, 255, 10}, args);
            }
        };
        new Interpreter(host, 158, 10, flashes).tick();
        assertEquals(List.of("flash", "flash", "flash"), packets);
    }
}
