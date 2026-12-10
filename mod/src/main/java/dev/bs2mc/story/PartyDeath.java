package dev.bs2mc.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.bs2mc.Bs2Mc;
import dev.bs2mc.map.MapWorld;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Death in Wonderland (CLAUDE.md 9.12, docs/combat-design.md "Цикл смерти"), without the vanilla death screen:
 * <ul>
 *   <li>a player who falls becomes a <b>ghost</b> (spectator) by the party: "ВЫ ПОГИБЛИ", enemies ignore them, they
 *   cannot go further than 32 blocks from the nearest one alive, and the party's transfers take them along;</li>
 *   <li>a living player resting at a bonfire brings the ghosts back there;</li>
 *   <li>when nobody is left alive - a <b>wipe</b>: the screen goes dark, the game's game-over melody, and after 3 s the
 *   whole party stands at the <b>party's bonfire</b> (the last one anyone rested at), healed; the enemies come back
 *   (as resting does), a boss heals (its arena is empty), a story battle counts as lost.</li>
 * </ul>
 * Not yet: "при смерти" and raising by an ally, souls dropped as a stain. Outside Wonderland deaths stay vanilla.
 */
public final class PartyDeath {
    private PartyDeath() {}

    /** Ticks from the last death to the wipe's transfer (the screen dark, the melody). */
    static final int WIPE_TICKS = 60;
    /** How far a ghost may stray from the nearest player alive (blocks). */
    static final double TETHER = 32.0;
    private static final String GHOST = "bs2mc_ghost";

    private static int wipeIn = -1;

    public static void reset() {
        wipeIn = -1;
    }

    public static boolean ghost(ServerPlayer p) {
        return p.getPersistentData().contains(GHOST);
    }

    /** A player died (LivingDeathEvent). True when the death is taken over here (the event is to be cancelled). */
    public static boolean died(ServerPlayer player) {
        if (player.level().dimension() != MapWorld.WONDERLAND || player.isSpectator() || player.isCreative()) return false;
        MinecraftServer server = player.level().getServer();
        player.setHealth(player.getMaxHealth());
        player.clearFire();
        player.removeAllEffects();
        dev.bs2mc.combat.PlayerStates.clear(player);
        player.getPersistentData().putInt(GHOST, player.gameMode().getId());
        player.setGameMode(GameType.SPECTATOR);
        title(player, Component.translatable("message.bs2mc.you_died"), Component.translatable(
                alive(server).isEmpty() ? "message.bs2mc.wipe_sub" : "message.bs2mc.ghost_sub"));
        player.level().playSound(null, player.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 0.4F, 0.6F);
        for (ServerPlayer p : server.getPlayerList().getPlayers())
            if (p != player) p.sendSystemMessage(Component.translatable("message.bs2mc.fell", player.getDisplayName()), true);
        if (alive(server).isEmpty() && wipeIn < 0) {
            wipeIn = WIPE_TICKS;
            StoryBattle.wiped();
            StoryAudio.play(server, "me", StoryData.systemAudio("gameover_me"), 0);
            screen(server, "fade", List.of(0, 40));
        }
        return true;
    }

    /** The story's Game Over (353): everyone falls at once - the wipe. */
    public static void gameOver(MinecraftServer server) {
        for (ServerPlayer p : alive(server)) died(p);
    }

    /** Every server tick: the wipe's countdown, ghosts kept by the party. */
    public static void tick(MinecraftServer server) {
        if (wipeIn >= 0 && --wipeIn < 0) wipe(server);
        if (server.getTickCount() % 10 != 0) return;
        List<ServerPlayer> alive = alive(server);
        for (ServerPlayer g : server.getPlayerList().getPlayers()) {
            if (!ghost(g)) continue;
            if (!g.isSpectator()) { g.getPersistentData().remove(GHOST); continue; }   // (made alive some other way)
            if (alive.isEmpty() || wipeIn >= 0) continue;
            ServerPlayer near = null;
            double best = Double.MAX_VALUE;
            for (ServerPlayer a : alive) {
                double d = a.level() == g.level() ? a.distanceToSqr(g) : Double.MAX_VALUE / 2;
                if (d < best) { best = d; near = a; }
            }
            if (near != null && best > TETHER * TETHER)
                g.teleportTo((ServerLevel) near.level(), near.getX(), near.getY() + 1.0, near.getZ(), Set.of(), g.getYRot(), g.getXRot(), true);
        }
    }

    /** Resting at a bonfire: here is the party's bonfire now, and the ghosts stand up beside the one resting. */
    public static void rested(ServerPlayer player) {
        if (ghost(player)) return;
        MinecraftServer server = player.level().getServer();
        Rest.get(server).set(player.level().dimension(), player.blockPosition(), player.getYRot());
        for (ServerPlayer g : server.getPlayerList().getPlayers()) {
            if (!ghost(g)) continue;
            g.teleportTo((ServerLevel) player.level(), player.getX(), player.getY(), player.getZ(), Set.of(), player.getYRot(), 0.0F, true);
            revive(g);
        }
    }

