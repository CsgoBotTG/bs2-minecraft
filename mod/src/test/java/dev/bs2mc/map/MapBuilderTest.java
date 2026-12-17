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
    void noStaleCellsWhenRebuilding() {
        var json = JsonParser.parseString("{\"cells\":[]}").getAsJsonObject();
        assertTrue(MapBuilder.buildData(json, 1, 1, 1, List.of(event(0, 0, "!Crate"))).blocked()[0]);
        var empty = MapBuilder.buildData(json, 1, 1, 1, List.of());
        assertFalse(empty.blocked()[0]);
        assertEquals(0, empty.bonfires().size());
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
