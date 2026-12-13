package dev.bs2mc.story;

import dev.bs2mc.map.PartyPosition;
import dev.bs2mc.rpg.Hero;
import java.util.List;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerPlayer;

/** A20. Separate GameTestServer batch only. The test level substitutes for Wonderland. */
public final class PartyWipeGameTest {
    private PartyWipeGameTest() {}

    public static void run(GameTestHelper helper, ServerPlayer leader, ServerPlayer guest) {
        var level = helper.getLevel();
        var server = level.getServer();
        helper.assertTrue(server instanceof GameTestServer && !StoryRunner.busy()
                && server.getPlayerList().getPlayers().size() == 2, "unexpected party or active scene");
        var storage = server.overworld().getDataStorage();
        var oldRest = PartyDeath.Rest.get(server);
        var oldStains = PartyDeath.Stains.get(server);
        var oldStory = StoryState.get(server);
        var oldPosition = PartyPosition.get(server);
        try {
            var state = new StoryState();
            storage.set(StoryState.TYPE, state);
            storage.set(PartyDeath.Rest.TYPE, new PartyDeath.Rest());
            storage.set(PartyDeath.Stains.TYPE, new PartyDeath.Stains());
            storage.set(PartyPosition.TYPE, PartyPosition.TYPE.factory().create(level));

            // The party rested in the Library. Fast travel to map 1 only changed CE2's coordinates.
            leader.setYRot(90);
            PartyDeath.rested(leader);
            var rest = leader.blockPosition();
            state.setSw(28, true);
            state.setVar(29, 20);
            state.setVar(30, 59);
            state.setVar(31, 1);
            leader.teleportTo(rest.getX() + 7, rest.getY(), rest.getZ());
            guest.teleportTo(rest.getX() + 12, rest.getY(), rest.getZ());
            var stain = leader.position();
            for (var p : List.of(leader, guest)) {
                int souls = p == leader ? 41 : 73;
                Hero.addGold(p, souls - Hero.of(p).gold());
                helper.assertTrue(PartyDeath.Stains.drop(p) == souls, "missing soul drop");
                p.getPersistentData().putInt("bs2mc_ghost", p.gameMode().getId());
                p.getPersistentData().putLong("bs2mc_fallen_at", 1);
            }

            // Recreate the save taken during the countdown and re-enter in reverse order.
            var restCodec = PartyDeath.Rest.TYPE.codecFactory().create(level);
            var saved = (CompoundTag) restCodec.encodeStart(NbtOps.INSTANCE, PartyDeath.Rest.get(server)).getOrThrow();
            saved.putBoolean("pendingWipe", true);
            storage.set(PartyDeath.Rest.TYPE, restCodec.parse(NbtOps.INSTANCE, saved).getOrThrow());
            var stainsCodec = PartyDeath.Stains.TYPE.codecFactory().create(level);
            var stains = stainsCodec.encodeStart(NbtOps.INSTANCE, PartyDeath.Stains.get(server)).getOrThrow();
            storage.set(PartyDeath.Stains.TYPE, stainsCodec.parse(NbtOps.INSTANCE, stains).getOrThrow());
            PartyDeath.loggedIn(guest);
            PartyDeath.loggedIn(leader);
            for (int i = 0; i < PartyDeath.WIPE_TICKS; i++) PartyDeath.tick(server);
            helper.assertTrue(PartyDeath.wipePending() && guest.isSpectator() && leader.isSpectator(), "early revival");
            PartyDeath.tick(server);
            helper.assertTrue(!PartyDeath.wipePending() && StoryRunner.busy() && !guest.isSpectator() && !leader.isSpectator(),
                    "wipe did not revive both players and queue CE11");
            PartyDeath.Stains.tick(server);
            helper.assertTrue(Hero.of(leader).gold() == 0 && Hero.of(guest).gold() == 0, "free souls before the transfer");

            // GameTestServer has no Wonderland party for StoryRunner.tick. Drive the real CE11 through its host hook.
            var host = new Interpreter.Host() {
                int returns, heals, prompts;
                public StoryState state() { return state; }
                public void message(String face, int index, int pos, String text, List<String> choices, int cancel) { prompts++; }
                public void recover(int id) { heals++; }
                public int gameData(int type, int a, int b, int map, int event) { return type == 7 && a == 2 ? 37 : 0; }
                public boolean chargeDeathGold() { return false; }
                public boolean returnToBonfire() {
                    returns++;
                    return PartyDeath.toRest(server);
                }
                public void transfer(int map, int x, int y, int dir) {
                    helper.assertTrue(false, "unexpected transfer to map " + map);
                }
            };
            var commands = StoryData.common(PartyDeath.DEATH_EVENT).list();
            var event = new Interpreter(host, 51, 0, commands);
            helper.assertTrue(PartyDeath.Rest.get(server).restore(event), "missing queued CE11");
            state.add('g', 0, 37); // the returning speaker's own souls must not pay for the wipe
            int reloads = 0;
            for (int n = 0; n < 500 && event.running(); n++) {
                event.tick();
                var checkpoint = PartyDeath.Rest.get(server);
                checkpoint.checkpoint(event);
                // Restart with the death message open, after the death counter and after the transfer.
                if ((reloads == 0 && event.awaiting()) || (reloads == 1 && state.var(39) == 1)
                        || (reloads == 2 && host.returns == 1)) {
                    reloads++;
                    var data = restCodec.encodeStart(NbtOps.INSTANCE, checkpoint).getOrThrow();
                    StoryRunner.reset();
                    PartyDeath.reset();
                    storage.set(PartyDeath.Rest.TYPE, restCodec.parse(NbtOps.INSTANCE, data).getOrThrow());
                    PartyDeath.loggedIn(guest);
                    PartyDeath.loggedIn(leader);
                    helper.assertTrue(!PartyDeath.wipePending() && StoryRunner.busy(), "CE11 lost on restart");
                    event = new Interpreter(host, 51, 0, commands);
                    helper.assertTrue(PartyDeath.Rest.get(server).restore(event), "CE11 cursor rejected");
                } else if (event.awaiting()) event.answer(0);
            }
            StoryRunner.reset();
            PartyDeath.loggedIn(leader);
            helper.assertTrue(!event.running() && !StoryRunner.busy() && reloads == 3 && host.prompts == 2 && host.heals == 1
                    && host.returns == 1 && state.var(39) == 1 && state.var(31) == 1 && state.count('i', 17) == 1
                    && state.count('g', 0) == 37, "wrong CE11 effects or duplicate return");
            firstVisitAndScriptedLoss(helper, commands);
            for (var p : List.of(leader, guest))
                helper.assertTrue(p.blockPosition().equals(rest) && p.getYRot() == 90 && !PartyDeath.ghost(p),
                        "player missed saved party rest");
            PartyDeath.Stains.tick(server);
            leader.teleportTo(stain.x, stain.y, stain.z);
            guest.teleportTo(stain.x, stain.y, stain.z);
            PartyDeath.Stains.tick(server);
            PartyDeath.Stains.tick(server);
            helper.assertTrue(Hero.of(leader).gold() == 41 && Hero.of(guest).gold() == 0, "wrong owner or duplicate pickup");
        } finally {
            PartyDeath.reset();
            StoryRunner.reset();
            storage.set(PartyPosition.TYPE, oldPosition);
            storage.set(PartyDeath.Rest.TYPE, oldRest);
            storage.set(PartyDeath.Stains.TYPE, oldStains);
            storage.set(StoryState.TYPE, oldStory);
        }
    }

