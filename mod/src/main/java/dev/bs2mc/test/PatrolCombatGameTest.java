package dev.bs2mc.test;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.combat.PlayerCombat;
import dev.bs2mc.entity.Bs2Enemy;
import dev.bs2mc.entity.MapEventEntity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Isolated server fights. Keep the floor, mobs and players inside one ticking chunk. */
final class PatrolCombatGameTest {
    private final GameTestHelper helper;
    private final int dx, dz;
    private final Map<BlockPos, BlockState> previous = new HashMap<>();
    private final List<ServerPlayer> players = new ArrayList<>();
    private final List<Entity> spawned = new ArrayList<>();

    private PatrolCombatGameTest(GameTestHelper helper) {
        this.helper = helper;
        var origin = helper.absolutePos(BlockPos.ZERO);
        dx = -(origin.getX() & 15);
        dz = -(origin.getZ() & 15);
        for (int x = 1; x <= 14; x++) for (int z = 2; z <= 13; z++)
            block(x, 7, z, Blocks.STONE.defaultBlockState());
    }

    private void block(int x, int y, int z, BlockState state) {
        var p = new BlockPos(dx + x, y, dz + z);
        previous.putIfAbsent(p, helper.getBlockState(p));
        helper.setBlock(p, state);
    }

    private ServerPlayer player(double x, double z) {
        var p = Bs2McGameTests.survivalPlayerInLevel(helper, new Vec3(dx + x, 8, dz + z));
        players.add(p);
        return p;
    }

    private Bs2Enemy patrol(double x, double z) {
        var e = helper.spawn(Bs2Mc.ENEMY.get(), new Vec3(dx + x, 8, dz + z));
        spawned.add(e);
        e.onStoryDeath(() -> {});
        e.setPatrol(true);
        return e;
    }

    private void run(int limit, BooleanSupplier finished) {
        helper.onEachTick(() -> {
            boolean cleanup = true;
            try {
                helper.assertTrue(helper.getTick() < limit, "patrol scenario timed out");
                for (var player : players) player.setDeltaMovement(Vec3.ZERO);
                cleanup = finished.getAsBoolean();
                if (cleanup) helper.succeed();
            } finally {
                if (cleanup) {
                    for (var p : players) helper.getLevel().getServer().getPlayerList().remove(p);
                    spawned.forEach(Entity::discard);
                    previous.forEach(helper::setBlock);
                }
            }
        });
    }

    /** A closed door masks the target. A wall raised after the warning stops the blow, too. */
    static void cover(GameTestHelper helper) {
        var room = new PatrolCombatGameTest(helper);
        var player = room.player(9.5, 7.5);
        var enemy = room.patrol(6.5, 7.5);
        var door = helper.spawn(Bs2Mc.MAP_EVENT.get(), new Vec3(room.dx + 8, 8, room.dz + 7.5));
        room.spawned.add(door);
        door.place(MapEventEntity.PLANE, 0.75F);
        door.show("!_doors", 3, 2, 1, true);
        room.run(125, () -> {
            switch (enemy.tickCount) {
                case 6 -> {
                    helper.assertTrue(enemy.getTarget() == null && enemy.telegraph().none(), "attacked through a closed event door");
                    door.show("!_doors", 3, 2, 1, false);
                }
                case 11 -> {
                    helper.assertTrue(enemy.getTarget() == player && enemy.telegraph().covers(player.getX(), player.getZ(),
                            player.getBbWidth() / 2), "missed the open doorway");
                    for (int y = 8; y <= 10; y++) room.block(8, y, 7, Blocks.STONE.defaultBlockState());
                    enemy.setNoAi(true); // StoryBattle holds the readers during a troop message.
                }
                case 37 -> enemy.setNoAi(false);
                case 41 -> helper.assertTrue(enemy.telegraph().end() > helper.getLevel().getGameTime(),
                        "the troop message consumed the warning");
            }
            if (enemy.tickCount <= 11) return false;
            helper.assertTrue(player.getHealth() == player.getMaxHealth(), "hit through cover after a visible wind-up");
            return enemy.tickCount > 41 && enemy.phase() == Bs2Enemy.Phase.RECOVER;
        });
    }

