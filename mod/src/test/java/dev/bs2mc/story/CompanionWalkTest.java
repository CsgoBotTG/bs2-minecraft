package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.data.RObject;
import dev.bs2mc.map.MapLayout;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CompanionWalkTest {
    @BeforeEach void data() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    private static RObject move(int map, int id, int command) {
        var c = StoryData.event(map, id).pages().getFirst().list().get(command);
        assertEquals(205, c.code());
        assertEquals(-1, c.i(0));
        return (RObject) c.params().get(1);
    }

    @ParameterizedTest @CsvSource({"52,23,3", "153,20,3", "263,3,4", "408,5,4"})
    void guestsCheckTheirOwnFloorAndBodyAtBossEntrances(int map, int id, int command) {
        var source = StoryData.event(map, id);
        var route = move(map, id, command);
        assertTrue(PlayerRoute.ordinaryWalk(map, route));
        assertEquals(4, ((RObject) route.list("list").getFirst()).i("code"));
        var pass = StoryData.passage(map);
        int[] tops = new int[pass.width() * pass.height()];
        Arrays.fill(tops, 63);
        var room = new MapLayout(map, 0, 0, 64, 0, pass.width(), pass.height(),
                new int[0], tops, new int[0], true);
        int x = source.x() * 2 + 1, z = source.y() * 2 + 1;
        var guest = new AABB(x - .48, 64, z - .48, x + .48, 66.88, z + .48);
        var wall = new AABB(x + .5, 64, z - 2, x + 1, 67, z - 1);
        assertTrue(PlayerRoute.companionStep(room, pass, 0, -1, guest, b -> b.minY >= 64 && !wall.intersects(b)));
        assertFalse(PlayerRoute.companionStep(room, pass, 0, -1, guest.move(.3, 0, 0),
                b -> b.minY >= 64 && !wall.intersects(b)));
        assertFalse(PlayerRoute.companionStep(room, pass, 0, -1, guest, b -> true));
        assertFalse(PlayerRoute.companionStep(room, pass, 0, -1, guest.move(0, 0, 1 - z), b -> b.minY >= 64));
        tops[source.x() + (source.y() - 1) * pass.width()] = MapLayout.NO_TOP;
        assertFalse(PlayerRoute.companionStep(room, pass, 0, -1, guest, b -> b.minY >= 64));
    }

    @Test void fallsAndJumpsKeepTheirOwnStaging() {
        assertFalse(PlayerRoute.ordinaryWalk(1, move(1, 39, 4)));
        assertFalse(PlayerRoute.ordinaryWalk(110, move(52, 23, 3)));
        assertFalse(PlayerRoute.ordinaryWalk(34, move(34, 85, 1)));
        assertFalse(PlayerRoute.ordinaryWalk(34, move(34, 5, 4)));
    }
}
