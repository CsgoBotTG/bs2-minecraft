package dev.bs2mc.story;

import dev.bs2mc.rpg.Hero;
import java.util.List;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

/** Save and reload a fallen party's actual rewards, without opening a world or triggering CE11. */
public final class Walk2Stains5D {
    private Walk2Stains5D() {}

    public static void verify(GameTestHelper h, List<ServerPlayer> party) {
        var level = h.getLevel();
        var server = level.getServer();
        var storage = server.overworld().getDataStorage();
        var oldStains = PartyDeath.Stains.get(server);
        var oldRest = PartyDeath.Rest.get(server);
        try {
            var rest = new PartyDeath.Rest();
            storage.set(PartyDeath.Rest.TYPE, rest);
            storage.set(PartyDeath.Stains.TYPE, new PartyDeath.Stains());
            var origin = party.getFirst().position();
            for (int i = 0; i < party.size(); ++i) {
                var player = party.get(i);
                player.teleportTo(origin.x + 4 * i, origin.y, origin.z);
                h.assertTrue(PartyDeath.Stains.drop(player) == 676, "missing share on death");
                player.getPersistentData().putInt("bs2mc_ghost", GameType.ADVENTURE.getId());
                player.getPersistentData().putLong("bs2mc_fallen_at", 0);
                player.setGameMode(GameType.SPECTATOR);
            }
            var codec = PartyDeath.Stains.TYPE.codecFactory().create(level);
            var saved = codec.encodeStart(NbtOps.INSTANCE, PartyDeath.Stains.get(server)).getOrThrow();
            storage.set(PartyDeath.Stains.TYPE, codec.parse(NbtOps.INSTANCE, saved).getOrThrow());
            for (var player : party.reversed()) {
                PartyDeath.loggedIn(player, false);
                h.assertTrue(player.isSpectator() && Hero.of(player).gold() == 0, "login restored souls");
            }
            // Advance the same rest counter used when other party members rested while we were offline.
            rest.set(level.dimension(), party.getFirst().blockPosition(), 0);
            for (var player : party) {
                PartyDeath.loggedIn(player, true);
                h.assertFalse(player.isSpectator(), "offline rest ignored");
            }
            PartyDeath.Stains.tick(server);
            for (int i = 0; i < party.size(); ++i)
                party.get(i).teleportTo(origin.x + 4 * ((i + 1) % party.size()), origin.y, origin.z);
            PartyDeath.Stains.tick(server);
            PartyDeath.Stains.tick(server);
            for (var player : party) h.assertTrue(Hero.of(player).gold() == 0, "collected another hero's souls");
            for (int i = 0; i < party.size(); ++i) {
                party.get(i).teleportTo(origin.x + 4 * i, origin.y, origin.z);
                PartyDeath.Stains.tick(server);
                PartyDeath.Stains.tick(server);
                for (int j = 0; j < party.size(); ++j)
                    h.assertTrue(Hero.of(party.get(j)).gold() == (j <= i ? 676 : 0), "repeated or missing pickup");
            }
        } finally {
            storage.set(PartyDeath.Stains.TYPE, oldStains);
            storage.set(PartyDeath.Rest.TYPE, oldRest);
        }
    }
}
