package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.entity.MapEventEntity;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SearchBodyTest {
    @BeforeEach void data() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    @ParameterizedTest @CsvSource({"30,20", "31,76", "34,191", "37,82", "41,14", "47,19",
            "65,5", "93,26", "129,14", "147,75", "151,41", "333,94", "347,41", "410,35"})
    void searchKeepsTheSameLowObstacleUntilTheBodyDisappears(int map, int id) {
        var e = StoryData.event(map, id);
        for (var p : e.pages()) {
            boolean visible = !p.characterName().isEmpty();
            assertEquals(visible, MapEvents.floorBody(map, id, p.characterName(), p.characterIndex(), MapEventEntity.BILLBOARD));
            assertEquals(visible, MapEvents.blocksPassage(map, p, p.through(), p.characterName(), p.characterIndex()));
            assertFalse(MapEvents.floorBody(map, id, p.characterName(), p.characterIndex(), MapEventEntity.PLANE));
        }
    }

    @Test void unrelatedGraphicsRetainTheirPlacement() {
        assertFalse(MapEvents.floorBody(153, 35, "Damage2", 1, MapEventEntity.BILLBOARD));
        assertFalse(MapEvents.floorBody(30, 20, "死体・血・サイン", 1, MapEventEntity.BILLBOARD));
        assertFalse(MapEvents.floorBody(34, 191, "Damage3", 2, MapEventEntity.BILLBOARD));
        assertFalse(MapEvents.floorBody(35, 22, "Damage4", 5, MapEventEntity.BILLBOARD));
    }
}
