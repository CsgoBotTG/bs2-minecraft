package dev.bs2mc.story;

import dev.bs2mc.data.RObject;
import dev.bs2mc.map.MapLayout;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;

/** Drive the real 330/e3 player and platform routes on the test level. Only record the final transfer. */
public final class LiftRideGameTest {
    private LiftRideGameTest() {}

    public static void run(GameTestHelper h, ServerPlayer player, MapLayout map) {
        var state = new StoryState();
        var event = StoryData.event(330, 3);
        var platform = StoryData.event(330, 2);
        var motion = EventMotion.of(330, platform, state.page(330, platform));
        class Host implements Interpreter.Host {
            int destination;
            boolean falling;
            @Override public StoryState state() { return state; }
            @Override public int currentMap() { return 330; }
            @Override public void transfer(int dest, int x, int y, int dir) { destination = dest; }
            @Override public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {
                h.fail("unexpected lift message");
            }
            @Override public BooleanSupplier route(int target, RObject route, int on, int id) {
                if (target == 2) return EventMotion.start(330, platform, state.page(330, platform), route);
                if (!route.b("wait")) {
                    h.assertTrue(map.cellY(player.getBlockZ()) == 9 && motion.y == 10, "missed the reversal");
                    falling = true;
                } else if (falling) {
                    h.assertTrue(!PlayerRoute.active() && map.cellY(player.getBlockZ()) == 55 && motion.y == 56,
                            "330/e3 #276 interrupted the 46-step fall");
                }
                return PlayerRoute.start(h.getLevel().getServer(), on, route, id);
            }
        }
        var host = new Host();
        var scene = new Interpreter(host, 330, 3, state.page(330, event).list());
        PlayerRoute.board(330, event);
        try {
            boolean paused = false;
            for (int tick = 0; tick < 600 && scene.running(); tick++) {
                if (host.falling && !paused) {
                    for (int i = 0; i < 150; i++) {
                        PlayerRoute.tick(h.getLevel(), map, List.of());
                        EventMotion.tick(330, state, List.of());
                    }
                    h.assertTrue(PlayerRoute.active() && motion.y == 10, "consumed the route with no passengers");
                    paused = true;
                }
                PlayerRoute.tick(h.getLevel(), map, List.of(player));
                scene.tick();
                EventMotion.tick(330, state, List.of(new int[]{33, map.cellY(player.getBlockZ())}));
            }
            h.assertTrue(paused && !scene.running() && host.destination == 348, "missing lift transfer");
        } finally {
            PlayerRoute.reset();
            EventMotion.forget(330);
        }
    }
}
