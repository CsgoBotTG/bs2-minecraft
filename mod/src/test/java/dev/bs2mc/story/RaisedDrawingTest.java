package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.entity.MapEventEntity;
import dev.bs2mc.map.MapLayout;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RaisedDrawingTest {
    @BeforeEach void data() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    // Original billboards are at y=0. All four columns of these cells end at y=1.
    @ParameterizedTest @CsvSource({"52,19,27,20","52,20,31,20","52,21,7,20","52,28,11,20",
            "52,29,29,20","52,37,5,20","149,14,10,13"})
    void examinePivotIsAtTheExposedSurface(int map, int id, int x, int y) {
        var e = StoryData.event(map, id);
        int[] tops = new int[42*45];
        Arrays.fill(tops, 63);
        var m = new MapLayout(map, 0, 100, 64, -200, 42, 45, new int[0], tops, new int[0], true);
        var old = new MapEvents.Place(id, x*2+1, 0, y*2+1, MapEventEntity.BILLBOARD, 0, 1);
        assertSame(old, MapEvents.raisedDrawing(m, old, e));
        tops[x + y*42] = 64;
        var visible = MapEvents.raisedDrawing(m, old, e);
        assertEquals(1, visible.y());
        assertEquals(old.x(), visible.x());
        assertEquals(old.z(), visible.z());
        assertSame(visible, MapEvents.raisedDrawing(m, visible, e));
        var plane = new MapEvents.Place(id, old.x(), 0, old.z(), MapEventEntity.PLANE, 0, 1);
        assertSame(plane, MapEvents.raisedDrawing(m, plane, e));
    }

    @Test void raisingTheSurfaceDoesNotChangeSearchOrPickupConditions() {
        var state = new StoryState();
        var pickup = StoryData.event(149,14);
        assertTrue(FieldPickup.available(state, 149, pickup, state.page(149, pickup)));
        state.setSelf(149, 14, "A", true);
        assertTrue(state.page(149, pickup).characterName().isEmpty());
        var body = StoryData.event(52,19);
        assertFalse(state.page(52, body).characterName().isEmpty());
        state.setSelf(52, 19, "B", true);
        assertTrue(state.page(52, body).characterName().isEmpty());
    }
}