    /** A player logging in still a ghost: alone, nobody to wait for - alive again where they are. */
    public static void loggedIn(ServerPlayer player) {
        if (ghost(player) && (wipeIn < 0 || alive(player.level().getServer()).size() > 1)) revive(player);
    }

    private static void wipe(MinecraftServer server) {
        Rest r = Rest.get(server);
        ServerLevel level = r.dimension == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, r.dimension));
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!ghost(p)) continue;
            if (level != null) p.teleportTo(level, r.pos.getX() + 0.5, r.pos.getY(), r.pos.getZ() + 0.5, Set.of(), r.yaw, 0.0F, true);
            else if (p.getRespawnConfig() != null) {            // nobody rested yet: their own bonfire, if any
                var at = p.getRespawnConfig().respawnData();
                ServerLevel own = server.getLevel(at.dimension());
                if (own != null) p.teleportTo(own, at.pos().getX() + 0.5, at.pos().getY(), at.pos().getZ() + 0.5, Set.of(), at.yaw(), 0.0F, true);
            }
            revive(p);
            title(p, Component.translatable("message.bs2mc.wipe"), Component.empty());
        }
        // as resting there: the enemies come back, everyone's states cleared
        ServerLevel w = level != null ? level : server.getLevel(MapWorld.WONDERLAND);
        if (w != null) {
            int back = dev.bs2mc.entity.EnemyRoster.get(w).rest(w) + Symbols.comeBack(StoryState.get(server));
            com.mojang.logging.LogUtils.getLogger().info("BS2: wipe - the party at its bonfire {}, {} enemies back", r.pos, back);
        }
        screen(server, "fade", List.of(255, 30));
    }

    private static void revive(ServerPlayer p) {
        int was = p.getPersistentData().getIntOr(GHOST, GameType.ADVENTURE.getId());
        p.getPersistentData().remove(GHOST);
        p.setGameMode(GameType.byId(was) == GameType.SPECTATOR ? GameType.ADVENTURE : GameType.byId(was));
        p.setHealth(p.getMaxHealth());
        dev.bs2mc.combat.PlayerStates.clear(p);
        dev.bs2mc.combat.PlayerCombat.refill(p);
    }

    private static List<ServerPlayer> alive(MinecraftServer server) {
        // (only those in Wonderland: one standing in another world is not with the party)
        return server.getPlayerList().getPlayers().stream().filter(p -> !p.isSpectator() && p.isAlive() && !ghost(p)
                && p.level().dimension() == MapWorld.WONDERLAND).toList();
    }

    private static void title(ServerPlayer p, Component title, Component sub) {
        p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
        p.connection.send(new ClientboundSetTitleTextPacket(title));
        p.connection.send(new ClientboundSetSubtitleTextPacket(sub));
    }

    private static void screen(MinecraftServer server, String op, List<Integer> args) {
        var payload = new dev.bs2mc.net.ScreenPayload(op, args, "", false);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) PacketDistributor.sendToPlayer(p, payload);
    }

    /** The party's bonfire: where the last one to rest stood (SavedData, kept with the world). */
    public static final class Rest extends SavedData {
        private static final Codec<Rest> CODEC = RecordCodecBuilder.create(i -> i.group(
                Identifier.CODEC.optionalFieldOf("dimension").forGetter(r -> java.util.Optional.ofNullable(r.dimension)),
                BlockPos.CODEC.optionalFieldOf("pos", BlockPos.ZERO).forGetter(r -> r.pos),
                Codec.FLOAT.optionalFieldOf("yaw", 0.0F).forGetter(r -> r.yaw)
        ).apply(i, (d, p, y) -> new Rest(d.orElse(null), p, y)));
        static final SavedDataType<Rest> TYPE = new SavedDataType<>(
                Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "party_rest"), Rest::new, CODEC);

        private Identifier dimension;
        private BlockPos pos = BlockPos.ZERO;
        private float yaw;

        public Rest() {}

        private Rest(Identifier dimension, BlockPos pos, float yaw) {
            this.dimension = dimension;
            this.pos = pos;
            this.yaw = yaw;
        }

        public static Rest get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(TYPE);
        }

        void set(ResourceKey<net.minecraft.world.level.Level> dim, BlockPos pos, float yaw) {
            this.dimension = dim.identifier();
            this.pos = pos.immutable();
            this.yaw = yaw;
            setDirty();
        }

        public BlockPos pos() {
            return pos;
        }
    }
}
