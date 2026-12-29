package dev.bs2mc.map;

import com.google.gson.JsonParser;
import dev.bs2mc.story.StoryData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class DinahColumnsTest {
    @Test void exportedFloorDoesNotAcquireInvisibleWalls() throws IOException {
        var dir = Path.of(System.getProperty("bs2mc.mapsDir", "../out/maps"));
        var file = VoxMap.fileOf(dir, 175);
        assumeTrue(Files.isRegularFile(file) && Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var map = VoxMap.loadForBuild(file);
        var data = JsonParser.parseString(Files.readString(dir.resolve("Map175.json"))).getAsJsonObject();
        var blocked = MapBuilder.buildData(data, 175, map.width, map.height, StoryData.events(175)).blocked();
        boolean wide = map.top(8,4) != VoxMap.NO_TOP;
        var columns = new VoxColumns(map);
        columns.slice(map.y0, map.y0 + map.sy + MapBuilder.CLEAR);
        for (int z=0; z<50; z++) {
            int radius = !wide ? 1 : z>=2 && z<14 ? 5 : z>=16 && z<24 ? 3 : 1;
            for (int x=15; x<=26; x++) {
                int cell = x/2 + map.width*(z/2);
                String location = "block " + x + "," + z;
                columns.column(x, z, blocked[cell], false);
                if (x>=21-radius && x<21+radius) {
                    assertEquals(-1, map.tops[cell], location);
                    assertNotEquals(0, columns.tiles & (1L << (-1-map.y0)), location);
                    assertEquals(0, columns.tiles & VoxColumns.span(-map.y0, 3-map.y0), location);
                    assertEquals(0, columns.barriers, location);
                } else {
                    assertEquals(VoxMap.NO_TOP, map.tops[cell], location);
                    assertTrue(map.isSolid(x,0,z), location);
                }
            }
        }
    }
}
