package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.data.RObject;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class FlyoverTest {
    @Test void onlyLutwidgeBirdUsesTheElevatedPath() {
        assertTrue(MapEvents.flyover(2, 87));
        assertFalse(MapEvents.flyover(2, 88));
        assertFalse(MapEvents.flyover(1, 87));
        double middle = 141;
        assertEquals(middle, MapEvents.flightX(8));
        assertEquals(middle - MapEvents.flightX(0), MapEvents.flightX(16) - middle, 1e-6);
        for (int i = 1; i <= 16; i++) assertTrue(MapEvents.flightX(i) > MapEvents.flightX(i - 1));
    }

    @Test void originalRouteIsSixteenStepsEastThenHide() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var bird = StoryData.event(2, 87).pages().getFirst();
        assertEquals("$ジャブジャブ", bird.characterName());
        assertEquals(2, bird.priority());
        var scene = StoryData.event(2, 88).pages().getFirst();
        assertEquals(4, scene.trigger());
        var route = scene.list().stream().filter(c -> c.code() == 205).findFirst().orElseThrow();
        assertEquals(87, route.i(0));
        var commands = ((RObject) route.params().get(1)).list("list");
        assertEquals(16, commands.stream().filter(o -> o instanceof RObject r && r.i("code") == 4).count());
        assertEquals(5, commands.stream().filter(o -> o instanceof RObject r && r.i("code") == 44).count());
        assertTrue(scene.list().stream().anyMatch(c -> c.code() == 121 && c.i(0) == 458 && c.i(2) == 0));
    }
}
