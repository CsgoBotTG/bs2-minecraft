package dev.bs2mc.dev;

import com.mojang.logging.LogUtils;
import dev.bs2mc.Bs2Mc;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.entity.Bs2Enemy;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;

/**
 * Development only, off unless the JVM runs with {@code -Dbs2mc.devShot=true} (the {@code runClientShot} Gradle task):
 * stages a scene for an automatic look at the mod without a person at the screen - a grass platform, noon,
 * and three enemies in a row in front of the player: the first keeps winding up its blow (its area on the floor), the
 * second stands staggered by a Break. {@link DevShotClient} then takes screenshots and quits.
 * Players never have the property set, so in their game this class does nothing.
 */
public final class DevShot {
    public static final boolean ON = Boolean.getBoolean("bs2mc.devShot");
    /** With {@code -Dbs2mc.devShotMap=N}: instead of the enemies, map N built from the game (tiles as blocks). */
    public static final int MAP = Integer.getInteger("bs2mc.devShotMap", 0);
    private static final Logger LOGGER = LogUtils.getLogger();
    /** Enemy ids: Headless Knight (picture "4"), Frederick the Fearsome (boss, "13-1"), Puppy ("47-1", hue 150). */
    static final int[] ENEMIES = {3, 10, 50};

    private static int ticks;
    private static boolean staged;
    private static Bs2Enemy fighter, target;
    private static ServerPlayer watcher;

    private DevShot() {}

    public static void register() {
        if (ON) NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> serverTick(e.getServer()));
    }

    private static void serverTick(MinecraftServer server) {
        // the first enemy winds up again and again, so a screenshot finds its telegraph on the floor
        if (fighter != null && fighter.isAlive() && fighter.phase() != Bs2Enemy.Phase.WINDUP) fighter.forceAction(watcher, Moves.PLAIN_ATTACK);
        // the third takes a blow now and then: its health bar and damage numbers show
        if (target != null && target.isAlive() && target.tickCount % 10 == 0 && target.level() instanceof ServerLevel tl)
        {
            target.hurtServer(tl, tl.damageSources().generic(), 3.0F + target.getRandom().nextInt(4));
            if (target instanceof dev.bs2mc.entity.Bs2Enemy e) e.groggyHit(tl, 52, 0, 0.5);   // the gauge under the bar
        }
        if (staged || server.getPlayerList().getPlayers().isEmpty() || ++ticks < 20) return;
        staged = true;
        ServerPlayer player = server.getPlayerList().getPlayers().get(0);
        ServerLevel level = player.level();
        if (MAP > 0) {
            stageMap(server, player, level);
            return;
        }
        // states on the player (the list in the corner of the screen): poison and frostbite, when the game is there
        for (int id : new int[] {2, 162}) {
            var st = dev.bs2mc.data.Bs2Game.state(id);
            if (st != null) dev.bs2mc.combat.PlayerStates.add(level, player, st, level.getRandom());
        }
        // some stamina spent: its bar in the corner
        for (int k = 0; k < 4; k++) dev.bs2mc.combat.PlayerCombat.recordSwing(player, level.getGameTime() - 10 + k, 0.5F);
        var source = server.createCommandSourceStack().withSuppressedOutput();
        for (String cmd : new String[] {
                "time set noon", "weather clear", "kill @e[type=bs2mc:enemy]",
                "forceload add -12 -4 12 22",                   // the scene's chunks, wherever the world's spawn is
                "fill -12 99 -4 12 99 22 minecraft:grass_block",
                "fill -12 100 -4 12 110 22 minecraft:air",
                "tp " + player.getScoreboardName() + " 0.5 100 0.5 0 8"}) {
            server.getCommands().performPrefixedCommand(source, cmd);
        }
        for (int i = 0; i < ENEMIES.length; i++) {
            Bs2Enemy enemy = Bs2Mc.ENEMY.get().create(level, EntitySpawnReason.COMMAND);
            if (enemy == null) continue;
            enemy.snapTo(new Vec3(-4.5 + 5 * i, 100, 8.5), 180.0F, 0.0F);
            boolean ok = enemy.setEnemy(ENEMIES[i], true);
            enemy.setNoAi(i != 0);
            level.addFreshEntity(enemy);
            if (i == 0) {
                fighter = enemy;
                watcher = player;
            }
            if (i == 1) {
                enemy.breakEnemy();
                enemy.startArena(level, enemy.position(), 14);   // the boss fog round the row
            }
            if (i == 2) target = enemy;                 // (no AI: its stagger never wears off)
            LOGGER.info("devShot: enemy {} ({}) ok={} size {}x{}", ENEMIES[i], enemy.battler(), ok, enemy.pictureWidth(), enemy.pictureHeight());
        }
        LOGGER.info("devShot: scene staged at {}", BlockPos.containing(player.position()));
    }

    /** The map at (0, 100, 0): its chunks loaded, built, the player at its first entrance. */
    private static void stageMap(MinecraftServer server, ServerPlayer player, ServerLevel level) {
        var source = server.createCommandSourceStack().withSuppressedOutput();
        for (String cmd : new String[] {"time set noon", "weather clear", "kill @e[type=bs2mc:enemy]", "forceload add -16 -16 300 360",
                "gamemode spectator " + player.getScoreboardName()})          // floats where it is put
            server.getCommands().performPrefixedCommand(source, cmd);
        try {
            var m = dev.bs2mc.map.MapBuilder.build(level, MAP, new BlockPos(0, 100, 0));
            player.teleportTo(m.width(), 100 + 40, m.height() * 2 + 20);
            LOGGER.info("devShot: map {} built, {}x{} tiles", MAP, m.width(), m.height());
        } catch (Exception e) {
            LOGGER.error("devShot: map {} failed", MAP, e);
        }
    }
}
