package dev.bs2mc.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.bs2mc.Bs2Mc;
import dev.bs2mc.map.MapPlacements;
import dev.bs2mc.map.MapWorld;
import dev.bs2mc.map.PartyPosition;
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
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Death in Wonderland (CLAUDE.md 9.12, docs/design/combat-design.md "Цикл смерти"), without the vanilla death screen:
 * <ul>
 *   <li>a player who falls becomes a <b>ghost</b> (spectator) by the party: "ВЫ ПОГИБЛИ", enemies ignore them, they
 *   cannot go further than 32 blocks from the nearest one alive, and the party's transfers take them along;</li>
 *   <li>a living player resting at a bonfire brings the ghosts back there;</li>
 *   <li>when nobody is left alive - a <b>wipe</b>: the screen goes dark, the game's game-over melody, and after 3 s the
 *   whole party stands at the <b>party's bonfire</b> (the last one anyone rested at), healed; the enemies come back
 *   (as resting does), a boss heals (its arena is empty), a story battle counts as lost.</li>
 * </ul>
 * <b>При смерти</b> (co-op only): a player who falls while another of the party lives in Wonderland lies down for
 * {@link #DOWN_TICKS} instead (crawling, enemies leave them; a hit shortens the time). An ally holding use on them for
 * {@link #RAISE_TICKS} (twice as long without a flask; one flask is spent) raises them with 30% HP; the time runs out -
 * a ghost. One raise per player in {@link #RAISE_COOLDOWN}. Outside Wonderland deaths stay vanilla.
 */
public final class PartyDeath {
    private PartyDeath() {}

    /** Ticks from the last death to the wipe's transfer (the screen dark, the melody). */
    static final int WIPE_TICKS = 60;
    /** How far a ghost may stray from the nearest player alive (blocks). */
    static final double TETHER = 32.0;
    private static final String GHOST = "bs2mc_ghost";
    private static final String FALLEN_AT = "bs2mc_fallen_at";

    /** Ticks a fallen player lies "при смерти" before becoming a ghost. */
    static final int DOWN_TICKS = 200;
    /** Ticks of holding use to raise one (with a flask; without - twice as long). */
    static final int RAISE_TICKS = 60;
    /** A hit on one lying takes this many ticks off. */
    static final int DOWN_HIT = 50;
    /** The same player is raised at most once in this many ticks. */
    static final long RAISE_COOLDOWN = 1200;
    private static final String DOWNED = "bs2mc_downed";
    private static final String RAISED_AT = "bs2mc_raised_at";

    private static int wipeIn = -1;
    /** Who is raising whom: the one lying -> [raiser's entity id, progress ticks, last game tick of use]. */
    private static final Map<java.util.UUID, long[]> RAISING = new java.util.HashMap<>();

    public static void reset() {
        wipeIn = -1;
        RAISING.clear();
    }

    /** Lying "при смерти" (server side). */
    public static boolean downed(net.minecraft.world.entity.player.Player p) {
        return p.getPersistentData().contains(DOWNED);
    }

    public static boolean ghost(ServerPlayer p) {
        return p.getPersistentData().contains(GHOST);
    }

    /** A player died (LivingDeathEvent). True when the death is taken over here (the event is to be cancelled). */
    public static boolean died(ServerPlayer player) {
        return died(player, true);
    }

    private static boolean died(ServerPlayer player, boolean mayLie) {
        if (player.level().dimension() != MapWorld.WONDERLAND || player.isSpectator() || player.isCreative()) return false;
        MinecraftServer server = player.level().getServer();
        if (downed(player)) {                       // hit again while lying: less time left
            player.setHealth(1.0F);
            int left = player.getPersistentData().getIntOr(DOWNED, 0) - DOWN_HIT;
            if (left > 0) {
                player.getPersistentData().putInt(DOWNED, left);
                return true;
            }
            standUp(player);
        } else if (mayLie && canLie(player)) {
            lieDown(player);
            return true;
        }
        player.setHealth(player.getMaxHealth());
        player.clearFire();
        player.removeAllEffects();
        dev.bs2mc.combat.PlayerStates.clear(player);
        int lost = "none".equals(dev.bs2mc.Bs2Config.deathPenalty()) ? 0 : Stains.drop(player);
        player.getPersistentData().putInt(GHOST, player.gameMode().getId());
        player.getPersistentData().putLong(FALLEN_AT, Rest.get(server).revival);
        player.setGameMode(GameType.SPECTATOR);
        title(player, Component.translatable("message.bs2mc.you_died"), lost > 0
                ? Component.translatable("message.bs2mc.souls_dropped", lost)
                : Component.translatable(alive(server).isEmpty() ? "message.bs2mc.wipe_sub" : "message.bs2mc.ghost_sub"));
        player.level().playSound(null, player.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 0.4F, 0.6F);
        for (ServerPlayer p : server.getPlayerList().getPlayers())
            if (p != player) p.sendSystemMessage(Component.translatable("message.bs2mc.fell", player.getDisplayName()), true);
        if (alive(server).isEmpty() && wipeIn < 0) {
            wipeIn = WIPE_TICKS;
            Rest.get(server).beginWipe();
            StoryBattle.wiped();
            StoryAudio.play(server, "me", StoryData.systemAudio("gameover_me"), 0);
            screen(server, "fade", List.of(0, 40));
        }
        return true;
    }

    /** Whether the party has wiped and is not up yet (the wipe's countdown runs). */
    static boolean wipePending() {
        return wipeIn >= 0;
    }

    /** The story's Game Over (353): everyone falls at once - the wipe. */
    public static void gameOver(MinecraftServer server) {
        for (ServerPlayer p : alive(server)) died(p);
    }

    /** The second 175/e6 loss already dropped souls and revived the party for its 603 message.
     * Queue the same CE11 as a wipe, but let 353 finish its own interpreter and outcome first. */
    static void gameOverAfterLoss(MinecraftServer server) {
        var death = StoryData.common(DEATH_EVENT);
        if (death == null || death.list().isEmpty()) {
            if (!toRest(server)) fallbackToRest(server);
            return;
        }
        resetEncounters(server);
        StoryRunner.screen(server, "fade", new int[] {0, 0}, "", false);
        Rest.get(server).queued(death);
        StoryRunner.resumeWipe();
    }

    private static void resetEncounters(MinecraftServer server) {
        ServerLevel w = server.getLevel(MapWorld.WONDERLAND);
        if (w != null) dev.bs2mc.entity.EnemyRoster.get(w).rest(w);
        Symbols.comeBack(StoryState.get(server));
        StoryBattle.abandonAll();
    }

    /** Every server tick: the wipe's countdown, ghosts kept by the party. */
    public static void tick(MinecraftServer server) {
        // Do not consume the death event while there is nobody in the world to carry it.
        if (wipeIn >= 0 && server.getPlayerList().getPlayers().stream().anyMatch(p -> ghost(p) || !p.isSpectator())
                && --wipeIn < 0) wipe(server);
        tickDowned(server);
        Stains.tick(server);
        if (server.getTickCount() % 10 != 0) return;
        List<ServerPlayer> alive = alive(server);
        for (ServerPlayer g : server.getPlayerList().getPlayers()) {
            if (!ghost(g)) continue;
            if (!g.isSpectator()) { // revived by an operator
                g.getPersistentData().remove(GHOST);
                g.getPersistentData().remove(FALLEN_AT);
                continue;
            }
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

    /** Check before PartyPosition accepts the saved coordinates of a flying spectator. */
    public static boolean revivalDue(ServerPlayer p) {
        return ghost(p) && Rest.get(p.level().getServer()).revival > p.getPersistentData().getLongOr(FALLEN_AT, 0);
    }

    /** A disconnect is not a revival. A rest or wipe that happened while offline still counts. */
    public static void loggedIn(ServerPlayer player, boolean landed) {
        Stains.get(player.level().getServer()).updateName(player);
        Rest rest = Rest.get(player.level().getServer());
        if (rest.pendingWipe && wipeIn < 0) wipeIn = WIPE_TICKS;
        if (!rest.wipeFrames.isEmpty() && !StoryRunner.busy())
            StoryRunner.resumeWipe();
        if (ghost(player)) {
            if (downed(player)) standUp(player);
            if (landed && revivalDue(player)) revive(player);
            else if (!player.isSpectator()) player.setGameMode(GameType.SPECTATOR);
        } else if (downed(player)) crawl(player, true);
    }

    /** Only an unconditional CE11 at the start of this 603 owns the return to light.
     * The first boss and Edith clear a switch before calling it. Stop at any scene or branch. */
    static boolean deathTransfer(BattleCheckpoint saved) {
        if (saved == null || saved.frames().size() != 1 || StoryData.common(DEATH_EVENT) == null) return false;
        var list = saved.root();
        var cursor = saved.frames().getFirst();
        int at = cursor.index();
        if (at < 0 || at >= list.size() || cursor.layout() != BattleCheckpoint.Cursor.layout(list)) return false;
        var battle = list.get(at);
        if (battle.code() != 301 || !battle.b(3) || battle.i(0) == 0 && battle.i(1) != saved.troop()) return false;
        for (int i = at + 1; i < list.size(); i++) {
            var c = list.get(i);
            if (c.indent() > battle.indent()) continue;
            if (c.indent() < battle.indent() || c.code() == 604) return false;
            if (c.code() == 601 || c.code() == 602) continue;
            if (c.code() != 603) return false;
            for (int j = i + 1; j < list.size(); j++) {
                var next = list.get(j);
                if (next.indent() != battle.indent() + 1) return false;
                if (next.code() == 121 || next.code() == 132 || next.code() == 283) continue;
                // 65/e62 dismisses the helper before CE11. Removing a companion changes only story state.
                if (next.code() == 129 && next.i(0) > 11 && next.i(1) == 1) continue;
                return next.code() == 117 && next.i(0) == DEATH_EVENT;
            }
            return false;
        }
        return false;
    }

    private static void wipe(MinecraftServer server) {
        Rest.get(server).revived();
        if (StoryBattle.takeLostOnPurpose() || StoryRunner.resumeDefeat(server)) {          // a battle the story lets one lose: up again where they fell
            for (ServerPlayer p : server.getPlayerList().getPlayers()) if (ghost(p)) revive(p);
            // Restore the reader for the original loss message, but leave the world dark until
            // CE11's fade-in at the destination. Other scripted losses can continue in place.
            if (deathTransfer(StoryState.get(server).battle()))
                StoryRunner.screen(server, "fade", new int[] {0, 0}, "", false);
            else screen(server, "fade", List.of(255, 30));
            StoryRunner.settleDefeat(server);
            return;
        }
        // the game's own death: its common event 11 (全滅処理) - the first one takes the party to the Library of Dreams
        // (switch 28), later ones to the party's rest (falling back to variables 29-31 without a saved rest); it also
        // sets what the story counts on a death. The souls are already in each player's stain (its own gold step finds 0).
        if (StoryData.common(DEATH_EVENT) != null) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) if (ghost(p)) revive(p);
            resetEncounters(server);
            if (StoryRunner.interruptForWipe(server, DEATH_EVENT)) return;
        }
        fallbackToRest(server);
    }

    private static void fallbackToRest(MinecraftServer server) {
        Rest r = Rest.get(server);
        ServerLevel level = r.dimension == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, r.dimension));
        boolean moved = false, arrived = true;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!ghost(p)) continue;
            if (level != null) {
                moved = true;
                arrived &= moveToRest(p, level, r);
            } else if (p.getRespawnConfig() != null) {            // nobody rested yet: their own bonfire, if any
                var at = p.getRespawnConfig().respawnData();
                ServerLevel own = server.getLevel(at.dimension());
                if (own != null) p.teleportTo(own, at.pos().getX() + 0.5, at.pos().getY(), at.pos().getZ() + 0.5, Set.of(), at.yaw(), 0.0F, true);
            }
            revive(p);
            title(p, Component.translatable("message.bs2mc.wipe"), Component.empty());
        }
        if (moved && arrived) PartyPosition.atRest(level, r.pos, r.yaw);
        // as resting there: the enemies come back, everyone's states cleared
        ServerLevel w = level != null ? level : server.getLevel(MapWorld.WONDERLAND);
        if (w != null) {
            int back = dev.bs2mc.entity.EnemyRoster.get(w).rest(w) + Symbols.comeBack(StoryState.get(server));
            com.mojang.logging.LogUtils.getLogger().info("BS2: wipe - the party at its bonfire {}, {} enemies back", r.pos, back);
        }
        // (no death event in the game read: the last bonfire by those variables, if any)
        StoryState st = StoryState.get(server);
        if (level == null && st.var(31) > 0 && StoryRunner.knows(st.var(31))) {
            try {
                MapWorld.transfer(server, st.var(31), st.var(29), st.var(30), 2);
            } catch (java.io.IOException e) {
                com.mojang.logging.LogUtils.getLogger().warn("BS2: wipe - no map {} for the bonfire", st.var(31));
            }
        }
        screen(server, "fade", List.of(255, 30));
    }

    /** Everyone to the party's bonfire (the last one anyone rested at), if there is one. */
    static boolean toRest(MinecraftServer server) {
        Rest r = Rest.get(server);
        ServerLevel level = r.dimension == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, r.dimension));
        if (level == null) return false;
        boolean arrived = true;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) arrived &= moveToRest(p, level, r);
        if (arrived && !server.getPlayerList().getPlayers().isEmpty()) PartyPosition.atRest(level, r.pos, r.yaw);
        if (!arrived) com.mojang.logging.LogUtils.getLogger().warn("BS2: a player refused transfer to the party bonfire");
        return true; // never issue a second transfer to a different destination on partial failure
    }

    /** Rejoin at the exact recorded height when there is still room to stand by this camp. */
    public static boolean returnAtRest(ServerPlayer player, ServerLevel level) {
        Rest rest = Rest.get(level.getServer());
        return rest.on(level) && MapWorld.hasStandingRoom(player, level, Vec3.atBottomCenterOf(rest.pos()))
                && moveToRest(player, level, rest);
    }

    private static boolean moveToRest(ServerPlayer p, ServerLevel level, Rest r) {
        int x = r.pos.getX(), z = r.pos.getZ();
        if (!p.teleportTo(level, x + 0.5, r.pos.getY(), z + 0.5, Set.of(), r.yaw, 0.0F, true)) return false;
        // The old floor can be high above this map. Never let fall protection undo a successful transfer.
        MapWorld.forgetSafe(p);
        if (level.dimension() == MapWorld.WONDERLAND) {
            for (var m : MapPlacements.get(level).maps()) if (m.covers(x, z)) {
                MapWorld.arrived(p, m, m.cellX(x), m.cellY(z));
                break;
            }
        }
        return true;
    }

    // ---- при смерти ------------------------------------------------------------------------------------------------

    private static boolean canLie(ServerPlayer p) {
        if (alive(p.level().getServer()).stream().noneMatch(a -> a != p && !downed(a))) return false;   // nobody to raise
        if ("hardcore".equals(dev.bs2mc.Bs2Config.deathPenalty())) return false;
        long at = p.getPersistentData().getLongOr(RAISED_AT, Long.MIN_VALUE / 2);
        return p.level().getGameTime() - at >= RAISE_COOLDOWN;
    }

    /** Lies down "при смерти" (from a death; public for the GameTest). */
    public static void lieDown(ServerPlayer p) {
        p.setHealth(1.0F);
        p.clearFire();
        dev.bs2mc.combat.PlayerStates.clear(p);
        p.getPersistentData().putInt(DOWNED, DOWN_TICKS);
        p.setForcedPose(net.minecraft.world.entity.Pose.SWIMMING);
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SLOWNESS, DOWN_TICKS + 20, 3, false, false));
        crawl(p, true);
        title(p, Component.translatable("message.bs2mc.downed"), Component.translatable("message.bs2mc.downed_sub"));
        p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_HURT, SoundSource.PLAYERS, 1.0F, 0.6F);
        for (ServerPlayer o : p.level().getServer().getPlayerList().getPlayers())
            if (o != p) o.sendSystemMessage(Component.translatable("message.bs2mc.downed_other", p.getDisplayName()), true);
        // enemies on them look for someone else
        for (var e : p.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(48)))
            if (e.getTarget() == p) e.setTarget(null);
    }

    private static void crawl(ServerPlayer p, boolean on) {
        if (p.connection != null && p.connection.hasChannel(dev.bs2mc.net.ScreenPayload.TYPE))   // (test players have none)
            PacketDistributor.sendToPlayer(p, new dev.bs2mc.net.ScreenPayload("downed", List.of(on ? 1 : 0), "", false));
    }

    /** No longer lying (raised, or about to become a ghost). */
    private static void standUp(ServerPlayer p) {
        p.getPersistentData().remove(DOWNED);
        RAISING.remove(p.getUUID());
        p.setForcedPose(null);
        p.removeEffect(net.minecraft.world.effect.MobEffects.SLOWNESS);
        crawl(p, false);
    }

    /** {@code raiser} uses (right-click, held) on {@code target}: one step of raising. True when it was taken. */
    public static boolean use(ServerPlayer raiser, net.minecraft.world.entity.Entity target) {
        if (!(target instanceof ServerPlayer p) || !downed(p) || downed(raiser) || raiser.isSpectator()) return false;
        long now = raiser.level().getGameTime();
        long[] r = RAISING.get(p.getUUID());
        if (r == null || r[0] != raiser.getId() || now - r[2] > 10) r = new long[]{raiser.getId(), 0, now};
        r[1] += Math.max(1, now - r[2]);
        r[2] = now;
        RAISING.put(p.getUUID(), r);
        int need = dev.bs2mc.rpg.Hero.flasks(raiser) > 0 ? RAISE_TICKS : RAISE_TICKS * 2;
        int pct = (int) Math.min(100, r[1] * 100 / need);
        raiser.sendSystemMessage(Component.translatable("message.bs2mc.raising", p.getDisplayName(), pct), true);
        if (r[1] >= need) raise(p, raiser);
        return true;
    }

    private static void raise(ServerPlayer p, ServerPlayer raiser) {
        if (dev.bs2mc.rpg.Hero.flasks(raiser) > 0) dev.bs2mc.rpg.Hero.spendFlask(raiser);
        standUp(p);
        p.getPersistentData().putLong(RAISED_AT, p.level().getGameTime());
        p.setHealth(Math.max(1.0F, p.getMaxHealth() * 0.3F));
        title(p, Component.translatable("message.bs2mc.raised"), Component.translatable("message.bs2mc.raised_by", raiser.getDisplayName()));
        raiser.sendSystemMessage(Component.translatable("message.bs2mc.raised_other", p.getDisplayName()), true);
        p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7F, 1.4F);
        if (p.level() instanceof ServerLevel l)
            l.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, p.getX(), p.getY() + 0.5, p.getZ(), 12, 0.4, 0.4, 0.4, 0);
    }

    private static void tickDowned(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!downed(p)) continue;
            // out of Wonderland, or nobody left standing to raise them: no point lying
            boolean helpless = p.level().dimension() != MapWorld.WONDERLAND
                    || alive(server).stream().noneMatch(a -> a != p && !downed(a));
            int left = p.getPersistentData().getIntOr(DOWNED, 0) - 1;
            if (p.isSpectator() || p.isCreative()) { standUp(p); continue; }
            if (left <= 0 || helpless) {
                standUp(p);
                died(p, false);                     // a ghost (or the wipe), as any death here
                continue;                           // do not write DOWNED back on the new ghost
            }
            p.getPersistentData().putInt(DOWNED, left);
            p.setForcedPose(net.minecraft.world.entity.Pose.SWIMMING);
            if (left % 20 == 0) {
                p.sendSystemMessage(Component.translatable("message.bs2mc.downed_left", left / 20), true);
                if (p.level() instanceof ServerLevel l)
                    l.sendParticles(net.minecraft.core.particles.ParticleTypes.DAMAGE_INDICATOR, p.getX(), p.getY() + 0.4, p.getZ(), 2, 0.2, 0.1, 0.2, 0);
            }
        }
    }

    /** The game's common event for a party wipe. */
    static final int DEATH_EVENT = 11;

    private static void revive(ServerPlayer p) {
        if (downed(p)) standUp(p);
        int was = p.getPersistentData().getIntOr(GHOST, GameType.ADVENTURE.getId());
        p.getPersistentData().remove(GHOST);
        p.getPersistentData().remove(FALLEN_AT);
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
        // StoryRunner sends the matching CE11 fade-in to Wonderland only.
        for (ServerPlayer p : server.getPlayerList().getPlayers())
            if (p.level().dimension() == MapWorld.WONDERLAND) PacketDistributor.sendToPlayer(p, payload);
    }

    /** The party's bonfire: where the last one to rest stood (SavedData, kept with the world). */
    public static final class Rest extends SavedData {
        private static final Codec<Rest> CODEC = RecordCodecBuilder.create(i -> i.group(
                Identifier.CODEC.optionalFieldOf("dimension").forGetter(r -> java.util.Optional.ofNullable(r.dimension)),
                BlockPos.CODEC.optionalFieldOf("pos", BlockPos.ZERO).forGetter(r -> r.pos),
                Codec.FLOAT.optionalFieldOf("yaw", 0.0F).forGetter(r -> r.yaw),
                Codec.LONG.optionalFieldOf("revival", 0L).forGetter(r -> r.revival),
                Codec.BOOL.optionalFieldOf("pendingWipe", false).forGetter(r -> r.pendingWipe),
                BattleCheckpoint.Cursor.CODEC.listOf().lenientOptionalFieldOf("wipeFrames", List.of()).forGetter(r -> r.wipeFrames)
        ).apply(i, (d, p, y, r, w, frames) -> new Rest(d.orElse(null), p, y, r, w, frames)));
        static final SavedDataType<Rest> TYPE = new SavedDataType<>(
                Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "party_rest"), Rest::new, CODEC);

        private Identifier dimension;
        private BlockPos pos = BlockPos.ZERO;
        private float yaw;
        private long revival;
        private boolean pendingWipe;
        // An ordinary CE11 already queued after revival. Never restart the countdown or drop souls again.
        private List<BattleCheckpoint.Cursor> wipeFrames = List.of();

        public Rest() {}

        private Rest(Identifier dimension, BlockPos pos, float yaw, long revival, boolean pendingWipe,
                     List<BattleCheckpoint.Cursor> frames) {
            this.dimension = dimension;
            this.pos = pos;
            this.yaw = yaw;
            this.revival = revival;
            this.pendingWipe = pendingWipe;
            this.wipeFrames = frames;
        }

        void queued(StoryData.Common death) {
            wipeFrames = List.of(new BattleCheckpoint.Cursor(0, BattleCheckpoint.Cursor.layout(death.list()), Map.of(), Map.of()));
            setDirty();
        }

        /** A reconnect can land in CE11 before 221, while the message is still waiting for
         * its reader. The countdown had already faded out. A 603 loss nests the same event. */
        boolean awaitingFadeIn(BattleCheckpoint outcome) {
            if (pendingWipe) return true;
            var frames = outcome == null ? wipeFrames : outcome.frames();
            if (frames.isEmpty()) return false;
            var death = StoryData.common(DEATH_EVENT);
            if (death == null) return false;
            int layout = BattleCheckpoint.Cursor.layout(death.list());
            for (var frame : frames) {
                if (frame.layout() != layout || frame.index() < 0) continue;
                for (int i = frame.index(); i < death.list().size(); i++)
                    if (death.list().get(i).code() == 222) return true;
            }
            return false;
        }

        void checkpoint(Interpreter event) {
            var next = event.cursors();
            if (next.equals(wipeFrames)) return;
            wipeFrames = next;
            setDirty();
        }

        boolean restore(Interpreter event) {
            if (event.restoreStack(wipeFrames)) return true;
            wipeFrames = List.of();
            setDirty();
            return false;
        }

        private void beginWipe() {
            wipeFrames = List.of();
            pendingWipe = true;
            setDirty();
        }

        private void revived() {
            revival++;
            pendingWipe = false;
            setDirty();
        }

        public static Rest get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(TYPE);
        }

        void set(ResourceKey<net.minecraft.world.level.Level> dim, BlockPos pos, float yaw) {
            this.dimension = dim.identifier();
            this.pos = pos.immutable();
            this.yaw = yaw;
            revived();
        }

        public boolean on(ServerLevel level) {
            return level.dimension().identifier().equals(dimension);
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
        record Stain(Identifier dimension, double x, double y, double z, int souls, boolean waitingForDeparture, String name) {
            Stain(Identifier dimension, double x, double y, double z, int souls, boolean waitingForDeparture) {
                this(dimension, x, y, z, souls, waitingForDeparture, "");
            }

            boolean near(Vec3 at) {
                return at.distanceToSqr(x, y, z) <= REACH * REACH;
            }

            // Only contacts validated by MapWorld count. Never draw a straight line
            // from the previous tick through a door, a wall or a teleport.
            boolean reached(Vec3 feet, List<Vec3> crossed) {
                if (waitingForDeparture) return false;
                if (near(feet)) return true;
                for (var cell : crossed) if (near(cell)) return true;
                return false;
            }

            static final Codec<Stain> CODEC = RecordCodecBuilder.create(i -> i.group(
                    Identifier.CODEC.fieldOf("dimension").forGetter(Stain::dimension),
                    Codec.DOUBLE.fieldOf("x").forGetter(Stain::x),
                    Codec.DOUBLE.fieldOf("y").forGetter(Stain::y),
                    Codec.DOUBLE.fieldOf("z").forGetter(Stain::z),
                    Codec.INT.fieldOf("souls").forGetter(Stain::souls),
                    Codec.BOOL.optionalFieldOf("waitingForDeparture", false).forGetter(Stain::waitingForDeparture),
                    Codec.STRING.optionalFieldOf("name", "").forGetter(Stain::name)
            ).apply(i, Stain::new));
        }

        private static final Codec<Stains> CODEC = Codec.unboundedMap(Codec.STRING, Stain.CODEC)
                .xmap(Stains::new, s -> Map.copyOf(s.stains));
        static final SavedDataType<Stains> TYPE = new SavedDataType<>(
                Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "soul_stains"), Stains::new, CODEC);
        /** How near the owner takes the souls back (blocks). */
        static final double REACH = 1.8;

        private final Map<String, Stain> stains = new java.util.HashMap<>();

        // The UUID still decides who may collect the souls. The saved name lets the
        // group recognize the spot even after its owner has disconnected.
        private final Map<String, Label> labels = new java.util.HashMap<>();

        private void forget(String id) {
            var label = labels.remove(id);
            if (label != null) label.discard();
            if (stains.remove(id) != null) setDirty();
        }

        private void updateName(ServerPlayer p) {
            String id = p.getUUID().toString(), name = p.getGameProfile().name();
            var st = stains.get(id);
            if (st == null || name.equals(st.name())) return;
            stains.put(id, new Stain(st.dimension(), st.x(), st.y(), st.z(), st.souls(), st.waitingForDeparture(), name));
            setDirty();
        }

        private static int color(String id) {
            return net.minecraft.util.Mth.hsvToRgb(Math.floorMod(id.hashCode(), 360) / 360f, 0.52f, 1f) & 0xffffff;
        }

        // Use the vanilla text renderer and tracking range. The display belongs to
        // the loaded view, never to the chunk save. It has no hitbox or interaction.
        static final class Label extends net.minecraft.world.entity.Display.TextDisplay {
            final String name;

            Label(ServerLevel level, String name, int color) {
                super(net.minecraft.world.entity.EntityType.TEXT_DISPLAY, level);
                this.name = name;
                var data = net.minecraft.world.level.storage.TagValueOutput.createWithContext(
                        net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess());
                data.store(TAG_TEXT, net.minecraft.network.chat.ComponentSerialization.CODEC, Component.literal(name).withColor(color));
                data.putString(TAG_BILLBOARD, "center");
                data.putFloat(TAG_VIEW_RANGE, 0.3F);
                data.putInt("background", 0x48070611);
                data.putBoolean("shadow", true);
                readAdditionalSaveData(net.minecraft.world.level.storage.TagValueInput.create(
                        net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), data.buildResult()));
            }

            @Override public boolean shouldBeSaved() { return false; }
        }

        void show(MinecraftServer server) {
            var players = server.getPlayerList().getPlayers();
            for (var entry : stains.entrySet()) {
                var id = entry.getKey();
                var st = entry.getValue();
                var level = server.getLevel(ResourceKey.create(Registries.DIMENSION, st.dimension()));
                var label = labels.get(id);
                boolean nearby = level != null && level.isLoaded(BlockPos.containing(st.x(), st.y(), st.z()))
                        && level.players().stream().anyMatch(p -> p.distanceToSqr(st.x(), st.y(), st.z()) < 24 * 24);
                boolean named = nearby && !st.name().isBlank() && (players.size() > 1
                        || players.size() == 1 && !players.getFirst().getUUID().toString().equals(id));
                if (label != null && (!named || label.isRemoved() || !label.name.equals(st.name()))) {
                    label.discard();
                    labels.remove(id);
                    label = null;
                }
                if (level == null) continue;
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.SOUL_FIRE_FLAME,
                        st.x(), st.y() + 0.3, st.z(), 4, 0.25, 0.3, 0.25, 0.01);
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.SOUL,
                        st.x(), st.y() + 0.6, st.z(), 1, 0.2, 0.3, 0.2, 0.01);
                if (!named) continue;
                int tint = color(id);
                level.sendParticles(new net.minecraft.core.particles.DustParticleOptions(tint, 0.8F),
                        st.x(), st.y() + 0.5, st.z(), 3, 0.15, 0.18, 0.15, 0.01);
                // Several players can die at the same spot. Keep the order stable across a reload.
                double y = st.y() + 0.91;
                for (var other : stains.entrySet()) if (other.getKey().compareTo(id) < 0
                        && other.getValue().dimension().equals(st.dimension())
                        && other.getValue().near(new Vec3(st.x(), st.y(), st.z()))) y += 0.33;
                if (label == null) {
                    label = new Label(level, st.name(), tint);
                    label.setPos(st.x(), y, st.z());
                    if (level.addFreshEntity(label)) labels.put(id, label);
                } else if (label.getY() != y) label.setPos(st.x(), y, st.z());
            }
        }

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
            s.forget(p.getUUID().toString());
            if (souls <= 0) return 0;
            dev.bs2mc.rpg.Hero.addGold(p, -souls);
            s.stains.put(p.getUUID().toString(), new Stain(p.level().dimension().identifier(), p.getX(), p.getY(), p.getZ(), souls, true, p.getGameProfile().name()));
            s.setDirty();
            return souls;
        }

        static void tick(MinecraftServer server) {
            Stains s = get(server);
            if (s.stains.isEmpty()) return;
            if (server.getTickCount() % 10 == 0) s.show(server);
            // A dash can cross the whole pickup radius between two bursts of flame.
            for (var owner : server.getPlayerList().getPlayers()) {
                if (owner.isSpectator() || ghost(owner)) continue;
                String id = owner.getUUID().toString();
                var st = s.stains.get(id);
                if (st == null) continue;
                var level = owner.level();
                boolean same = level.dimension().identifier().equals(st.dimension());
                // A wipe revives players on their stains before CE11's message and transfer.
                // Require a living departure before pickup, even across a save during that message.
                if (st.waitingForDeparture()) {
                    if (!same || !st.near(owner.position())) {
                        s.stains.put(id, new Stain(st.dimension(), st.x(), st.y(), st.z(), st.souls(), false, st.name()));
                        s.setDirty();
                    }
                    continue;
                }
                if (!same || !st.reached(owner.position(), MapWorld.crossed(owner))) continue;
                s.forget(id);
                dev.bs2mc.rpg.Hero.addGold(owner, st.souls());
                owner.sendSystemMessage(Component.translatable("message.bs2mc.souls_back", st.souls()), true);
                level.playSound(null, owner.blockPosition(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 1.0F, 1.2F);
            }
        }
    }
}
