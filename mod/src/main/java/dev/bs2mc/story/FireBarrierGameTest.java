package dev.bs2mc.story;

import dev.bs2mc.data.RObject;
import dev.bs2mc.map.MapLayout;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** On 147 the player can back or strafe into the fire. CE70 must repel toward the approach. */
public final class FireBarrierGameTest {
    private FireBarrierGameTest() {}

    public static void run(GameTestHelper h, ServerPlayer player, MapLayout map) {
        var common = StoryData.common(70);
        var queue = new PendingCommons();
        var id = player.getUUID();
        var state = new StoryState();
        var start = new Vec3(map.ox() + 81, map.top(40, 32) + 1, map.oz() + 65);
        var old = player.position();
        float yaw = player.getYRot(), pitch = player.getXRot();
        try {
            for (int direction : new int[] {0, 90, -90, 180}) {
                for (boolean open : new boolean[] {false, true}) {
                    state.setSw(95, open);
                    player.snapTo(start, direction, 0);
                    queue.region(70, id, new PendingCommons.Entry(147, 40, 32, 40, 33, id));
                    var request = queue.poll();
                    var host = new Interpreter.Host() {
                        public StoryState state() { return state; }
                        public int currentMap() { return 147; }
                        public void transfer(int dest, int x, int y, int dir) { h.fail("CE70 transfer"); }
                        public void message(String name, int i, int pos, String text, List<String> options, int cancel) {
                            h.fail("CE70 message");
                        }
                        public BooleanSupplier route(int target, RObject r, int on, int event) {
                            return PlayerRoute.start(h.getLevel().getServer(), on, r, event, request.entry());
                        }
                    };
                    var in = new Interpreter(host, 147, 0, common.list());
                    for (int tick = 0; in.running() && tick < 30; tick++) {
                        in.tick();
                        PlayerRoute.tick(h.getLevel(), map, List.of(player));
                    }
                    h.assertFalse(in.running(), "CE70 stalled, yaw " + direction);
                    h.assertTrue(map.cellX(player.getBlockX()) == 40 && map.cellY(player.getBlockZ()) == (open ? 32 : 33),
                            "CE70 crossed the fire, yaw " + direction + " S95=" + open);
                }
            }
        } finally {
            PlayerRoute.reset();
            player.snapTo(old, yaw, pitch);
        }
    }
}
