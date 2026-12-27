package dev.bs2mc.story;

import dev.bs2mc.map.MapLayout;
import dev.bs2mc.map.PartyPosition;
import dev.bs2mc.rpg.Hero;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Party recovery in an isolated GameTestServer batch. The test level substitutes for Wonderland. */
public final class PartyWipeGameTest {
    private PartyWipeGameTest() {}

    /** A guest missed a rest, and rejoins after the host has left the place where they rested. */
    public static void offlineRest(GameTestHelper helper, ServerPlayer leader, ServerPlayer guest) {
        var level = helper.getLevel();
        var storage = level.getServer().overworld().getDataStorage();
        var oldRest = PartyDeath.Rest.get(level.getServer());
        try {
            var rest = new PartyDeath.Rest();
            storage.set(PartyDeath.Rest.TYPE, rest);
            BlockPos camp = helper.absolutePos(new BlockPos(1, 2, 1));
            int x = camp.getX() - 1, z = camp.getZ() - 1, floor = camp.getY() - 1;
            var campMap = new MapLayout(9101, 0, x, floor, z, 2, 2, new int[12], new int[] {floor, floor, floor, floor}, new int[0], false);
            var nextMap = new MapLayout(9102, 0, x + 8, floor, z, 2, 2, new int[12], new int[] {floor, floor, floor, floor}, new int[0], false);
            var maps = List.of(campMap, nextMap);
            var codec = PartyPosition.TYPE.codecFactory().create(level);
            var position = codec.parse(NbtOps.INSTANCE, new CompoundTag()).getOrThrow();
            Vec3 campFeet = Vec3.atBottomCenterOf(camp);
            BlockPos other = camp.offset(8, 0, 0);
            Vec3 otherFeet = new Vec3(other.getX(), other.getY(), other.getZ());
            level.setBlock(camp.below(), Blocks.STONE.defaultBlockState(), 3);
            level.setBlock(other.below(), Blocks.STONE.defaultBlockState(), 3);

            // The new rest was saved while this guest's only saved coordinates were above the floor.
            leader.teleportTo(campFeet.x, campFeet.y, campFeet.z);
            leader.setYRot(90);
            PartyDeath.rested(leader);
            var serializedRest = PartyDeath.Rest.TYPE.codecFactory().create(level);
            storage.set(PartyDeath.Rest.TYPE,
                    serializedRest.parse(NbtOps.INSTANCE, serializedRest.encodeStart(NbtOps.INSTANCE, rest).getOrThrow()).getOrThrow());
            position.remember(campMap, 1, 0, 0);
            leader.teleportTo(camp.getX() + 2.5, camp.getY(), campFeet.z);
            makeReturningGhost(guest, camp);
            boolean landed = position.restore(guest, level, maps, 0);
            PartyDeath.loggedIn(guest, landed);
            helper.assertTrue(landed && guest.position().equals(campFeet) && guest.getYRot() == 90 && !PartyDeath.ghost(guest),
                    "returning ghost followed the host instead of keeping the recorded resting point");

            // Legacy worlds can have a rest but no recorded party arrival and nobody on either map.
            leader.teleportTo(camp.getX() + 18, camp.getY(), camp.getZ());
            var legacy = codec.parse(NbtOps.INSTANCE, new CompoundTag()).getOrThrow();
            makeReturningGhost(guest, camp);
            helper.assertTrue(legacy.restore(guest, level, maps, 0) && guest.position().equals(campFeet),
                    "legacy world left the returning ghost in mid-air");

            // Arena recovery and a later group transfer both take priority over an old rest on another map.
            makeReturningGhost(guest, camp);
            leader.teleportTo(otherFeet.x, otherFeet.y, otherFeet.z);
            helper.assertTrue(position.restore(guest, level, maps, nextMap.mapId()) && guest.position().equals(otherFeet),
                    "the last rest pulled a returning guest out of the arena");
            position.remember(nextMap, 0, 0, 180);
            makeReturningGhost(guest, camp);
            helper.assertTrue(position.restore(guest, level, maps, 0) && guest.position().equals(otherFeet),
                    "returning guest left the party's current map");

            // If all candidates are blocked, retain the ghost state and the unconsumed opportunity to revive.
            leader.teleportTo(camp.getX() + 18, camp.getY(), camp.getZ());
            position.remember(campMap, 0, 0, 180);
            level.setBlock(camp, Blocks.STONE.defaultBlockState(), 3);
            level.setBlock(camp.west(), Blocks.STONE.defaultBlockState(), 3);
            makeReturningGhost(guest, camp);
            landed = position.restore(guest, level, maps, 0);
            PartyDeath.loggedIn(guest, landed);
            helper.assertTrue(!landed && guest.isSpectator() && PartyDeath.revivalDue(guest),
                    "revived a player at a blocked destination");
        } finally {
            storage.set(PartyDeath.Rest.TYPE, oldRest);
        }
        helper.succeed();
    }

