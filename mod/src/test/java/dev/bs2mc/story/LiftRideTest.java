package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.data.RObject;
import dev.bs2mc.map.MapLayout;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Play the original commands. Each step here completes immediately instead of sending player packets. */
class LiftRideTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private LiftRide ride;
    private int map, platform, destination;

    @BeforeEach void game() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    @AfterEach void clear() { EventMotion.reset(); }
    @Override public StoryState state() { return state; }
    @Override public int currentMap() { return map; }
    @Override public void transfer(int dest, int x, int y, int dir) { destination = dest; }
    @Override public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {
        fail(text);
    }

    @Override public BooleanSupplier route(int target, RObject route, int on, int event) {
        for (Object command : route.list("list")) {
            int dy = switch (((RObject) command).i("code")) { case 1 -> 1; case 4 -> -1; default -> 0; };
            if (target < 0) ride = ride.step(dy);
            else platform += dy;
        }
        assertTrue(target >= 0 || platform == ride.row());
        return () -> true;
    }

    private void run(int id) {
        var event = StoryData.event(map, id);
        var page = state.page(map, event);
        var start = LiftRide.board(map, event);
        if (start != null) {
            ride = start;
            platform = start.row();
        }
        var scene = new Interpreter(this, map, id, page.list());
        for (int tick = 0; tick < 1500 && scene.running(); tick++) scene.tick();
        assertFalse(scene.running(), scene::where);
    }

    @Test void bothDirectionsFinishOnTheOppositeTrigger() {
        for (int id : List.of(55, 10, 23, 129)) {
            map = id;
            state.setSw(10, true);
            state.setSw(9, false);
            state.setSw(14, false);
            run(3);
            var arrival = LiftRide.board(map, StoryData.event(map, 4));
            assertEquals(arrival, ride);
            assertTrue(state.sw(9));
            assertFalse(state.sw(10));
            run(4);
            assertEquals(LiftRide.board(map, StoryData.event(map, 3)), ride);
            assertFalse(state.sw(9));
            assertTrue(state.sw(10));
        }
        assertNull(LiftRide.board(55, StoryData.event(55, 5)));
        assertNull(LiftRide.board(52, StoryData.event(52, 4)));
    }

    @Test void interruptionSurvivesReloadAndDoesNotRepeat() {
        map = 23;
        state.setSw(9, true);
        state.setSw(14, true);
        run(4);
        assertEquals(new LiftRide(23, 33, 57), ride);
        var codec = StoryState.TYPE.codecFactory().create(null);
        state = codec.parse(NbtOps.INSTANCE, codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow()).getOrThrow();
        assertTrue(LiftRide.interrupted(map, state));
        assertEquals(ride, LiftRide.midpoint(state));
        assertArrayEquals(new int[] {33, 58}, EventMotion.cell(23, 5));
        run(8); // parallel page
        assertTrue(state.sw(443));
        run(8); // autorun
        assertEquals(77, ride.row());
        assertTrue(state.sw(444));
        assertFalse(LiftRide.interrupted(map, state));
        run(3);
        run(4);
        assertEquals(77, ride.row());
    }

    @Test void fallingLiftReversesBeforeTransfer() {
        map = 330;
        run(3);
        assertEquals(new LiftRide(330, 33, 55), ride);
        assertEquals(348, destination);
    }

    @Test void coldLoginRestoresThePlatformFloorWithoutTakingAnExit() {
        for (int id : List.of(10, 23, 55, 129)) {
            var lower = StoryData.event(id, 3);
            var upper = StoryData.event(id, 4);
            for (var end : List.of(lower, upper)) {
                state.setSw(9, end == upper);
                state.setSw(10, end == lower);
                for (int y = upper.y(); y <= lower.y(); y++)
                    assertEquals(end.y(), LiftRide.landing(id, end.x(), y, state));
            }
            state.setSw(10, true);
            for (var end : List.of(lower, upper))
                assertEquals(end.y(), LiftRide.landing(id, end.x(), end.y(), state));
            assertEquals(-1, LiftRide.landing(id, lower.x() + 1, 45, state));
            assertEquals(-1, LiftRide.landing(id, lower.x(), 78, state));
        }
        state.setSw(442, true);
        assertEquals(57, LiftRide.landing(23, 33, 57, state));
        assertEquals(77, LiftRide.landing(330, 33, 9, state));
        assertEquals(77, LiftRide.landing(330, 33, 55, state));
        assertEquals(-1, LiftRide.landing(330, 33, 93, state));
        assertEquals(-1, LiftRide.landing(52, 33, 55, state));
    }

    @Test void dashAndHeldForwardCannotChangeTheBoardingRow() {
        int[] tops = new int[40 * 100];
        Arrays.fill(tops, MapLayout.NO_TOP);
        for (int y = 8; y <= 77; y++) tops[13 + y * 40] = 63 + 2 * (77 - y);
        var m = new MapLayout(55, 0, 100, 64, -200, 40, 100, new int[0], tops, new int[0], true);
        var cab = LiftRide.board(55, StoryData.event(55, 3));
        for (int y = 77; y >= 8; y--) {
            for (int index = 0; index < 4; index++) {
                var seat = cab.seat(m, index, 4);
                for (int other = 0; other < index; other++) assertTrue(seat.distanceTo(cab.seat(m, other, 4)) > 2.0 / 3);
                assertEquals(13, m.cellX((int) Math.floor(seat.x)));
                assertEquals(y, m.cellY((int) Math.floor(seat.z)));
                assertEquals(m.top(13, y) + 1, seat.y);
            }
            assertTrue(cab.seat(m, 0, 2).distanceTo(cab.seat(m, 1, 2)) > 0.6);
            cab = cab.step(-1);
        }
        assertNull(cab.seat(m, 0, 1));
    }
}
