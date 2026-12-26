package dev.bs2mc.map;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import dev.bs2mc.story.StoryData;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MapBuilderTest {
    private static StoryData.Event event(int x, int y, String sheet) {
        var cond = new StoryData.Cond(false, 0, false, 0, false, 0, 0, false, "", false, 0, false, 0);
        var page = new StoryData.Page(cond, sheet, 0, 2, 0, 0, 0, 1, false, false, 3, 0, 3, null, List.of());
        return new StoryData.Event(1 + x + 3 * y, "", x, y, List.of(page));
    }

    @Test
    void exitsOverrideFixedObjectsButInvalidExitCannotClearAnotherRow() {
        var json = JsonParser.parseString("""
                {"cells":[{"x":0,"y":0,"pass":false},{"x":1,"y":0,"pass":false,"pit":true},
                          {"x":2,"y":0,"pass":false},{"x":1,"y":1,"pass":false},{"x":2,"y":1}],
                 "exits":[{"x":2,"y":0},{"x":3,"y":0}],
                 "bonfires":[{"x":2,"y":1}]}
                """).getAsJsonObject();
        var result = MapBuilder.buildData(json, 1, 3, 2, List.of(
                event(2, 0, "!Crate"), event(0, 1, "!Crate"), event(1, 1, "!DOOR")));
        assertArrayEquals(new boolean[]{true, false, false, true, false, false}, result.blocked());
        assertEquals(json.getAsJsonArray("bonfires"), result.bonfires());
    }

    @Test
    void deanChairsLeaveBothAislesAndTheScriptedApproachOpen() {
        var json = JsonParser.parseString("""
                {"cells":[{"x":9,"y":20,"pass":true},{"x":10,"y":20,"pass":true,"tiles":[3584,0,226]},
                          {"x":11,"y":20,"pass":true,"tiles":[3584,0,227]},
                          {"x":12,"y":20,"pass":true,"tiles":[3584,0,228]},
                          {"x":13,"y":20,"pass":true,"tiles":[3584,0,229]},
                          {"x":14,"y":20,"pass":true,"tiles":[3584,0,0]}]}
                """).getAsJsonObject();
        var room = MapBuilder.buildData(json, 149, 30, 33, List.of()).blocked();
        var other = MapBuilder.buildData(json, 154, 30, 33, List.of()).blocked();
        for (int x = 9; x <= 14; x++) {
            assertEquals(x >= 10 && x <= 13, room[x + 600]);
            assertFalse(other[x + 600]);
        }
        json.getAsJsonArray("cells").get(3).getAsJsonObject().remove("tiles");
        assertFalse(MapBuilder.buildData(json, 149, 30, 33, List.of()).blocked()[612]);
    }

    @Test
    void changingPropsCannotOpenAHoleInTheCounter() {
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        for (int[] group : List.of(new int[]{12, 4}, new int[]{67, 71, 72}, new int[]{76, 71, 81, 82},
                new int[]{101, 3, 10}, new int[]{154, 10}, new int[]{155, 46, 47}, new int[]{156, 3, 10, 23})) {
            int map = group[0];
            for (int i = 1; i < group.length; i++) {
                var e = StoryData.event(map, group[i]);
                int w = e.x() + 1, h = e.y() + 1;
                var json = JsonParser.parseString("""
                        {"cells":[{"x":%d,"y":%d,"pass":false,"kind":"low"}]}
                        """.formatted(e.x(), e.y())).getAsJsonObject();
                var cell = json.getAsJsonArray("cells").get(0).getAsJsonObject();
                assertTrue(MapBuilder.buildData(json, map, w, h, List.of(e)).blocked()[w*h-1], map + "/e" + e.id());
                cell.addProperty("pass", true);
                assertFalse(MapBuilder.buildData(json, map, w, h, List.of(e)).blocked()[w*h-1]);
                cell.addProperty("pass", false);
                json.add("exits", json.get("cells"));
                assertFalse(MapBuilder.buildData(json, map, w, h, List.of(e)).blocked()[w*h-1]);
            }
        }
    }

    @Test
    void memoryBookIsReadFromTheAisleAndTheWalkableLibraryExitStaysOpen() {
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var json = JsonParser.parseString("""
                {"cells":[{"x":32,"y":36,"pass":false,"kind":"low"},{"x":31,"y":36,"pass":true},
                          {"x":15,"y":41,"pass":false}],
                 "exits":[{"x":32,"y":36,"trigger":0},{"x":15,"y":41,"trigger":1}]}
                """).getAsJsonObject();
        var blocked = MapBuilder.buildData(json, 101, 44, 50, StoryData.events(101)).blocked();
        assertTrue(blocked[32 + 36 * 44]);
        assertFalse(blocked[15 + 41 * 44]);
        var back = StoryData.event(100, 8).pages().getFirst().list().get(1);
        assertEquals(new StoryData.Cmd(201, 0, List.of(0, 101, 31, 36, 6, 1)), back);
        assertFalse(blocked[back.i(2) + back.i(3) * 44]);
    }

    @Test
    void fogCanActuallyBeWalkedThroughAfterTheChoice() {
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var json = JsonParser.parseString("{\"cells\":[]}").getAsJsonObject();
        for (int[] gates : List.of(new int[]{172,46}, new int[]{109,8}, new int[]{408,3,8,15,39,53,67})) {
            int map = gates[0];
            var result = MapBuilder.buildData(json, map, 64, 230, StoryData.events(map));
            for (int i = 1; i < gates.length; i++) {
                var e = StoryData.event(map, gates[i]);
                assertFalse(result.blocked()[e.x()+64*e.y()], map + "/e" + e.id());
            }
        }
    }

    @Test
    void gateAndTowerRebuildTheHostsForTheNewFreeQuads() {
        for (int id : new int[]{9,24,156,157,158,159,160}) {
            int old = id == 24 || id == 158 ? 3 : 4;
            assertFalse(MapBuilder.current(new MapLayout(id,old,0,64,0,1,1,new int[3],new int[1],new int[0],true)));
            assertTrue(MapBuilder.current(new MapLayout(id,old+1,0,64,0,1,1,new int[3],new int[1],new int[0],true)));
        }
        assertTrue(MapBuilder.current(new MapLayout(155,4,0,64,0,1,1,new int[3],new int[1],new int[0],true)));
    }

    @Test
    void regionPassesRebuildChangedHostsIncludingPreviouslyRevisedMaps() {
        for (int id : new int[]{11,13,26,33,34,35,36,37,45,75,80,86,91,137,139,143,165,279,304,311}) assertRevision(id,4);
        for (int id : new int[]{31,32,44,76,107,108,109,161,162}) assertRevision(id,5);
        for (int id : new int[]{111,146,196,197,261}) assertRevision(id,3);
    }

    private static void assertRevision(int id, int expected) {
        for (int revision : new int[]{expected-1,expected}) {
            var layout = new MapLayout(id,revision,0,64,0,1,1,new int[3],new int[1],new int[0],true);
            assertEquals(revision == expected, MapBuilder.current(layout), "map " + id);
        }
    }

    @Test
    void dungeonRebuildClearsOldWallsOnlyAtTheGates() {
        assertFalse(MapBuilder.current(new MapLayout(152, 3, 0, 64, 0, 1, 1, new int[3], new int[1], new int[0], true)));
        assertTrue(MapBuilder.current(new MapLayout(152, 4, 0, 64, 0, 1, 1, new int[3], new int[1], new int[0], true)));
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var json = JsonParser.parseString("""
                {"cells":[{"x":12,"y":13,"pass":false},{"x":13,"y":13,"pass":true},{"x":14,"y":13,"pass":false}]}
                """).getAsJsonObject();
        var result = MapBuilder.buildData(json, 152, 80, 65, StoryData.events(152));
        assertTrue(result.blocked()[12 + 13 * 80]);
        assertTrue(result.blocked()[14 + 13 * 80]);
        for (int id : new int[]{2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 13, 40, 41, 42, 77, 78}) {
            var gate = StoryData.event(152, id);
            assertFalse(result.blocked()[gate.x() + gate.y() * 80], "gate " + id);
        }
    }

    @Test
    void noStaleCellsWhenRebuilding() {
        var json = JsonParser.parseString("{\"cells\":[]}").getAsJsonObject();
        assertTrue(MapBuilder.buildData(json, 1, 1, 1, List.of(event(0, 0, "!Crate"))).blocked()[0]);
        var empty = MapBuilder.buildData(json, 1, 1, 1, List.of());
        assertFalse(empty.blocked()[0]);
        assertEquals(0, empty.bonfires().size());
    }

    @Test
    void lampLightFlagIsIndependentOfLegacyDoubleSidedPictures(@TempDir Path temp) throws IOException {
        var file = temp.resolve("Map006.vox");
        try (var out = new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(file)))) {
            out.writeBytes("BS2V");
            for (int value : new int[]{VoxMap.VERSION, 6, 1, 1, 2, 8, 2, -2, 1}) out.writeInt(value);
            out.writeUTF("t/iron");
            out.writeInt(32);
            out.writeInt(32);
            out.writeInt(-1);
            for (int i = 0; i < 4; i++) out.writeShort(0);
            out.writeInt(0);
            out.writeInt(4);
            for (int flags = 0; flags < 4; flags++) {
                out.writeLong(0);
                out.writeByte(flags);
                for (int i = 0; i < 23; i++) out.writeFloat(0);
            }
        }
        var pictures = VoxMap.load(file).free;
        assertEquals(List.of(false, true, false, true), pictures.stream().map(VoxMap.Free::bothSides).toList());
        assertEquals(List.of(false, false, true, true), pictures.stream().map(VoxMap.Free::lit).toList());
    }

    @Test
    void preloadUsesOnlyValidatedVoxHeader(@TempDir Path temp) throws IOException {
        var file = temp.resolve("Map009.vox");
        for (int sx : new int[]{110, 109}) {
            try (var out = new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(file)))) {
                out.writeBytes("BS2V");
                for (int value : new int[]{VoxMap.VERSION, 9, 55, 90, sx, 16, 180, -3, 0}) out.writeInt(value);
            }
            if (sx == 110) {
                assertArrayEquals(new int[]{55, 90}, VoxMap.dimensions(file));
                assertEquals(0, VoxMap.spriteNames(file).length);
            } else assertThrows(IOException.class, () -> VoxMap.dimensions(file));
        }
    }
}
