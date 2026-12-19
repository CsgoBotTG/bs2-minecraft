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
