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
        assertTrue(crossed(at(1, 1), at(-1, 1)).isEmpty());
        assertTrue(crossed(at(1, 1), at(180, 1)).isEmpty());
        assertTrue(crossed(at(1, 1), at(3, 1)).isEmpty());
        assertTrue(crossed(at(1, 1), at(1, 1)).isEmpty());
    }

    @Test void leavingTheMapKeepsTheLastExitButNeverVisitsOutsideCells() {
        assertEquals(List.of("0,0"), crossed(at(3, 1), at(-1, 1)));
        assertEquals(List.of("0,0"), crossed(at(1, 3), at(1, -3)));
        assertEquals(List.of("109,0"), crossed(at(217, 1), at(220, 1)));
        assertEquals(List.of("0,109"), crossed(at(1, 217), at(1, 222)));
        assertEquals(List.of("0,0"), crossed(at(3, 3), at(-2, -2)));
        assertTrue(crossed(at(7, 3), at(-3, 3)).isEmpty());
    }

    @Test void aBatchedDashCanCrossTheParkSeamButAWarpOrFallCannot() {
        var park = new MapLayout(6, 7, -100, 64, 40, 75, 75, new int[0], new int[0], new int[0], true);
        Vec3 west = new Vec3(-97, 64, 137), east = new Vec3(47, 64, 137);
        assertEquals(150, MapWorld.parkOffset(park, west, west.add(-4.69, 0, 0)));
        assertEquals(-150, MapWorld.parkOffset(park, east, east.add(4.69, -0.5, 1)));
        assertEquals(0, MapWorld.parkOffset(park, east, east.add(4.69, -4, 0)));
        assertEquals(0, MapWorld.parkOffset(park, west, west.add(-8.1, 0, 0)));
    }

    @Test void parkCornersHaveFootingOnBothSidesAndNoNorthSouthWrap() {
        int[] tops = new int[75 * 75];
        java.util.Arrays.fill(tops, 63);
        var park = new MapLayout(6, 7, -100, 64, 40, 75, 75, new int[0], tops, new int[0], true);
        for (double z : new double[]{40.1, 189.9}) {
            double inward = z < 100 ? 40.5 : 189.5;
            double out = z < 100 ? -0.5 : 0.5;
            var west = new Vec3(-99.9, 64, z);
            var east = new Vec3(49.9, 64, z);
            assertEquals(new Vec3(49.5, 64, inward), MapWorld.parkLanding(park, west, west.add(-0.2, 0, 0)));
            assertEquals(new Vec3(-99.5, 64, inward), MapWorld.parkLanding(park, east, east.add(0.2, 0, 0)));
            assertEquals(new Vec3(-99.5, 64, inward), MapWorld.parkLanding(park, west, west.add(0, 0, out)));
            assertEquals(new Vec3(49.5, 64, inward), MapWorld.parkLanding(park, east, east.add(1, 0, out)));
            assertNull(MapWorld.parkLanding(park, west, west.add(0, 0, out * 20)));
        }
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

    @Test void stairsRequireConnectedTreadsUnderTheJump() {
        var stairs = new MapLayout(56, 1, -64, 64, 150, 1, 5, new int[0],
                new int[]{63, 62, 60, 58, 56}, new int[0], true);
        Vec3 from = at(1, 1), to = at(1, 7);
        assertTrue(CellPath.stairs(stairs, from, to.add(0, 1.25, 0)));
        assertFalse(CellPath.stairs(stairs, from, to.add(0, 2, 0)));
        assertFalse(CellPath.stairs(stairs, from.add(0, 4, 0), to));
        assertFalse(CellPath.stairs(stairs, null, to));
        stairs.tops()[2] = MapLayout.NO_TOP;
        assertFalse(CellPath.stairs(stairs, from, to));
        stairs.tops()[2] = 62;
        assertFalse(CellPath.stairs(stairs, from, to));
        stairs.tops()[2] = 59;
        assertFalse(CellPath.stairs(stairs, from, to));
    }

    @Test void dashCanLandOnEitherHalfOfAFlightButNotInAShaft() {
        var stairs = new MapLayout(157, 5, -64, 64, 150, 1, 5, new int[0],
                new int[]{63, 61, 59, 57, 55}, new int[0], true);
        var from = at(1, 1);
        var to = at(1, 6.5).add(0, -6, 0);
        assertTrue(CellPath.stairLanding(stairs, from, to));
        assertTrue(CellPath.stairLanding(stairs, from, to.add(0, -1, 1)));
        var low = from.add(0, -1, 0.95);
        assertTrue(CellPath.lowTread(stairs, low));
        assertFalse(CellPath.lowTread(stairs, low.add(0, 0, -1)));
        assertTrue(CellPath.stairLanding(stairs, low, to.add(0, -1, 1)));
        assertFalse(CellPath.stairLanding(stairs, from, to.add(0, -3, 0)));
        assertFalse(CellPath.stairLanding(stairs, from.add(0, 3, 0), to));
        assertFalse(CellPath.stairLanding(stairs, null, to));
        stairs.tops()[2] = MapLayout.NO_TOP;
        assertFalse(CellPath.stairLanding(stairs, from, to));
        stairs.tops()[2] = 58;
        assertFalse(CellPath.stairLanding(stairs, from, to));
    }

    @Test void theBackOfTheFootCanRestOnThePreviousTreadAtEitherEndOfADash() {
        var stairs = new MapLayout(157, 5, -64, 64, 150, 1, 7, new int[0],
                new int[]{63,61,59,57,55,53,51}, new int[0], true);
        Vec3 seam = new Vec3(-63,59,156.126);
        assertTrue(CellPath.stairLanding(stairs, new Vec3(-63,64,150.5), seam));
        assertTrue(CellPath.stairLanding(stairs, seam, new Vec3(-63,52,162.4)));
        assertFalse(CellPath.stairLanding(stairs, new Vec3(-63,64,150.5), seam.add(0,0,1)));
        stairs.tops()[2] = MapLayout.NO_TOP;
        assertFalse(CellPath.stairLanding(stairs, new Vec3(-63,64,150.5), seam));
    }

    @Test void descentAtTheActualTowerDamagePacket() {
        var stairs = new MapLayout(160, 5, 72, 64, 5126, 1, 7, new int[0],
                new int[]{85,83,81,79,77,75,73}, new int[0], true);
        Vec3 start = new Vec3(73,83,5130.124), end = new Vec3(73,79,5134.436);
        assertTrue(CellPath.stairLanding(stairs, start, end));
        assertFalse(CellPath.stairLanding(stairs, start, end.add(0,1,0)));
        stairs.tops()[3] = MapLayout.NO_TOP;
        assertFalse(CellPath.stairLanding(stairs, start, end));
    }

    @Test void clockTowerFallStartsOnTheRoofWithoutMakingItANormalLanding() {
        var tops = new int[65 * 65];
        java.util.Arrays.fill(tops, MapLayout.NO_TOP);
        var garden = new MapLayout(156, 5, -64, 64, 150, 65, 65, new int[0], tops, new int[0], true);
        var roof = at(63, 1).add(0, 12, 0);
        assertEquals(roof, MapWorld.transferPoint(garden, 31, 0, false, roof::equals));
        assertNull(MapWorld.transferPoint(garden, 31, 0, true, roof::equals));
        assertEquals(at(63, 1), MapWorld.transferPoint(garden, 31, 0, false, p -> false));
        assertEquals(at(61, 1), MapWorld.transferPoint(garden, 30, 0, false, p -> true));
        tops[31] = 67;
        assertEquals(at(63, 1).add(0, 4, 0), MapWorld.transferPoint(garden, 31, 0, false, p -> false));
        assertNull(MapWorld.transferPoint(garden, 31, 0, true, p -> false));
    }

    @Test void twoBlockDropStillTouchesTheFloorButHighFlightDoesNot() {
        assertTrue(CellPath.nearFloor(64, 63));
        assertTrue(CellPath.nearFloor(66, 63));
        assertFalse(CellPath.nearFloor(66.5, 63));
        assertFalse(CellPath.nearFloor(64, MapLayout.NO_TOP));
        assertFalse(CellPath.nearFloor(64, 65));
    }
}