    private static void makeReturningGhost(ServerPlayer guest, BlockPos camp) {
        guest.setGameMode(GameType.SPECTATOR);
        guest.getPersistentData().putInt("bs2mc_ghost", GameType.ADVENTURE.getId());
        guest.getPersistentData().putLong("bs2mc_fallen_at", 0);
        guest.teleportTo(camp.getX(), camp.getY() + 8, camp.getZ());
    }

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
            SoulNamesGameTest.saved(helper, (CompoundTag) stains, leader, guest);
            storage.set(PartyDeath.Stains.TYPE, stainsCodec.parse(NbtOps.INSTANCE, stains).getOrThrow());
            PartyDeath.loggedIn(guest, false);
            PartyDeath.loggedIn(leader, false);
            for (int i = 0; i < PartyDeath.WIPE_TICKS; i++) PartyDeath.tick(server);
            helper.assertTrue(PartyDeath.wipePending() && guest.isSpectator() && leader.isSpectator(), "early revival");
            helper.assertTrue(PartyDeath.Rest.get(server).awaitingFadeIn(null), "showed the arena during the countdown");
            PartyDeath.tick(server);
            helper.assertTrue(!PartyDeath.wipePending() && StoryRunner.busy() && !guest.isSpectator() && !leader.isSpectator(),
                    "wipe did not revive both players and queue CE11");
            PartyDeath.Stains.tick(server);
            helper.assertTrue(Hero.of(leader).gold() == 0 && Hero.of(guest).gold() == 0, "free souls before the transfer");