    /** A retaliating patrol gets the same time to round a corner as one that spotted the player. */
    static void retaliation(GameTestHelper helper) {
        var room = new PatrolCombatGameTest(helper);
        var player = room.player(12.5, 7.5);
        var enemy = room.patrol(2.5, 7.5);
        room.run(175, () -> {
            switch (enemy.tickCount) {
                case 5 -> enemy.setLastHurtByMob(player);
                case 12 -> {
                    helper.assertTrue(enemy.getTarget() == player, "no retaliation target");
                    for (int z = 2; z <= 13; z++) for (int y = 8; y <= 10; y++)
                        room.block(9, y, z, Blocks.STONE.defaultBlockState());
                }
                case 90 -> helper.assertTrue(enemy.getTarget() == player && !enemy.hasLineOfSight(player),
                        "gave up before the corner search expired");
                case 125 -> {
                    helper.assertTrue(enemy.getTarget() == null, "tracked a hidden attacker for more than five seconds");
                    player.teleportTo(enemy.getX() - 3, enemy.getY(), enemy.getZ());
                }
                case 131 -> {
                    helper.assertTrue(enemy.getTarget() == player, "failed to reacquire the visible attacker");
                    return true;
                }
            }
            return false;
        });
    }

    /** One sight target, one retaliation target. Both must see the guest and remember their own posts. */
    static void partyCover(GameTestHelper helper) {
        var room = new PatrolCombatGameTest(helper);
        var leader = room.player(11.5, 7.5);
        var guest = room.player(13.5, 7.5);
        var pair = List.of(room.patrol(2.5, 5.5), room.patrol(2.5, 9.5));
        var homes = pair.stream().map(Entity::position).toList();
        room.run(270, () -> {
            int tick = pair.getFirst().tickCount;
            switch (tick) {
                case 5 -> pair.getFirst().setLastHurtByMob(leader);
                case 11 -> {
                    helper.assertTrue(pair.stream().allMatch(e -> e.getTarget() == leader), "missed the leader");
                    for (int z = 2; z <= 13; z++) for (int y = 8; y <= 10; y++)
                        room.block(9, y, z, Blocks.STONE.defaultBlockState());
                    guest.teleportTo(leader.getX() - 3, leader.getY(), leader.getZ());
                }
                case 16 -> {
                    helper.assertTrue(pair.stream().allMatch(e -> e.getTarget() == guest && !e.hasLineOfSight(leader)),
                            "ignored a visible guest in favour of a hidden player");
                    guest.teleportTo(leader.getX() + 2, leader.getY(), leader.getZ());
                }
                case 95 -> helper.assertTrue(pair.stream().allMatch(e -> e.getTarget() == guest
                        && e.getX() > homes.getFirst().x + 3), "stopped chasing too soon");
                case 130 -> {
                    for (int i = 0; i < pair.size(); i++) {
                        var e = pair.get(i);
                        helper.assertTrue(e.getTarget() == null && BlockPos.containing(homes.get(i)).equals(e.getNavigation().getTargetPos()),
                                "did not walk back to its own post: " + e.getNavigation().getTargetPos());
                    }
                }
                case 230 -> {
                    for (int i = 0; i < pair.size(); i++) {
                        var e = pair.get(i);
                        helper.assertTrue(e.getNavigation().isDone() && e.position().distanceTo(homes.get(i)) < 2,
                                "did not settle at post: " + e.position().subtract(homes.get(i)));
                    }
                    leader.teleportTo(leader.getX() - 4, leader.getY(), leader.getZ());
                }
                case 236 -> {
                    helper.assertTrue(pair.stream().allMatch(e -> e.getTarget() == leader), "missed leader after returning");
                    return true;
                }
            }
            return false;
        });
    }

