package dev.bs2mc.story;

import dev.bs2mc.rpg.Hero;
import java.util.List;
import java.util.Map;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerPlayer;

/** Recover the already decided second 175/e6 battle at zero SEN, then process 353. */
final class SecondLossGameTest {
    static void run(GameTestHelper h, ServerPlayer leader, ServerPlayer guest) {
        var level = h.getLevel();
        var server = level.getServer();
        var storage = server.overworld().getDataStorage();
        var codec = StoryState.TYPE.codecFactory().create(level);
        var stains = PartyDeath.Stains.TYPE.codecFactory().create(level);
        for (int page = 0; page < 3; page++) {
            StoryRunner.reset();
            PartyDeath.reset();
            storage.set(PartyDeath.Rest.TYPE, new PartyDeath.Rest());
            storage.set(PartyDeath.Stains.TYPE, new PartyDeath.Stains());
            var story = new StoryState();
            storage.set(StoryState.TYPE, story);
            story.setVar(8, page + 1);
            story.setVar(38, 0);
            story.setSw(505, true);
            // Both players have already paid on death, and the party has been raised for 603.
            for (var p : List.of(leader, guest)) {
                int gold = p == leader ? 41 : 73;
                Hero.addGold(p, gold - Hero.of(p).gold());
                h.assertTrue(PartyDeath.Stains.drop(p) == gold, "missing original stain");
            }
            var before = stains.encodeStart(NbtOps.INSTANCE, PartyDeath.Stains.get(server)).getOrThrow();
            var commands = StoryData.event(175, 6).pages().get(page).list();
            int troop = 310 + page;
            int index = 0;
            while (index < commands.size() && !(commands.get(index).code() == 301 && commands.get(index).i(1) == troop)) index++;
            var cursor = new BattleCheckpoint.Cursor(index, BattleCheckpoint.Cursor.layout(commands), Map.of(0, 0), Map.of());
            story.setBattle(new BattleCheckpoint(175, 175, 6, page, troop, List.of(cursor), -1, -1,
                    List.of(), List.of(), List.of()));
            StoryRunner.settleDefeat(server);
            var saved = codec.parse(NbtOps.INSTANCE, codec.encodeStart(NbtOps.INSTANCE, story).getOrThrow()).getOrThrow();
            StoryRunner.reset();
            storage.set(StoryState.TYPE, saved);
            storage.set(PartyDeath.Stains.TYPE, stains.parse(NbtOps.INSTANCE, before).getOrThrow());
            var host = new Interpreter.Host() {
                int gameOvers, paidLosses;
                public StoryState state() { return StoryState.get(server); }
                public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {}
                public void transfer(int map, int x, int y, int dir) { h.assertTrue(false, "unexpected transfer"); }
                public void gameOver() { gameOvers++; PartyDeath.gameOver(server); }
                @Override public void gameOverAfterLoss() { paidLosses++; PartyDeath.gameOverAfterLoss(server); }
            };
            var branch = saved.afterBattle();
            h.assertTrue(branch != null && branch.troop() == troop, "lost defeat checkpoint");
            var event = Interpreter.resumeOutcome(host, branch, commands);
            h.assertTrue(event != null, "could not resume loss");
            event.tick();
            h.assertTrue(event.awaiting(), "lost defeat message");
            event.answer(0);
            saved.checkpointOutcome(event);
            var next = codec.parse(NbtOps.INSTANCE, codec.encodeStart(NbtOps.INSTANCE, saved).getOrThrow()).getOrThrow();
            storage.set(StoryState.TYPE, next);
            var ending = next.afterBattle();
            h.assertTrue(commands.get(ending.frames().getFirst().index()).code() == 353, "expected game over");
            event = Interpreter.resumeOutcome(host, ending, commands);
            event.tick();
            next.checkpointOutcome(event);
            h.assertTrue(host.gameOvers == 0 && host.paidLosses == 1 && !event.running() && !next.pendingEncounter(),
                    "expected a single already-paid loss on T" + troop);
            var after = stains.encodeStart(NbtOps.INSTANCE, PartyDeath.Stains.get(server)).getOrThrow();
            h.assertTrue(before.equals(after), "353 erased a stain on T" + troop);
            for (var p : List.of(leader, guest))
                h.assertTrue(!PartyDeath.downed(p) && !PartyDeath.ghost(p) && Hero.of(p).gold() == 0, "353 charged twice");
            h.assertTrue(!PartyDeath.wipePending() && PartyDeath.Rest.get(server).awaitingFadeIn(null)
                    && StoryRunner.busy(), "353 did not queue CE11 on T" + troop);

            // Isolated GameTestServer has no Wonderland party. A standalone 353 must still use
            // its ordinary callback, even at 175/e6 with S505 set and the last stains still present.
            StoryRunner.reset();
            var ordinary = new Interpreter(host, 175, 6, List.of(new StoryData.Cmd(353, 0, List.of())));
            ordinary.tick();
            h.assertTrue(!ordinary.running() && host.gameOvers == 1 && host.paidLosses == 1,
                    "suppressed an unrelated game over");
        }
    }
}
