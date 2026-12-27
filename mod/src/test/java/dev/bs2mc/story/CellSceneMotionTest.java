package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.data.RObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CellSceneMotionTest implements Interpreter.Host {
    private StoryState state = new StoryState();
    private int x=28, y=19; // 180/e10p1 #128
    private List<String> replies;

    public StoryState state() { return state; }
    public int currentMap() { return 261; }
    public void transfer(int dest, int x, int y, int dir) { assertEquals(261, dest); this.x=x; this.y=y; }
    public void message(String face, int i, int pos, String line, List<String> choices, int cancel) { replies = choices; }
    public void placeEvent(int id, int x, int y, int dir, int map) {
        var e = StoryData.event(map,id);
        EventMotion.place(map,e,state.page(map,e),x,y,dir);
    }
    public BooleanSupplier route(int target, RObject r, int on, int event) {
        if (target < 0) {
            for (Object o : r.list("list")) switch (((RObject)o).i("code")) {
                case 1 -> y++;
                case 2 -> x--;
                case 0,16,37,38 -> {}
                default -> fail("unexpected hero step");
            }
            return null;
        }
        var e = StoryData.event(on, target == 0 ? event : target);
        return EventMotion.start(on,e,state.page(on,e),r);
    }
    private EventMotion.State actor(int id) {
        var e = StoryData.event(261,id);
        return EventMotion.of(261,e,state.page(261,e));
    }
    @AfterEach void reset() { EventMotion.reset(); }

    private record Pose(int x, int y, int dir, boolean through, boolean transparent, String graphic, int index) {
        Pose(EventMotion.State s) {
            this(s.cellX(), s.cellY(), s.dir, s.through, s.transparent, s.graphic, s.graphicIndex);
        }
    }

    @ParameterizedTest @CsvSource({"0,false,false", "1,false,false", "2,false,false",
            "0,true,false", "1,true,true", "2,true,false", "2,true,true", "-1,true,true", "-1,true,false"})
    void runScenesWithTheActualNpcRoutes(int choice, boolean restart, boolean skipScene) {
        Assumptions.assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        state.setSw(611,true);
        state.setSw(470, choice >= 0);
        state.setSw(20, skipScene);
        var in = new Interpreter(this,261,15,StoryData.event(261,15).pages().getFirst().list());
        state.beginPrologue(in,0);
        boolean seen=false;
        for (int t=0;t<1800 && in.running();t++) {
            EventMotion.tick(261,state,List.of(new int[]{x,y}));
            for (int id : new int[]{13,16,17}) assertEquals(0,actor(id).blocked, "event " + id + " at " + in.where());
            in.tick();
            state.checkpointPrologue(in);
            if (!in.awaiting()) continue;
            if (replies.size() == 3) {
                seen = true;
                assertNotNull(actor(17).graphic);
                assertEquals(28, actor(16).cellX());
            }
            if (restart && actor(16).route == null && actor(17).route == null) {
                Pose first = new Pose(actor(16)), second = new Pose(actor(17));
                var codec = StoryState.TYPE.codecFactory().create(null);
                state = codec.parse(NbtOps.INSTANCE, codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow()).getOrThrow();
                EventMotion.reset();
                in = state.prologue().resume(this);
                assertNotNull(in);
                in.tick();
                assertEquals(first, new Pose(actor(16)), in::where);
                assertEquals(second, new Pose(actor(17)), in::where);
            }
            in.answer(switch(replies.size()) { case 4 -> 2; case 3 -> choice; default -> 0; });
            state.checkpointPrologue(in);
        }
        assertEquals(choice >= 0, seen);
        assertFalse(in.running(),in::where);
        assertTrue(state.sw(613));
        assertEquals(choice==2,state.sw(614));
        assertEquals(28,x);
        assertEquals(19,y);
    }
}
