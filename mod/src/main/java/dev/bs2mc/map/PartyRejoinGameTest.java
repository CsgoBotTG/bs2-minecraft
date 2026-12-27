package dev.bs2mc.map;

import com.mojang.authlib.GameProfile;
import dev.bs2mc.story.PartyDeath;
import dev.bs2mc.story.StoryRunner;
import dev.bs2mc.story.StoryState;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.GameType;

/** Exercise both first steps on the support built by CreditsLandingGameTest. */
final class PartyRejoinGameTest {
    // GameTestHelper's mock always reports Creative, even after setGameMode(SPECTATOR).
    static ServerPlayer guest(GameTestHelper h) {
        var level = h.getLevel();
        var server = level.getServer();
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "test-guest"), false);
        var player = new ServerPlayer(server, level, cookie.gameProfile(), cookie.clientInformation());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.ADVENTURE);
        player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        return player;
    }

    static void run(GameTestHelper h, ServerPlayer reader, ServerPlayer guest, MapLayout credits, PartyPosition party) {
        var level = h.getLevel();
        var at = reader.position();
        var codec = PartyPosition.TYPE.codecFactory().create(level);
        var story = StoryState.get(level.getServer());
        var storage = level.getServer().overworld().getDataStorage();
        try {
            StoryRunner.reset();
            var state = new StoryState();
            storage.set(StoryState.TYPE, state);
            int x = reader.getBlockX(), y = reader.getBlockY(), z = reader.getBlockZ();
            // 121/e1 sends both players to 101 (21,19), facing the bonfire.
            int[] tops = new int[23 * 20];
            Arrays.fill(tops, MapLayout.NO_TOP);
            Arrays.fill(tops, tops.length - 3, tops.length, y - 1);
            var library = new MapLayout(101, 5, x - 43, y, z - 41, 23, 20,
                    new int[0], tops, new int[0], true);
            var maps = List.of(credits, library);
            party.remember(library, 21, 19, 0);
            party = codec.parse(NbtOps.INSTANCE, codec.encodeStart(NbtOps.INSTANCE, party).getOrThrow()).getOrThrow();
            var start = at.add(0, 0, -2);
            for (var p : List.of(reader, guest)) {
                h.assertTrue(party.restore(p, level, maps, 0) && library.cellX(p.getBlockX()) == 21
                        && library.cellY(p.getBlockZ()) == 19 && MapWorld.hasStandingRoom(p, level, p.position()),
                        "the old credits landing overrode 101");
                MapWorld.advance(p, library);
            }
            h.assertTrue(reader.position().equals(start) && !reader.getBoundingBox().intersects(guest.getBoundingBox())
                    && guest.position().distanceTo(start) < 1, "late guest inside host or moved the host");
            h.assertTrue(state.steps() == 0, "arrival counted as walking");
            reader.snapTo(start.add(-1.1, 0, 0), 0, 0);
            guest.snapTo(start.add(1.1, 0, 0), 0, 0);
            MapWorld.advance(reader, library);
            MapWorld.advance(guest, library);
            h.assertTrue(state.steps() == 2, "expected one first step from each player");
            for (var p : List.of(reader, guest)) {
                MapWorld.leave(p);
                StoryRunner.leave(p);
            }
            party = codec.parse(NbtOps.INSTANCE, codec.encodeStart(NbtOps.INSTANCE, party).getOrThrow()).getOrThrow();
            // The first movement packet can cross a cell boundary before the first stationary tick.
            for (var p : List.of(guest, reader)) {
                var before = p.position();
                h.assertTrue(party.restore(p, level, maps, 0) && p.position().equals(before),
                        "login changed an individual position on 101");
                int steps = state.steps();
                p.snapTo(before.add(p == guest ? -0.2 : 0.2, 0, 0), 0, 0);
                MapWorld.advance(p, library);
                h.assertTrue(state.steps() == steps + 1, "lost first step after reverse-order login on 101");
            }
            h.assertTrue(state.steps() == 4, "expected four party steps");

            PartyLandingGameTest.run(h, reader, guest, at, state);

            // No living ally is present when the ghost returns from 121. Only the saved arrival
            // should bring the guest to 101. Logging in cannot substitute for a rest or a wipe.
            for (var p : List.of(reader, guest)) {
                MapWorld.leave(p);
                StoryRunner.leave(p);
            }
            reader.snapTo(at.add(36, 0, 0), 0, 0);
            guest.snapTo(at, 0, 0);
            guest.getPersistentData().putInt("bs2mc_ghost", GameType.ADVENTURE.getId());
            guest.getPersistentData().putLong("bs2mc_fallen_at", Long.MAX_VALUE);
            guest.setGameMode(GameType.SPECTATOR);
            h.assertTrue(guest.isSpectator() && !PartyDeath.revivalDue(guest), "expected an unrested ghost");
            boolean landed = party.restore(guest, level, maps, 0);
            PartyDeath.loggedIn(guest, landed);
            h.assertTrue(landed && guest.position().equals(start), "guest left behind on 121 at " + guest.position());
            h.assertTrue(PartyDeath.ghost(guest) && guest.isSpectator(), "guest revived without a rest");
            h.assertTrue(state.steps() == 4, "ghost login counted as a step");

            // Before party_position, the first living login cannot use a spectator as a destination.
            var legacy = PartyPosition.TYPE.factory().create(level);
            reader.snapTo(start.add(-1.1, 0, 0), 0, 0);
            legacy.restore(reader, level, List.of(library), 0);
            h.assertTrue(reader.position().equals(start.add(-1.1, 0, 0)), "followed the ghost on legacy login");
            reader.snapTo(start.add(-0.9, 0, 0), 0, 0);
            MapWorld.advance(reader, library);
            h.assertTrue(state.steps() == 5, "lost first step on legacy login beside a ghost");
        } finally {
            storage.set(StoryState.TYPE, story);
        }
    }
}
