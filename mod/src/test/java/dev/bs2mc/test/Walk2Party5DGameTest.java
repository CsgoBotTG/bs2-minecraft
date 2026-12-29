package dev.bs2mc.test;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.combat.PlayerCombat;
import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.rpg.Hero;
import dev.bs2mc.rpg.Skills;
import dev.bs2mc.story.PartyDeath;
import dev.bs2mc.story.Walk2Stains5D;
import java.util.ArrayList;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Isolated server fixture, substituted for BossContactGameTest in progression-checks.gradle. */
@EventBusSubscriber(modid = Bs2Mc.MODID)
public final class Walk2Party5DGameTest {
    private static final Identifier ID = Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "walk2_party_5d");

    @SubscribeEvent
    public static void functions(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, ID, () -> Walk2Party5DGameTest::run);
    }

    @SubscribeEvent
    public static void register(RegisterGameTestsEvent event) {
        event.registerTest(ID, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, ID),
                new TestData<>(event.registerEnvironment(ID), Identifier.withDefaultNamespace("empty"), 40, 0, true)));
    }

    private static void run(GameTestHelper h) {
        var level = h.getLevel();
        var players = level.getServer().getPlayerList();
        var party = new ArrayList<ServerPlayer>();
        var source = h.spawnWithNoFreeWill(Bs2Mc.ENEMY.get(), new Vec3(.5, 1, .5));
        try {
            for (int i = 0; i < 3; i++) {
                var player = Bs2McGameTests.survivalPlayerInLevel(h, new Vec3(2 + i, 1, .5));
                party.add(player);
                player.setGameMode(GameType.ADVENTURE);
                PlayerCombat.arrived(player);
            }
            var knight = party.getFirst();
            knight.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bs2Mc.KNIGHT_SWORD.get()));
            knight.setYRot(90);
            knight.setXRot(90);
            knight.startUsingItem(InteractionHand.MAIN_HAND);
            long now = level.getGameTime();
            PlayerCombat.startGuard(knight, now);
            h.assertTrue(PlayerCombat.takeBlow(level, knight, source, 1, true, false,
                    knight.position().add(1, 0, 0)) == PlayerCombat.Outcome.HIT, "vertical rear parry");
            h.assertTrue(PlayerCombat.takeBlow(level, knight, source, 1, true, false)
                    == PlayerCombat.Outcome.PERFECT, "frontal parry");
            for (int i = 0; i < 4; i++) PlayerCombat.recordSwing(knight, now - 20 + i, 1);
            h.assertTrue(PlayerCombat.evade(knight, now - 15), "last dodge");
            h.assertTrue(PlayerCombat.takeBlow(level, knight, source, 1, true, false)
                    == PlayerCombat.Outcome.HIT, "parry at five percent");

            if (Bs2Game.enemy(5) != null) {
                var caster = party.get(1);
                Hero.equip(caster, 0, 167);
                Hero.learn(caster, 15, true);
                caster.setHealth(6);
                Hero.addMp(caster, 6 - Hero.mp(caster));
                h.assertTrue(Skills.use(caster, 15) && caster.getHealth() > 6 && Hero.mp(caster) == 0,
                        "W167 should buy exactly one S15 heal for six MP");
                h.assertFalse(Skills.use(caster, 15), "empty reserve paid twice");
                for (var p : party) Hero.addGold(p, -Hero.of(p).gold());
                Hero.equip(party.get(1), 4, 87);
                Hero.equip(party.get(2), 4, 87);
                for (boolean replay : new boolean[]{false, true}) {
                    var wolf = h.spawnWithNoFreeWill(Bs2Mc.ENEMY.get(), new Vec3(1, 1, .5));
                    h.assertTrue(wolf.setEnemy(5, true), "missing E5");
                    wolf.onStoryDeath(() -> {}, replay);
                    wolf.hurtServer(level, level.damageSources().generic(), Float.MAX_VALUE);
                    h.assertTrue(wolf.isDeadOrDying(), "E5 still alive");
                    for (var p : party) h.assertTrue(Hero.of(p).gold() == 676, "duplicated reward or ring");
                    wolf.discard();
                }
            }

            var guest = party.getLast();
            for (int i = 0; i < 9; i++) PlayerCombat.recordSwing(guest, now - 12 + i, .5F);
            h.assertTrue(PlayerCombat.damageMult(guest, now) == .5F, "ninth light hit at ten percent");
            PlayerCombat.refill(guest);
            guest.setHealth(6);
            Hero.refill(guest);
            int full = Hero.flasks(guest);
            Hero.use(guest, 1);
            Hero.use(guest, 1);
            h.assertTrue(Hero.flasks(guest) == full - 1, "double sip");
            guest.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bs2Mc.KNIGHT_SWORD.get()));
            guest.startUsingItem(InteractionHand.MAIN_HAND);
            guest.setYRot(90);
            PlayerCombat.startGuard(guest, now - 7);
            guest.stopUsingItem();
            guest.startUsingItem(InteractionHand.MAIN_HAND);
            PlayerCombat.startGuard(guest, now);
            var tap = PlayerCombat.takeBlow(level, guest, source, 0, true, false);
            var expected = Boolean.getBoolean("bs2mc.guardRecovery")
                    ? PlayerCombat.Outcome.HIT : PlayerCombat.Outcome.PERFECT;
            h.assertTrue(tap == expected, "repeated early tap: " + tap);
            PartyDeath.lieDown(guest);
            h.assertFalse(PlayerCombat.guarding(guest), "downed guard");
            h.assertFalse(PlayerCombat.evade(guest, now), "downed dodge");
            h.assertFalse(PlayerCombat.swingContact(guest, now, false), "downed strike");
            Hero.tick(guest);
            Hero.use(guest, 1);
            h.assertTrue(guest.getHealth() == 1 && Hero.flasks(guest) == full - 1, "downed sip");
            guest.getPersistentData().putInt("bs2mc_ghost", GameType.ADVENTURE.getId());
            guest.getPersistentData().putLong("bs2mc_fallen_at", Long.MAX_VALUE);
            PartyDeath.loggedIn(guest, false);
            h.assertTrue(guest.isSpectator() && PartyDeath.ghost(guest), "login revived guest");
            guest.getPersistentData().putLong("bs2mc_fallen_at", -1); // rest while offline
            PartyDeath.loggedIn(guest, true);
            h.assertTrue(!guest.isSpectator() && !PartyDeath.downed(guest) && Hero.flasks(guest) == full,
                    "rest did not restore guest");
            guest.setHealth(6);
            Hero.use(guest, 1);
            h.assertTrue(Hero.flasks(guest) == full - 1, "old sip blocked new life");
            if (Bs2Game.enemy(5) != null)
                for (var p : party) h.assertTrue(Hero.of(p).gold() == 676, "rest changed reward");
            if (Bs2Game.enemy(5) != null) Walk2Stains5D.verify(h, party);
        } finally {
            source.discard();
            for (var p : party) players.remove(p);
        }
        h.succeed();
    }
}
