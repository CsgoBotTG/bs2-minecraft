package dev.bs2mc.map;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class CellPathTest {
    private static final MapLayout MAP = new MapLayout(5, 8, -64, 64, 150, 110, 110,
            new int[0], new int[0], new int[0], true);

    private static Vec3 at(double x, double z) {
        return new Vec3(MAP.ox() + x, MAP.oy(), MAP.oz() + z);
    }

    private static List<String> crossed(Vec3 from, Vec3 to) {
        var result = new ArrayList<String>();
        assertFalse(CellPath.trace(MAP, from, to, (x, y, here) -> {
            assertEquals(x, MAP.cellX((int) Math.floor(here.x)));
            assertEquals(y, MAP.cellY((int) Math.floor(here.z)));
            result.add(x + "," + y);
            return false;
        }));
        return result;
    }

    @Test void oneServerTickCanContainAllFourImpulses() {
        assertEquals(List.of("31,25"), crossed(at(63, 53), at(63, 49.2)));
        assertEquals(List.of("23,73"), crossed(at(47, 145), at(47, 148.8)));
        assertEquals(List.of("42,39"), crossed(at(85, 81), at(85, 77.2)));
    }

    @Test void shortDiagonalUsesTheRealCrossingOrderAndSkipsExactCornerNeighbours() {
        var a = at(1.85, 1.55);
        var b = at(2.50, 2.2);
        assertEquals(List.of("1,0"), crossed(a, b));
        assertEquals(List.of("1,0"), crossed(b, a));
        assertEquals(List.of(), crossed(at(1.7, 1.7), at(2.2, 2.2)));
        assertEquals(List.of("1,1"), crossed(at(1.4, 1.4), at(4.5, 4.5)));
        assertEquals(List.of("1,1"), crossed(at(4, 4), at(1.8, 1.8)));
    }

    @Test void firstAcceptedTriggerStopsThePathInEitherDirection() {
        var a = at(1.9, 2.3);
        var b = at(6.2, 4.8);
        var path = crossed(a, b);
        assertEquals(List.of("1,1", "2,1", "2,2"), path);
        assertEquals(path.reversed(), crossed(b, a));
        var seen = new ArrayList<Integer>();
        assertTrue(CellPath.trace(MAP, a, b, (x, y, here) -> {
            seen.add(x);
            return x == 2;
        }));
        assertEquals(List.of(1, 2), seen);
    }

    @Test void noTraceOnResetTransferWrapOrLocalStep() {
        assertTrue(crossed(null, at(3, 1)).isEmpty());
        assertTrue(crossed(at(-1, 1), at(3, 1)).isEmpty());
        assertTrue(crossed(at(3, 1), at(-1, 1)).isEmpty());
        assertTrue(crossed(at(1, 1), at(180, 1)).isEmpty());
        assertTrue(crossed(at(1, 1), at(3, 1)).isEmpty());
        assertTrue(crossed(at(1, 1), at(1, 1)).isEmpty());
    }

    @Test void fallAndForwardMovementAreBoundedSeparately() {
        assertEquals(List.of("23,73"), crossed(at(47, 145), at(47, 149.69).add(0, -13, 0)));
        assertTrue(crossed(at(47, 145), at(47, 149.69).add(0, -25, 0)).isEmpty());
        assertTrue(crossed(at(47, 145), at(47, 153.1)).isEmpty());
    }

    @Test void theLipOfTheSewerJumpIsStillSolidWhenTheSameTickEndsOverTheGap() {
        Vec3 a = new Vec3(21, 72, 51), b = a.add(0, -5.77, 6.44);
        Vec3 under = a.lerp(b, 2 / 6.44);
        assertFalse(CellPath.nearFloor(under.y, 71));
        assertEquals(72, CellPath.surface(a, b, under, 71).y);
        assertSame(under, CellPath.surface(a, b, under, MapLayout.NO_TOP));
        assertSame(under, CellPath.surface(a, b, under, 73));
        assertSame(under, CellPath.surface(a.add(0, 5, 0), b, under, 71));
    }

    @Test void twoBlockDropStillTouchesTheFloorButHighFlightDoesNot() {
        assertTrue(CellPath.nearFloor(64, 63));
        assertTrue(CellPath.nearFloor(66, 63));
        assertFalse(CellPath.nearFloor(66.5, 63));
        assertFalse(CellPath.nearFloor(64, MapLayout.NO_TOP));
        assertFalse(CellPath.nearFloor(64, 65));
    }
}
