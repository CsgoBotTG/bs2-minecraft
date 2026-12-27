package dev.bs2mc.map;

import dev.bs2mc.story.StoryData;
import java.util.Arrays;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MapLoopTest {
    private MapLayout deck(int map) {
        var pass = StoryData.passage(map);
        int[] tops = new int[pass.width() * pass.height()];
        Arrays.fill(tops, 63);
        return new MapLayout(map, 3, 0, 64, 0, pass.width(), pass.height(),
                new int[0], tops, new int[0], true);
    }

    @Test void originalPassageChecksBothSidesBeforeCrossing() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        for (int[] t : new int[][] {{103,0,0}, {171,20,0}, {226,0,25}, {279,33,0},
                {291,20,0}, {325,67,68}, {336,498,0}, {362,0,3}}) {
            var m = deck(t[0]);
            int horizontal = 0, vertical = 0;
            for (int i = 0; i < m.height(); i++) {
                Vec3 west = new Vec3(1, 64, 2*i+1), east = west.add(2*m.width()-2, 0, 0);
                if (!east.equals(MapLoop.landing(m, west, west.add(-1.2, 0, 0)))) continue;
                assertEquals(west, MapLoop.landing(m, east, east.add(4.69, 0, 0)));
                assertTrue(MapWorld.adjacent(MapWorld.key(t[0],0,i), MapWorld.key(t[0],m.width()-1,i)));
                horizontal++;
            }
            for (int i = 0; i < m.width(); i++) {
                Vec3 north = new Vec3(2*i+1, 64, 1), south = north.add(0, 0, 2*m.height()-2);
                if (!south.equals(MapLoop.landing(m, north, north.add(0, 0, -1.2)))) continue;
                assertEquals(north, MapLoop.landing(m, south, south.add(0, 0, 4.69)));
                assertTrue(MapWorld.adjacent(MapWorld.key(t[0],i,0), MapWorld.key(t[0],i,m.height()-1)));
                vertical++;
            }
            assertEquals(t[1], horizontal, "east/west " + t[0]);
            assertEquals(t[2], vertical, "north/south " + t[0]);
        }
    }

    @Test void noWrappingThroughPitsOrAcrossTeleports() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var stairs = deck(362);
        var north = new Vec3(35, 64, 1);
        assertEquals(new Vec3(35,64,179), MapLoop.landing(stairs, north, north.add(0,0,-1.5)));
        stairs.tops()[17+89*stairs.width()] = MapLayout.NO_TOP;
        assertEquals(north, MapLoop.landing(stairs, north, north.add(0,0,-1.5)));
        assertNull(MapLoop.landing(stairs, north, north.add(0,0,-10)));
        assertNull(MapLoop.landing(stairs, north, north.add(0,-5,-1.5)));
        var both = deck(325);
        var corner = new Vec3(1,64,1);
        assertEquals(new Vec3(259,64,179), MapLoop.landing(both, corner, corner.add(-2,0,-2)));
        assertTrue(MapWorld.adjacent(MapWorld.key(325,0,0),MapWorld.key(325,129,89)));
        // North is blocked at 129,0. Removing 0,89 now closes the other order too.
        both.tops()[89 * both.width()] = MapLayout.NO_TOP;
        assertEquals(corner, MapLoop.landing(both, corner, corner.add(-2,0,-2)));
    }
}