            // GameTestServer has no Wonderland party for StoryRunner.tick. Drive the real CE11 through its host hook.
            var host = new Interpreter.Host() {
                int returns, heals, prompts;
                boolean revealed;
                public void screen(String op, int[] args, String name) {
                    if (op.equals("fade") && args[0] == 255) revealed = true;
                }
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
                if (host.revealed) helper.assertTrue(!checkpoint.awaitingFadeIn(null), "repeated a completed fade-in");
                // Restart with the death message open, after the death counter and after the transfer.
                if ((reloads == 0 && event.awaiting()) || (reloads == 1 && state.var(39) == 1)
                        || (reloads == 2 && host.returns == 1)) {
                    reloads++;
                    var data = restCodec.encodeStart(NbtOps.INSTANCE, checkpoint).getOrThrow();
                    StoryRunner.reset();
                    PartyDeath.reset();
                    storage.set(PartyDeath.Rest.TYPE, restCodec.parse(NbtOps.INSTANCE, data).getOrThrow());
                    PartyDeath.loggedIn(guest, false);
                    PartyDeath.loggedIn(leader, false);
                    helper.assertTrue(!PartyDeath.wipePending() && StoryRunner.busy(), "CE11 lost on restart");
                    event = new Interpreter(host, 51, 0, commands);
                    helper.assertTrue(PartyDeath.Rest.get(server).restore(event), "CE11 cursor rejected");
                    if (reloads == 1) helper.assertTrue(PartyDeath.Rest.get(server).awaitingFadeIn(null),
                            "returned to the old map behind the death message");
                } else if (event.awaiting()) event.answer(0);
            }
            StoryRunner.reset();
            PartyDeath.loggedIn(leader, false);
            helper.assertTrue(!event.running() && !StoryRunner.busy() && reloads == 3 && host.prompts == 2 && host.heals == 1
                    && host.returns == 1 && state.var(39) == 1 && state.var(31) == 1 && state.count('i', 17) == 1
                    && state.count('g', 0) == 37, "wrong CE11 effects or duplicate return");
            helper.assertTrue(!PartyDeath.Rest.get(server).awaitingFadeIn(null), "arrival stayed black");
            firstVisitAndScriptedLoss(helper, commands);
            SoulNamesGameTest.show(helper, leader, guest, stain);
            for (var p : List.of(leader, guest))
                helper.assertTrue(p.blockPosition().equals(rest) && p.getYRot() == 90 && !PartyDeath.ghost(p),
                        "player missed saved party rest");
            PartyDeath.Stains.tick(server);
            leader.teleportTo(stain.x, stain.y, stain.z);
            guest.teleportTo(stain.x, stain.y, stain.z);
            PartyDeath.Stains.tick(server);
            PartyDeath.Stains.tick(server);
            helper.assertTrue(Hero.of(leader).gold() == 41 && Hero.of(guest).gold() == 0, "wrong owner or duplicate pickup");
            SoulNamesGameTest.collect(helper, guest, stain);
            endingLoss(helper);
            SecondLossGameTest.run(helper, leader, guest);
        } finally {
            PartyDeath.reset();
            StoryRunner.reset();
            storage.set(PartyPosition.TYPE, oldPosition);
            storage.set(PartyDeath.Rest.TYPE, oldRest);
            storage.set(PartyDeath.Stains.TYPE, oldStains);
            storage.set(StoryState.TYPE, oldStory);
        }
    }

    // PartyDeath.tick is the last story-related callback in the server tick. A save is
    // possible after both readers are revived but before StoryRunner.tick runs again.
    private static void endingLoss(GameTestHelper h) {
        var level = h.getLevel();
        var server = level.getServer();
        var story = new StoryState();
        server.overworld().getDataStorage().set(StoryState.TYPE, story);
        story.setVar(8, 1);
        story.setVar(38, 80);
        var list = StoryData.event(175, 6).pages().getFirst().list();
        var at = new BattleCheckpoint.Cursor(22, BattleCheckpoint.Cursor.layout(list), java.util.Map.of(), java.util.Map.of());
        story.setBattle(new BattleCheckpoint(175, 175, 6, 0, 309, List.of(at), -1, -1,
                List.of(), List.of(), List.of()));
        StoryRunner.settleDefeat(server);
        var codec = StoryState.TYPE.codecFactory().create(level);
        var saved = codec.parse(NbtOps.INSTANCE, codec.encodeStart(NbtOps.INSTANCE, story).getOrThrow()).getOrThrow();
        var branch = saved.afterBattle();
        h.assertTrue(saved.battle() == null && branch != null, "revival saved T309 again instead of its ending");
        var host = new Interpreter.Host() {
            int visits;
            public StoryState state() { return saved; }
            public int currentMap() { return visits == 0 ? 175 : 121; }
            public void message(String face, int index, int position, String text, List<String> options, int cancel) {
                h.assertTrue(options.isEmpty(), "lost to Dinah but received her victory choice");
            }
            public void transfer(int map, int x, int y, int dir) {
                h.assertTrue(map == 121 && x == 14 && y == 13, "T309 loss did not lead to the credits");
                visits++;
            }
        };
        var event = Interpreter.resumeOutcome(host, branch, branch.root());
        h.assertTrue(event != null, "a different reader could not take over the loss");
        for (int tick = 0; tick < 1000 && event.running(); tick++) {
            event.tick();
            if (event.awaiting()) event.answer(0);
            saved.checkpointOutcome(event);
        }
        h.assertTrue(!saved.pendingEncounter() && saved.sw(509) && !saved.sw(505) && host.visits == 1,
                "scripted loss did not finish ending C exactly once");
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
                if (loss.awaiting()) helper.assertTrue(new PartyDeath.Rest().awaitingFadeIn(loss.checkpoint(51, 0, 0)),
                        "ignored a nested death message");
                if (loss.awaiting()) loss.answer(0);
            }
            helper.assertTrue(!loss.running() && host.destination == 1 && host.transfers == 2
                    && host.story.count('g', 0) == (free ? 23 : 0), "scripted loss or no-penalty mode changed");
        }
    }
}
