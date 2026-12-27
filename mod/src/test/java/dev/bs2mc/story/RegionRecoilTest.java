package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.data.RObject;
import dev.bs2mc.map.MapLayout;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RegionRecoilTest implements Interpreter.Host {
    private static final UUID A = new UUID(0, 1), B = new UUID(0, 2);
    private final StoryState state = new StoryState();
    private final PendingCommons queue = new PendingCommons();
    private final MapLayout floor = layout(147);
    private RObject move;

    private static MapLayout layout(int id) {
        return new MapLayout(id, 0, 0, 0, 0, 70, 70, new int[0], new int[4900], new int[0], true);
    }

    @BeforeEach void requireData() {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    public StoryState state() { return state; }
    public int currentMap() { return 147; }
    public void transfer(int dest, int x, int y, int dir) { fail("unexpected transfer"); }
    public void message(String f, int i, int pos, String t, List<String> opts, int cancel) { fail("unexpected message"); }
    public Interpreter.Battle battle(int troop, boolean escape, boolean lose, boolean boss, int on, int event) {
        throw new AssertionError("unexpected battle " + troop);
    }
    public BooleanSupplier route(int target, RObject route, int on, int id) {
        assertEquals(-1, target);
        assertNull(move);
        move = route;
        return () -> true;
    }

    private void runFire() {
        move = null;
        var ce = new Interpreter(this, 147, 0, StoryData.common(70).list());
        for (int tick = 0; tick < 100 && ce.running(); tick++) ce.tick();
        assertFalse(ce.running(), ce::where);
    }

    @ParameterizedTest @CsvSource({"40,32,40,33", "51,44,51,45", "52,44,52,43", "53,44,52,45"})
    void fireReturnsToTheApproachCellUntilTheBarrierIsRemoved(int x, int y, int fromX, int fromY) {
        var entry = new PendingCommons.Entry(147, x, y, fromX, fromY, A);
        assertTrue(queue.region(70, A, entry));
        var pending = queue.poll();
        assertEquals(entry, pending.entry());
        runFire();
        assertNotNull(move);
        assertSame(move, entry.recoilRoute());
        var step = PlayerRoute.returnStep(entry, floor, A, x, y);
        assertEquals(List.of(fromX, fromY), List.of(x + step.dx(), y + step.dy()));
        state.setSw(95, true);
        runFire();
        assertNull(move);
    }

    @Test void onlyTheEntrantOnTheOriginalTileMoves() {
        var entry = new PendingCommons.Entry(147, 40, 32, 40, 33, A);
        assertNull(PlayerRoute.returnStep(entry, floor, B, 40, 32));
        assertNull(PlayerRoute.returnStep(entry, layout(148), A, 40, 32));
        assertNull(PlayerRoute.returnStep(entry, floor, A, 40, 31));
        assertNull(PlayerRoute.returnStep(new PendingCommons.Entry(147, 40, 32, 40, 32, A), floor, A, 40, 32));
        assertNull(PlayerRoute.returnStep(new PendingCommons.Entry(147, 40, 32, 40, 38, A), floor, A, 40, 32));
        floor.tops()[40 + 33 * 70] = MapLayout.NO_TOP;
        assertNull(PlayerRoute.returnStep(entry, floor, A, 40, 32));
    }

    @Test void simultaneousEntriesAreIndependentButTheNeighboringRegionStillRunsOnce() {
        var first = new PendingCommons.Entry(147, 40, 32, 40, 33, A);
        var second = new PendingCommons.Entry(147, 52, 44, 52, 45, B);
        assertTrue(queue.region(70, A, first));
        assertFalse(queue.region(70, A, first));
        assertTrue(queue.region(70, B, second));
        assertEquals(first, queue.poll().entry());
        assertEquals(second, queue.poll().entry());
        assertTrue(queue.region(69, A, new PendingCommons.Entry(147, 10, 33, 10, 32, A)));
        assertFalse(queue.region(69, B, new PendingCommons.Entry(147, 11, 33, 11, 32, B)));
        assertNull(queue.poll().entry());
    }
}
