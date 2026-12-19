package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.data.RObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EscapeDoorTest {
    @BeforeEach void game() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    @Test void onlyVerifiedStreetExitsAndSewerDropsCanEndOrdinaryPursuits() {
        assertEquals(new EscapeDoor.RegionExit(203, 56, 23, 1), EscapeDoor.regionExit(5, 5, 44, 39));
        assertEquals(new EscapeDoor.RegionExit(204, 2, 31, 63), EscapeDoor.regionExit(5, 4, 45, 0));
        assertEquals(new EscapeDoor.RegionExit(205, 58, 78, 27), EscapeDoor.regionExit(5, 3, 0, 55));
        assertEquals(new EscapeDoor.RegionExit(206, 4, 6, 1), EscapeDoor.regionExit(5, 2, 70, 71));
        assertEquals(new EscapeDoor.RegionExit(207, 2, 58, 63), EscapeDoor.regionExit(5, 1, 68, 0));
        assertEquals(new EscapeDoor.RegionExit(78, 56, 23, 20), EscapeDoor.regionExit(56, 7, 23, 9));
        assertEquals(new EscapeDoor.RegionExit(79, 56, 23, 94), EscapeDoor.regionExit(56, 8, 23, 73));
        assertNull(EscapeDoor.regionExit(56, 8, 23, 72));
        assertNull(EscapeDoor.regionExit(56, 9, 10, 26));
        assertNull(EscapeDoor.regionExit(97, 10, 15, 13));
    }

    @Test void onlyActiveWardPatrolsCanUseTheRevealedDoorWithoutEnablingAnOpeningStrike() {
        var story = new StoryState();
        assertNull(story.page(66,StoryData.event(66,25)));
        story.setSw(84,true);
        story.setSw(14,true);
        var page = story.page(66,StoryData.event(66,25));
        assertEquals(68,EscapeDoor.exit(66,25,page,true));
        assertEquals(0,EscapeDoor.exit(66,25,page,false));
        assertEquals(0,EscapeDoor.exit(66,24,page,true));
        assertEquals(67,EscapeDoor.exit(story.page(69,StoryData.event(69,10)),true));
        for (int map : new int[]{66,67,69}) {
            for (var e : StoryData.events(map)) {
                boolean included = switch (map) {
                    case 66 -> List.of(32,33,35,36).contains(e.id());
                    case 67 -> List.of(41,43,45).contains(e.id());
                    default -> e.id()>=16 && e.id()<=34;
                };
                var p = story.page(map,e);
                assertEquals(included,PatrolGroup.wardExit(map,e.id(),p),map+"/"+e.id());
                if (included) {
                    assertFalse(PatrolGroup.strikeable(map,e.id(),p));
                    assertFalse(PatrolGroup.accepts(map,e.id(),p));
                    for (int i=1;i<e.pages().size();i++) assertFalse(PatrolGroup.wardExit(map,e.id(),e.pages().get(i)));
                }
            }
        }
    }

    @Test void onlyAnAlreadyUnlockedDoorCanUseTheFreePage() {
        var story = new StoryState();
        var red = StoryData.event(51, 3);
        assertEquals(0, EscapeDoor.destination(story.page(51, red)));
        story.add('i', 47, 1);
        assertSame(red.pages().get(1), story.page(51, red));
        assertEquals(0, EscapeDoor.destination(story.page(51, red)));
        story.setSelf(51, 3, "C", true);
        assertSame(red.pages().get(2), story.page(51, red));
        assertEquals(53, EscapeDoor.destination(story.page(51, red)));
        assertEquals(1, story.count('i', 47));
        assertEquals(54, EscapeDoor.destination(story.page(51, StoryData.event(51, 20))));
        for (int id : List.of(8, 19, 30, 31, 32, 33))
            for (var page : StoryData.event(51, id).pages()) assertEquals(0, EscapeDoor.destination(page));
        for (var page : StoryData.event(1, 6).pages()) assertEquals(0, EscapeDoor.destination(page));
        for (var page : StoryData.event(52, 22).pages()) assertEquals(0, EscapeDoor.destination(page));
    }

    @Test void freeExitsPreserveDirectionAndNeverAcceptLocksOrArenaScripts() {
        var story = new StoryState();
        for (int[] t : new int[][] {{51,19,1}, {53,14,51}, {2,22,5}, {2,66,5}, {12,6,5},
                {66,27,67}, {67,5,66}, {67,7,66}, {67,24,69}, {67,34,68}}) {
            var p = story.page(t[0], StoryData.event(t[0], t[1]));
            assertEquals(t[2], EscapeDoor.exit(p, false), t[0] + "/" + t[1]);
        }
        for (int[] t : new int[][] {{5,23,12}, {9,13,155}, {68,2,69}, {69,2,68}}) {
            var p = story.page(t[0], StoryData.event(t[0], t[1]));
            assertEquals(0, EscapeDoor.exit(p, false));
            assertEquals(t[2], EscapeDoor.exit(p, true), t[0] + "/" + t[1]);
        }
        for (int[] t : new int[][] {{51,33}, {52,22}, {2,60}, {5,21}, {6,3}, {85,2}})
            for (var p : StoryData.event(t[0], t[1]).pages()) assertEquals(0, EscapeDoor.exit(p, true));
    }

    @Test void aScriptInsideTheDoorRouteCannotHideBehindUnchangedContinuationLines() {
        var p = StoryData.event(51, 20).pages().getFirst();
        var list = new ArrayList<>(p.list());
        var route = new RObject("RPG::MoveRoute");
        route.fields.putAll(((RObject) list.get(1).params().get(1)).fields);
        var moves = new ArrayList<>(route.list("list"));
        var script = new RObject("RPG::MoveCommand");
        script.fields.put("code", 45);
        moves.set(0, script);
        route.fields.put("list", moves);
        list.set(1, new StoryData.Cmd(205, 0, List.of(0, route)));
        var changed = new StoryData.Page(p.cond(), p.characterName(), p.characterIndex(), p.direction(), p.pattern(),
                p.tileId(), p.trigger(), p.priority(), p.through(), p.directionFix(), p.moveSpeed(), p.moveType(),
                p.moveFrequency(), p.moveRoute(), list);
        assertEquals(0, EscapeDoor.destination(changed));
    }

    @Test void patrolEscapesOnBAndTheDoorTransfersOnce() {
        var state = new StoryState();
        for (int id : List.of(13, 14, 15, 16))
            assertTrue(EscapeDoor.ordinary(state.page(51, StoryData.event(51, id))));
        for (int id : List.of(11, 12, 52))
            assertFalse(EscapeDoor.ordinary(state.page(51, StoryData.event(51, id))));
        for (var page : StoryData.event(52, 23).pages()) assertFalse(EscapeDoor.ordinary(page));

        var log = new ArrayList<String>();
        var host = new Interpreter.Host() {
            public StoryState state() { return state; }
            public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {
                fail("unexpected prompt on escape");
            }
            public Interpreter.Battle battle(int troop, boolean escape, boolean lose, boolean boss, int map, int id) {
                assertTrue(escape && lose && !boss);
                log.add("T" + troop);
                return () -> 1;
            }
            public void battleOver(int result) { log.add("result " + result); }
            public void transfer(int map, int x, int y, int dir) { log.add(map + " " + x + " " + y + " " + dir); }
        };
        for (int id : List.of(15, 20)) {
            var page = state.page(51, StoryData.event(51, id));
            var event = new Interpreter(host, 51, id, page.list());
            for (int i = 0; i < 100 && event.running(); i++) event.tick();
            assertFalse(event.running(), event::where);
        }
        assertEquals(List.of("T3", "result 1", "54 10 19 0"), log);
        assertTrue(state.self(51, 15, "B"));
        assertFalse(state.self(51, 15, "D"));
        assertFalse(state.sw(28));
        assertEquals(0, state.var(39));
    }
}
