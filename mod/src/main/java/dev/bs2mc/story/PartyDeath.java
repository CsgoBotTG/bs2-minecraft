package dev.bs2mc.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.bs2mc.Bs2Mc;
import dev.bs2mc.map.MapWorld;
import java.util.List;
import java.util.Map;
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
        int lost = Stains.drop(player);
        player.getPersistentData().putInt(GHOST, player.gameMode().getId());
        player.setGameMode(GameType.SPECTATOR);
        title(player, Component.translatable("message.bs2mc.you_died"), lost > 0
                ? Component.translatable("message.bs2mc.souls_dropped", lost)
                : Component.translatable(alive(server).isEmpty() ? "message.bs2mc.wipe_sub" : "message.bs2mc.ghost_sub"));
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
        Stains.tick(server);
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
        if (StoryBattle.takeLostOnPurpose()) {          // a battle the story lets one lose: up again where they fell
            for (ServerPlayer p : server.getPlayerList().getPlayers()) if (ghost(p)) revive(p);
            screen(server, "fade", List.of(255, 30));
            return;
        }
        // the game's own death: its common event 11 (全滅処理) - the first one takes the party to the Library of Dreams
        // (switch 28), later ones to the last bonfire (variables 29-31, set by the bonfire's common event 1); it also
        // sets what the story counts on a death. The souls are already in each player's stain (its own gold step finds 0).
        if (StoryData.common(DEATH_EVENT) != null) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) if (ghost(p)) revive(p);
            ServerLevel w = server.getLevel(MapWorld.WONDERLAND);
            if (w != null) dev.bs2mc.entity.EnemyRoster.get(w).rest(w);
            Symbols.comeBack(StoryState.get(server));
            if (StoryRunner.runCommon(server, DEATH_EVENT)) return;
        }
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
        // (no death event in the game read: the last bonfire by those variables, if any)
        StoryState st = StoryState.get(server);
        if (st.var(31) > 0 && StoryRunner.knows(st.var(31))) {
            try {
                MapWorld.transfer(server, st.var(31), st.var(29), st.var(30), 2);
            } catch (java.io.IOException e) {
                com.mojang.logging.LogUtils.getLogger().warn("BS2: wipe - no map {} for the bonfire", st.var(31));
            }
        }
        screen(server, "fade", List.of(255, 30));
    }

    /** Everyone to the party's bonfire (the last one anyone rested at), if there is one. */
    static void toRest(MinecraftServer server) {
        Rest r = Rest.get(server);
        ServerLevel level = r.dimension == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, r.dimension));
        if (level == null) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers())
            if (!p.isSpectator()) p.teleportTo(level, r.pos.getX() + 0.5, r.pos.getY(), r.pos.getZ() + 0.5, Set.of(), r.yaw, 0.0F, true);
    }

    /** The game's common event for a party wipe. */
    static final int DEATH_EVENT = 11;

    private static void revive(ServerPlayer p) {
        int was = p.getPersistentData().getIntOr(GHOST, GameType.ADVENTURE.getId());
        p.getPersistentData().remove(GHOST);
        p.setGameMode(GameType.byId(was) == GameType.SPECTATOR ? GameType.ADVENTURE : GameType.byId(was));
        p.setHealth(p.getMaxHealth());
        dev.bs2mc.combat.PlayerStates.clear(p);
        dev.bs2mc.combat.PlayerCombat.refill(p);
        dev.bs2mc.rpg.Hero.refill(p);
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

    /**
     * Souls left where their owner fell (BS2: common events 11 / 32 - the souls lost at death wait at that place;
     * here one stain per player). Everyone sees it (soul flames); only the owner takes the souls back, walking onto it.
     * A new death burns the old one. Kept with the world (SavedData).
     */
    public static final class Stains extends SavedData {
        record Stain(Identifier dimension, double x, double y, double z, int souls) {
            static final Codec<Stain> CODEC = RecordCodecBuilder.create(i -> i.group(
                    Identifier.CODEC.fieldOf("dimension").forGetter(Stain::dimension),
                    Codec.DOUBLE.fieldOf("x").forGetter(Stain::x),
                    Codec.DOUBLE.fieldOf("y").forGetter(Stain::y),
                    Codec.DOUBLE.fieldOf("z").forGetter(Stain::z),
                    Codec.INT.fieldOf("souls").forGetter(Stain::souls)
            ).apply(i, Stain::new));
        }

        private static final Codec<Stains> CODEC = Codec.unboundedMap(Codec.STRING, Stain.CODEC)
                .xmap(Stains::new, s -> Map.copyOf(s.stains));
        static final SavedDataType<Stains> TYPE = new SavedDataType<>(
                Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "soul_stains"), Stains::new, CODEC);
        /** How near the owner takes the souls back (blocks). */
        static final double REACH = 1.8;

        private final Map<String, Stain> stains = new java.util.HashMap<>();

        public Stains() {}

        private Stains(Map<String, Stain> m) {
            stains.putAll(m);
        }

        static Stains get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(TYPE);
        }

        /** {@code p} fell: all their souls to a stain here (their old one burns). The souls lost (0: none). */
        static int drop(ServerPlayer p) {
            int souls = dev.bs2mc.rpg.Hero.of(p).gold();
            Stains s = get(p.level().getServer());
            if (s.stains.remove(p.getUUID().toString()) != null) s.setDirty();
            if (souls <= 0) return 0;
            dev.bs2mc.rpg.Hero.addGold(p, -souls);
            s.stains.put(p.getUUID().toString(), new Stain(p.level().dimension().identifier(), p.getX(), p.getY(), p.getZ(), souls));
            s.setDirty();
            return souls;
        }

        static void tick(MinecraftServer server) {
            Stains s = get(server);
            if (s.stains.isEmpty()) return;
            for (var it = s.stains.entrySet().iterator(); it.hasNext(); ) {
                var e = it.next();
                Stain st = e.getValue();
                ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, st.dimension()));
                if (level == null) continue;
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.SOUL_FIRE_FLAME, st.x(), st.y() + 0.3, st.z(), 4, 0.25, 0.3, 0.25, 0.01);
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.SOUL, st.x(), st.y() + 0.6, st.z(), 1, 0.2, 0.3, 0.2, 0.01);
                ServerPlayer owner = server.getPlayerList().getPlayer(java.util.UUID.fromString(e.getKey()));
                if (owner == null || owner.isSpectator() || owner.level() != level
                        || owner.distanceToSqr(st.x(), st.y(), st.z()) > REACH * REACH) continue;
                it.remove();
                s.setDirty();
                dev.bs2mc.rpg.Hero.addGold(owner, st.souls());
                owner.sendSystemMessage(Component.translatable("message.bs2mc.souls_back", st.souls()), true);
                level.playSound(null, owner.blockPosition(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 1.0F, 1.2F);
            }
        }
    }
}