    /** T169. A guest drawing aggro during a wind-up must not free a third slot against the original player. */
    static void group(GameTestHelper helper) {
        var room = new PatrolCombatGameTest(helper);
        var leader = room.player(7.5, 7.5);
        var guest = room.player(13.5, 7.5);
        int[] roster = {125, 125, 126, 126, 125, 126, 125};
        var troop = new ArrayList<Bs2Enemy>();
        for (int i = 0; i < roster.length; i++) {
            double angle = 2 * Math.PI * i / roster.length;
            var e = room.patrol(7.5 + 2.5 * Math.cos(angle), 7.5 + 2.5 * Math.sin(angle));
            e.setEnemy(roster[i], true); // plain attacks in CI without game files
            troop.add(e);
        }
        room.run(105, () -> {
            int age = troop.getFirst().tickCount;
            if (age != 5 && age != 11) return false;
            var active = troop.stream().filter(e -> e.phase() == Bs2Enemy.Phase.WINDUP).toList();
            helper.assertTrue(active.size() == 2, active.size() + " simultaneous attacks at age " + age);
            if (age == 5) {
                helper.assertTrue(active.stream().allMatch(e -> e.getTarget() == leader), "unexpected initial target");
                active.getFirst().setLastHurtByMob(guest);
                return false;
            }
            helper.assertTrue(active.stream().anyMatch(e -> e.getTarget() == guest), "guest did not draw aggro");
            // The test level is outside Wonderland. Check before the next tick resolves the death.
            dev.bs2mc.story.PartyDeath.lieDown(guest);
            helper.assertTrue(troop.stream().noneMatch(e -> e.canAttack(guest)), "can retarget the downed guest");
            return true;
        });
    }

    /** Follow an early sidestep, then keep the shown sector fixed for the last eight ticks. */
    static void circle(GameTestHelper helper) {
        var room = new PatrolCombatGameTest(helper);
        var player = room.player(10.5, 7.5);
        var enemy = room.patrol(7.5, 7.5);
        enemy.forceAction(player, Moves.PLAIN_ATTACK);
        var first = enemy.telegraph();
        room.run(95, () -> {
            long left = first.end() - helper.getLevel().getGameTime();
            var shown = enemy.telegraph();
            boolean same = !shown.none() && shown.start() == first.start();
            helper.assertTrue(same == (left > 0), "swing and warning disagree, remaining ticks " + left);
            if (!same) {
                helper.assertTrue(player.getHealth() == player.getMaxHealth(), "hit after circling out of the sector");
                return true;
            }
            if (left <= 9) helper.assertTrue(Math.abs(shown.aim() - 0.2) < 0.001, "unexpected turn: " + shown.aim());
            double bearing = 0.2 - Math.max(0, 10 - left) * 0.1;
            player.teleportTo(first.x() + 3 * Math.cos(bearing), enemy.getY(), first.z() + 3 * Math.sin(bearing));
            if (left == 1) helper.assertFalse(shown.covers(player.getX(), player.getZ(), player.getBbWidth() / 2),
                    "late sidestep did not clear the warning");
            return false;
        });
    }

    /** A solid event appears after the mob found a straight path. Both sides are clear. */
    static void bypass(GameTestHelper helper) {
        var room = new PatrolCombatGameTest(helper);
        var player = room.player(12.5, 7.5);
        var enemy = room.patrol(2.5, 7.5);
        var door = helper.spawn(Bs2Mc.MAP_EVENT.get(), new Vec3(room.dx + 7.5, 8, room.dz + 7.5));
        room.spawned.add(door);
        door.place(MapEventEntity.PLANE, 1);
        door.show("!_doors", 3, 2, 1, false);
        room.run(95, () -> {
            if (enemy.tickCount == 8) {
                helper.assertTrue(enemy.getTarget() == player && !enemy.getNavigation().isDone(), "no open path");
                door.show("!_doors", 3, 2, 1, true);
                helper.assertFalse(enemy.hasLineOfSight(player), "the closed door should hide the target");
            }
            helper.assertFalse(door.solid() && door.getBoundingBox().intersects(enemy.getBoundingBox().deflate(1e-5)), "walked through the door");
            helper.assertTrue(enemy.tickCount < 90, "stuck against a solid event: " + enemy.position().subtract(door.position()));
            return enemy.getX() > door.getBoundingBox().maxX && !enemy.telegraph().none();
        });
    }