    private static void firstVisitAndScriptedLoss(GameTestHelper helper, List<StoryData.Cmd> commands) {
        for (boolean free : new boolean[] {false, true}) {
            var host = new Interpreter.Host() {
                final StoryState story = new StoryState();
                int destination, transfers;
                public StoryState state() { return story; }
                public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {}
                public int gameData(int type, int a, int b, int map, int event) {
                    return type == 7 && a == 2 ? story.count('g', 0) : 0;
                }
                public boolean chargeDeathGold() { return !free; }
                public void transfer(int map, int x, int y, int dir) { destination = map; transfers++; }
            };
            var first = new Interpreter(host, 51, 0, commands);
            for (int i = 0; i < 100 && !first.awaiting(); i++) first.tick();
            var resumed = new Interpreter(host, 51, 0, commands);
            helper.assertTrue(first.awaiting() && resumed.restoreStack(first.cursors()), "first visit cannot resume");
            for (int i = 0; i < 500 && resumed.running(); i++) {
                resumed.tick();
                if (resumed.awaiting()) resumed.answer(0);
            }
            helper.assertTrue(!resumed.running() && host.destination == 101 && host.transfers == 1
                    && host.story.sw(28) && host.story.sw(127) && host.story.sw(128), "first visit bypassed");
            host.story.add('g', 0, 23);
            host.story.setVar(31, 1);
            // A direct 117 outside a 603 branch still needs to charge the speaker, unless the penalty is off.
            var loss = new Interpreter(host, 51, 13, List.of(new StoryData.Cmd(117, 0, List.of(11))));
            for (int i = 0; i < 500 && loss.running(); i++) {
                loss.tick();
                if (loss.awaiting()) loss.answer(0);
            }
            helper.assertTrue(!loss.running() && host.destination == 1 && host.transfers == 2
                    && host.story.count('g', 0) == (free ? 23 : 0), "scripted loss or no-penalty mode changed");
        }
    }
}
