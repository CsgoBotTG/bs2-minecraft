package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.entity.MapEventEntity;
import dev.bs2mc.map.MapLayout;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CandlePlacementTest {
    @BeforeEach void data() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    @ParameterizedTest
    @CsvSource({"2,10", "5,1", "34,6", "62,36", "75,2", "77,1", "78,1", "100,6", "153,6", "329,105"})
    void onlyOrdinaryLightsAreRecoveredOnce(int map, int count) {
        var passage = StoryData.passage(map);
        int[] tops = new int[passage.width() * passage.height()];
        Arrays.fill(tops, 63);
        var room = new MapLayout(map, 0, 200, 64, -200, passage.width(), passage.height(),
                new int[0], tops, new int[0], true);
        var out = new ArrayList<MapEvents.Place>();
        MapEvents.candles(room, out);
        assertEquals(count, out.size());
        MapEvents.candles(room, out);
        assertEquals(count, out.size());
        var state = new StoryState();
        for (var place : out) {
            var e = StoryData.event(map, place.id());
            var page = state.page(map, e);
            assertFalse(Bonfires.is(e));
            assertEquals("!_篝火", page.characterName());
            assertEquals(5, page.characterIndex());
            assertTrue(page.stepAnime());
            assertEquals(0, place.y());
        }
    }

    @Test void wallFacesTheFloorAndSkipsAnEnclosedCorner() {
        int[] tops = new int[25 * 50];
        Arrays.fill(tops, MapLayout.NO_TOP);
        // 153: e2 has an open south face; e3 at (17,3) is buried. e6 stands on the floor.
        for (int x = 11; x <= 16; x++) tops[4 * 25 + x] = 63;
        var room = new MapLayout(153, 0, 0, 64, 0, 25, 50, new int[0], tops, new int[0], true);
        var out = new ArrayList<MapEvents.Place>();
        var old = new MapEvents.Place(4, 24.7, 1.2, 8.03, MapEventEntity.PLANE, 0, 1);
        out.add(old);
        MapEvents.candles(room, out);
        assertSame(old, out.getFirst());
        assertEquals(1, out.stream().filter(p -> p.id() == 4).count());
        assertTrue(out.stream().noneMatch(p -> p.id() == 3));
        var wall = out.stream().filter(p -> p.id() == 2).findFirst().orElseThrow();
        assertEquals(MapEventEntity.PLANE, wall.mode());
        assertEquals(8.05, wall.z(), 1e-5);
        assertEquals(0, wall.y());
        assertEquals(MapEventEntity.BILLBOARD, out.stream().filter(p -> p.id() == 6).findFirst().orElseThrow().mode());
    }

    @ParameterizedTest @CsvSource({"34,145,14", "62,23,14", "153,16,31"})
    void laterPagesReplaceTheLight(int map, int id, int flag) {
        var e = StoryData.event(map, id);
        var state = new StoryState();
        assertTrue(MapEvents.candleSource(e));
        assertEquals("!_篝火", state.page(map, e).characterName());
        state.setSw(flag, true);
        var page = state.page(map, e);
        assertNotEquals("!_篝火", page.characterName());
        assertFalse(MapEvents.emitsLight(page.characterName(), page.characterIndex(), page.direction()));
    }
}