    /** The player rounded the corner during the alert. Leave them there for the whole search. */
    static void searchCorner(GameTestHelper helper) {
        var room = new PatrolCombatGameTest(helper);
        for (int x = 1; x <= 10; x++) for (int y = 8; y <= 10; y++)
            room.block(x, y, 5, Blocks.STONE.defaultBlockState());
        var player = room.player(13.5, 11.5);
        var enemy = room.patrol(1.5, 3.5);
        enemy.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0.2);
        var lastSeen = enemy.position().add(12, 0, 0);
        enemy.investigate(lastSeen);
        room.run(125, () -> {
            if ((enemy.tickCount == 20 || enemy.tickCount == 65) && !enemy.hasLineOfSight(player)) {
                helper.assertTrue(enemy.getTarget() == null && enemy.telegraph().none(), "attacked while searching");
                var nav = enemy.getNavigation();
                helper.assertTrue(!nav.isDone() && BlockPos.containing(lastSeen).equals(nav.getTargetPos()),
                        "gave up before reaching the corner, gap " + enemy.position().distanceTo(lastSeen));
            }
            return enemy.hasLineOfSight(player) && enemy.getTarget() == player;
        });
    }

    /** Skill 53 runs through two players. Only the one facing the oncoming boss should parry it. */
    static void chargeGuard(GameTestHelper helper) {
        var room = new PatrolCombatGameTest(helper);
        var enemy = room.patrol(2.5, 7.5);
        enemy.setBoss(true);
        var front = room.player(4.5, 7.5);
        var back = room.player(5.5, 7.5);
        front.setYRot(90);
        back.setYRot(-90);
        front.setHealth(10);
        var charge = new dev.bs2mc.data.SkillData(53, "charge", 1, "200", 0, 1, 1, 0, 1, "");
        enemy.forceAction(front, charge);
        helper.assertTrue(enemy.parts().size() == 1, "a charge must telegraph one line");
        long impact = enemy.parts().getFirst().end();
        for (var p : List.of(front, back)) {
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bs2Mc.KNIGHT_SWORD.get()));
            p.startUsingItem(InteractionHand.MAIN_HAND);
            PlayerCombat.startGuard(p, impact - 3);
        }
        room.run(115, () -> {
            if (helper.getLevel().getGameTime() < impact) return false;
            helper.assertTrue(enemy.getX() > back.getX(), "boss has not crossed both players yet");
            helper.assertTrue(front.getHealth() == 14, "parry towards the start of the charge, HP " + front.getHealth());
            helper.assertTrue(back.getHealth() < 20, "facing the endpoint should leave the back exposed");
            return true;
        });
    }

    /** Skill 53 is a ground charge. A clear eye ray over a broken bridge does not give it a landing. */
    static void chargeGap(GameTestHelper helper) {
        var room = new PatrolCombatGameTest(helper);
        for (int x = 6; x <= 7; x++) for (int z = 2; z <= 13; z++)
            room.block(x, 7, z, Blocks.AIR.defaultBlockState());
        var player = room.player(9.5, 7.5);
        var boss = room.patrol(2.5, 7.5);
        boss.setBoss(true);
        var charge = new dev.bs2mc.data.SkillData(53, "charge", 1, "200", 0, 1, 1, 0, 1, "");
        boss.forceAction(player, charge);
        var line = boss.parts().getFirst();
        room.run(95, () -> {
            if (boss.tickCount == 5) boss.setNoAi(true);
            if (boss.tickCount == 35) boss.setNoAi(false);
            if (boss.tickCount == 39) helper.assertTrue(!boss.parts().isEmpty()
                    && boss.parts().getFirst().end() == line.end() + 30, "boss charged during the message");
            if (helper.getLevel().getGameTime() < line.end() + 30) return false;
            double ran = boss.getX() - line.x();
            helper.assertTrue(ran > 1 && ran < 3.5, "charge crossed a gap, ran " + ran);
            helper.assertTrue(line.radius() <= 3.5 && player.getHealth() == player.getMaxHealth(),
                    "charged or warned beyond the bridge edge");
            return true;
        });
    }
}
