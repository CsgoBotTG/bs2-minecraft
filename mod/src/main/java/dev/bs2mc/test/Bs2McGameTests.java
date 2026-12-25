package dev.bs2mc.test;
import dev.bs2mc.combat.PlaytestMode;
import dev.bs2mc.rpg.Hero;
import dev.bs2mc.rpg.Skills;

import com.mojang.authlib.GameProfile;
import net.minecraft.nbt.NbtOps;
import dev.bs2mc.Bs2Mc;
import dev.bs2mc.combat.Moves;
import dev.bs2mc.combat.PlayerCombat;
import dev.bs2mc.combat.PlayerStates;
import dev.bs2mc.block.BonfireBlock;
import java.util.List;
import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.entity.Bs2Enemy;
import dev.bs2mc.entity.EnemyAfflictions;
import dev.bs2mc.entity.EnemyRoster;
import dev.bs2mc.entity.MapEventEntity;
import dev.bs2mc.map.MapLayout;
import dev.bs2mc.map.PartyPosition;
import dev.bs2mc.net.StoryInputPayload;
import dev.bs2mc.net.StoryPayload;
import dev.bs2mc.story.Interpreter;
import dev.bs2mc.story.StoryData;
import dev.bs2mc.story.StoryState;
import java.io.IOException;
import io.netty.channel.ChannelHandler;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * GameTests: automatic checks that run inside a real Minecraft server, without a player at the keyboard.
 * Run them all with {@code ./gradlew runGameTestServer} (the server starts, runs the tests, prints the result, exits),
 * or in a dev world with the command {@code /test runall}.
 *
 * A test is two registry entries: a test function (the code below) and a test instance that says which
 * structure to build around it and how many ticks it may take. NeoForge only fires {@link RegisterGameTestsEvent}
 * in development (never in a player's game), so this code is inert in the released jar.
 */
public final class Bs2McGameTests {
    private static final DeferredRegister<Consumer<GameTestHelper>> FUNCTIONS =
            DeferredRegister.create(Registries.TEST_FUNCTION, Bs2Mc.MODID);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> COMMANDS =
            FUNCTIONS.register("command_catalog", () -> Bs2McGameTests::commandCatalog);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> DASH_CONTACTS =
            FUNCTIONS.register("dash_contacts", () -> dev.bs2mc.map.CellPathGameTest::run);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> PARTY_WIPE =
            FUNCTIONS.register("party_wipe_reload", () -> Bs2McGameTests::partyWipeReload);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> OFFLINE_REST =
            FUNCTIONS.register("party_rest_offline_guest", () -> Bs2McGameTests::partyRestOfflineGuest);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> BONFIRE_EVENTS =
            FUNCTIONS.register("bonfire_events", () -> Bs2McGameTests::bonfireEvents);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> BONFIRE_REST =
            FUNCTIONS.register("bonfire_rest", () -> Bs2McGameTests::bonfireRest);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> NEW_GAME =
            FUNCTIONS.register("new_game_safe_restart", () -> Bs2McGameTests::newGameSafeRestart);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> GHOST_RETURN =
            FUNCTIONS.register("ghost_return", () -> Bs2McGameTests::ghostReturn);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> PROMPT =
            FUNCTIONS.register("story_prompt", () -> Bs2McGameTests::storyPrompt);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> PARTY_RETURN =
            FUNCTIONS.register("party_return", () -> Bs2McGameTests::partyReturn);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> RESUME =
            FUNCTIONS.register("story_battle_reload", () -> Bs2McGameTests::storyBattleReload);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> DINAH =
            FUNCTIONS.register("dinah", () -> h -> dev.bs2mc.story.BattleFootingTest.dinah(h,
                    survivalPlayerInLevel(h, new Vec3(1, 1, 1)), false));
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> DINAH_TRANSFORM =
            FUNCTIONS.register("dinah_transform", () -> h -> dev.bs2mc.story.BattleFootingTest.dinah(h,
                    survivalPlayerInLevel(h, new Vec3(1, 1, 1)), true));
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> LIBRARY_BOSS =
            FUNCTIONS.register("library_boss", () -> h -> dev.bs2mc.story.BattleFootingTest.libraryBoss(h,
                    survivalPlayerInLevel(h, new Vec3(1, 1, 1))));
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> FOOTING =
            FUNCTIONS.register("battle_footing", () -> dev.bs2mc.story.BattleFootingTest::run);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> REVIVE =
            FUNCTIONS.register("troop_revive", () -> dev.bs2mc.story.TroopReviveGameTest::run);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> PURSUIT =
            FUNCTIONS.register("patrol_pursuit", () -> helper -> patrolPursuit(helper, false));

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> SEARCH =
            FUNCTIONS.register("patrol_search", () -> helper -> patrolPursuit(helper, true));

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> PATROL_COVER =
            FUNCTIONS.register("patrol_cover", () -> PatrolCombatGameTest::cover);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> PATROL_RETALIATION =
            FUNCTIONS.register("patrol_retaliation", () -> PatrolCombatGameTest::retaliation);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> PATROL_PARTY_COVER =
            FUNCTIONS.register("patrol_party_cover", () -> PatrolCombatGameTest::partyCover);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> PATROL_GROUP =
            FUNCTIONS.register("patrol_group", () -> PatrolCombatGameTest::group);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> PATROL_CIRCLE =
            FUNCTIONS.register("patrol_circle", () -> PatrolCombatGameTest::circle);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> PATROL_BYPASS =
            FUNCTIONS.register("patrol_bypass", () -> PatrolCombatGameTest::bypass);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> PATROL_SEARCH_CORNER =
            FUNCTIONS.register("patrol_search_corner", () -> PatrolCombatGameTest::searchCorner);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> CHARGE_GAP =
            FUNCTIONS.register("charge_gap", () -> PatrolCombatGameTest::chargeGap);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> SEN =
            FUNCTIONS.register("sen_thresholds", () -> Bs2McGameTests::senThresholds);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> STORY =
            FUNCTIONS.register("story_branches_and_choices", () -> Bs2McGameTests::storyBranchesAndChoices);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> SCRIPT_SETTINGS =
            FUNCTIONS.register("settings_from_scripts", () -> Bs2McGameTests::settingsFromScripts);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> ENEMY_FROM_GAME =
            FUNCTIONS.register("enemy_from_game", () -> Bs2McGameTests::enemyFromGame);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> EXECUTION =
            FUNCTIONS.register("execution_spares_the_healthy", () -> Bs2McGameTests::executionSparesTheHealthy);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> BOSS_PHASE =
            FUNCTIONS.register("frederick_roars_at_half", () -> Bs2McGameTests::frederickRoarsAtHalf);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> ART_ANIMATION =
            FUNCTIONS.register("weapon_art_animation", () -> Bs2McGameTests::weaponArtAnimation);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> OPENING_STRIKE =
            FUNCTIONS.register("patrol_opening_strike", () -> Bs2McGameTests::patrolOpeningStrike);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> BREAK =
            FUNCTIONS.register("break_and_big_attack", () -> Bs2McGameTests::breakAndBigAttack);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> GUARD =
            FUNCTIONS.register("guard_and_perfect_guard", () -> Bs2McGameTests::guardAndPerfectGuard);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> EVADE =
            FUNCTIONS.register("evade_iframes", () -> Bs2McGameTests::evadeIframes);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> CHARGE_GUARD =
            FUNCTIONS.register("charge_guard", () -> PatrolCombatGameTest::chargeGuard);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> STRIKE =
            FUNCTIONS.register("enemy_strikes_in_zone", () -> Bs2McGameTests::enemyStrikesInZone);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> GOD =
            FUNCTIONS.register("personal_god_mode", () -> Bs2McGameTests::personalGodMode);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> COUNTER =
            FUNCTIONS.register("boss_counter", () -> Bs2McGameTests::bossCounter);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> GROGGY =
            FUNCTIONS.register("groggy_gauge_stuns", () -> Bs2McGameTests::groggyGaugeStuns);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> PARTY_HITS =
            FUNCTIONS.register("party_hits_all_land", () -> Bs2McGameTests::partyHitsAllLand);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> STAMINA =
            FUNCTIONS.register("stamina_runs_out", () -> Bs2McGameTests::staminaRunsOut);
    private static final int LOB_TIMEOUT = 120;
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> LOB =
            FUNCTIONS.register("lob_lands_where_player_stood", () -> Bs2McGameTests::lobLandsWherePlayerStood);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> STATES =
            FUNCTIONS.register("states_on_player", () -> Bs2McGameTests::statesOnPlayer);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> ARENA =
            FUNCTIONS.register("boss_arena_fog", () -> Bs2McGameTests::bossArenaFog);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> REST_RESPAWNS =
            FUNCTIONS.register("bonfire_brings_enemies_back", () -> Bs2McGameTests::bonfireBringsEnemiesBack);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> RAISE =
            FUNCTIONS.register("ally_raises_the_dying", () -> Bs2McGameTests::allyRaisesTheDying);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> SPELL_GROUP =
            FUNCTIONS.register("spell_group", () -> Bs2McGameTests::spellGroup);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> POISON =
            FUNCTIONS.register("spell_poison", () -> Bs2McGameTests::spellPoison);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> DRAIN =
            FUNCTIONS.register("spell_drain", () -> Bs2McGameTests::spellDrain);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> PARTY_HEAL =
            FUNCTIONS.register("party_heal", () -> Bs2McGameTests::partyHeal);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> UNBREAKABLE =
            FUNCTIONS.register("unbreakable_charge", () -> Bs2McGameTests::unbreakableCharge);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> EVENT_KILL =
            FUNCTIONS.register("troop_event_lethal_hp", () -> Bs2McGameTests::troopEventKill);

    private Bs2McGameTests() {}

    public static void register(IEventBus modEventBus) {
        FUNCTIONS.register(modEventBus);
        modEventBus.addListener(Bs2McGameTests::onRegisterTests);
    }

    private static void onRegisterTests(RegisterGameTestsEvent event) {
        var environment = event.registerEnvironment(id("default"));
        // tests that share the level's enemy roster, close the fog on players around or have enemies with a will of their
        // own (they would go after other tests' players) get a batch each: the tests of one batch run at once, batches in turn: Minecraft runs the tests of one batch (environment) at once, and the batches one by one
        var aloneRoster = event.registerEnvironment(id("alone_roster"));
        var aloneArena = event.registerEnvironment(id("alone_arena"));
        var aloneLob = event.registerEnvironment(id("alone_lob"));
        var aloneExecution = event.registerEnvironment(id("alone_execution"));
        // "minecraft:empty" is vanilla's 1x1x1 test structure; the test places its own blocks.
        event.registerTest(id("bonfire_rest"), new FunctionGameTestInstance(BONFIRE_REST.getKey(),
                new TestData<>(environment, Identifier.withDefaultNamespace("empty"), 100, 0, true)));
        event.registerTest(id("patrol_opening_strike"), new FunctionGameTestInstance(OPENING_STRIKE.getKey(),
                new TestData<>(environment, Identifier.withDefaultNamespace("empty"), 100, 0, true)));
        event.registerTest(id("break_and_big_attack"), new FunctionGameTestInstance(BREAK.getKey(),
                new TestData<>(environment, Identifier.withDefaultNamespace("empty"), 100, 0, true)));
        event.registerTest(id("guard_and_perfect_guard"), new FunctionGameTestInstance(GUARD.getKey(),
                new TestData<>(environment, Identifier.withDefaultNamespace("empty"), 100, 0, true)));
        event.registerTest(id("evade_iframes"), new FunctionGameTestInstance(EVADE.getKey(),
                new TestData<>(environment, Identifier.withDefaultNamespace("empty"), 100, 0, true)));
        event.registerTest(id("stamina_runs_out"), new FunctionGameTestInstance(STAMINA.getKey(),
                new TestData<>(environment, Identifier.withDefaultNamespace("empty"), 100, 0, true)));
        event.registerTest(id("party_hits_all_land"), new FunctionGameTestInstance(PARTY_HITS.getKey(),
                new TestData<>(environment, Identifier.withDefaultNamespace("empty"), 100, 0, true)));
        event.registerTest(id("personal_god_mode"), new FunctionGameTestInstance(GOD.getKey(),
                new TestData<>(environment, Identifier.withDefaultNamespace("empty"), 100, 0, true)));
        event.registerTest(id("boss_counter"), new FunctionGameTestInstance(COUNTER.getKey(),
                new TestData<>(environment, Identifier.withDefaultNamespace("empty"), 100, 0, true)));
        event.registerTest(id("groggy_gauge_stuns"), new FunctionGameTestInstance(GROGGY.getKey(),
                new TestData<>(environment, Identifier.withDefaultNamespace("empty"), 100, 0, true)));
        event.registerTest(id("lob_lands_where_player_stood"), new FunctionGameTestInstance(LOB.getKey(),
                new TestData<>(aloneLob, Identifier.withDefaultNamespace("empty"), LOB_TIMEOUT, 0, true)));
        // A poisoned player at 1 HP must be outside the reach of the enemies from other tests.
        event.registerTest(id("states_on_player"), new FunctionGameTestInstance(STATES.getKey(),
                new TestData<>(event.registerEnvironment(id("alone_states")), Identifier.withDefaultNamespace("empty"), 300, 0, true)));
        event.registerTest(id("boss_arena_fog"), new FunctionGameTestInstance(ARENA.getKey(),
                new TestData<>(aloneArena, Identifier.withDefaultNamespace("empty"), 160, 0, true)));
        event.registerTest(id("bonfire_brings_enemies_back"), new FunctionGameTestInstance(REST_RESPAWNS.getKey(),
                new TestData<>(aloneRoster, Identifier.withDefaultNamespace("empty"), 100, 0, true)));
        event.registerTest(id("charge_guard"), new FunctionGameTestInstance(CHARGE_GUARD.getKey(),
                new TestData<>(event.registerEnvironment(id("alone_charge")), Identifier.withDefaultNamespace("empty"), 120, 0, true)));
        event.registerTest(id("enemy_strikes_in_zone"), new FunctionGameTestInstance(STRIKE.getKey(),
                new TestData<>(environment, Identifier.withDefaultNamespace("empty"), 120, 0, true)));
        event.registerTest(id("ally_raises_the_dying"), new FunctionGameTestInstance(RAISE.getKey(),
                new TestData<>(environment, Identifier.withDefaultNamespace("empty"), 20, 0, true)));
        event.registerTest(id("new_game_safe_restart"), new FunctionGameTestInstance(NEW_GAME.getKey(),
                new TestData<>(environment, Identifier.withDefaultNamespace("empty"), 20, 0, true)));
        event.registerTest(id("ghost_return"), new FunctionGameTestInstance(GHOST_RETURN.getKey(),
                new TestData<>(event.registerEnvironment(id("alone_ghost")), Identifier.withDefaultNamespace("empty"), 60, 0, true)));
        event.registerTest(id("story_prompt"), new FunctionGameTestInstance(PROMPT.getKey(),
                new TestData<>(environment, Identifier.withDefaultNamespace("empty"), 20, 0, true)));
        event.registerTest(id("party_return"), new FunctionGameTestInstance(PARTY_RETURN.getKey(),
                new TestData<>(event.registerEnvironment(id("alone_return")), Identifier.withDefaultNamespace("empty"), 60, 0, true)));
        event.registerTest(id("story_battle_reload"), new FunctionGameTestInstance(RESUME.getKey(),
                new TestData<>(environment, Identifier.withDefaultNamespace("empty"), 20, 0, true)));
        event.registerTest(id("battle_footing"), new FunctionGameTestInstance(FOOTING.getKey(),
                new TestData<>(event.registerEnvironment(id("alone_footing")), Identifier.withDefaultNamespace("empty"), 40, 0, true)));
        event.registerTest(id("patrol_pursuit"), new FunctionGameTestInstance(PURSUIT.getKey(),
                new TestData<>(event.registerEnvironment(id("alone_pursuit")), Identifier.withDefaultNamespace("empty"), 320, 0, true)));
        event.registerTest(id("patrol_search"), new FunctionGameTestInstance(SEARCH.getKey(),
                new TestData<>(event.registerEnvironment(id("alone_search")), Identifier.withDefaultNamespace("empty"), 120, 0, true)));
        event.registerTest(id("patrol_cover"), new FunctionGameTestInstance(PATROL_COVER.getKey(),
                new TestData<>(event.registerEnvironment(id("alone_patrol_cover")), Identifier.withDefaultNamespace("empty"), 130, 0, true)));
        event.registerTest(id("patrol_retaliation"), new FunctionGameTestInstance(PATROL_RETALIATION.getKey(),
                new TestData<>(event.registerEnvironment(id("alone_patrol_retaliation")), Identifier.withDefaultNamespace("empty"), 180, 0, true)));
        event.registerTest(id("patrol_party_cover"), new FunctionGameTestInstance(PATROL_PARTY_COVER.getKey(),
                new TestData<>(event.registerEnvironment(id("alone_patrol_party_cover")), Identifier.withDefaultNamespace("empty"), 275, 0, true)));
        event.registerTest(id("patrol_group"), new FunctionGameTestInstance(PATROL_GROUP.getKey(),
                new TestData<>(event.registerEnvironment(id("alone_patrol_group")), Identifier.withDefaultNamespace("empty"), 110, 0, true)));
        event.registerTest(id("patrol_circle"), new FunctionGameTestInstance(PATROL_CIRCLE.getKey(),
                new TestData<>(event.registerEnvironment(id("alone_patrol_circle")), Identifier.withDefaultNamespace("empty"), 100, 0, true)));
        event.registerTest(id("patrol_bypass"), new FunctionGameTestInstance(PATROL_BYPASS.getKey(),
                new TestData<>(event.registerEnvironment(id("alone_patrol_bypass")), Identifier.withDefaultNamespace("empty"), 100, 0, true)));
        event.registerTest(id("patrol_search_corner"), new FunctionGameTestInstance(PATROL_SEARCH_CORNER.getKey(),
                new TestData<>(event.registerEnvironment(id("alone_patrol_search_corner")), Identifier.withDefaultNamespace("empty"), 130, 0, true)));
        event.registerTest(id("charge_gap"), new FunctionGameTestInstance(CHARGE_GAP.getKey(),
                new TestData<>(event.registerEnvironment(id("alone_charge_gap")), Identifier.withDefaultNamespace("empty"), 100, 0, true)));
        event.registerTest(id("sen_thresholds"), new FunctionGameTestInstance(SEN.getKey(),
                new TestData<>(environment, Identifier.withDefaultNamespace("empty"), 20, 0, true)));
        event.registerTest(id("story_branches_and_choices"), new FunctionGameTestInstance(STORY.getKey(),
                new TestData<>(environment, Identifier.withDefaultNamespace("empty"), 20, 0, true)));
        if (net.neoforged.neoforge.server.loading.ServerModLoader.isGameTestServer())
            event.registerTest(id("party_rest_offline_guest"), new FunctionGameTestInstance(OFFLINE_REST.getKey(),
                    new TestData<>(event.registerEnvironment(id("alone_offline_rest")), Identifier.withDefaultNamespace("empty"), 60, 0, true)));
        // Needs the game's files: only where they are (dev runs read ../gamedata; GitHub Actions has none).
        event.registerTest(id("execution_spares_the_healthy"), new FunctionGameTestInstance(EXECUTION.getKey(),
                new TestData<>(aloneExecution, Identifier.withDefaultNamespace("empty"), 100, 0, true)));
        if (Bs2Game.files() != null) {
            if (net.neoforged.neoforge.server.loading.ServerModLoader.isGameTestServer())
                event.registerTest(id("weapon_art_animation"), new FunctionGameTestInstance(ART_ANIMATION.getKey(),
                        new TestData<>(event.registerEnvironment(id("alone_weapon_art")), Identifier.withDefaultNamespace("empty"), 40, 0, true)));
            event.registerTest(id("dinah"), new FunctionGameTestInstance(DINAH.getKey(),
                    new TestData<>(event.registerEnvironment(id("alone_dinah")), Identifier.withDefaultNamespace("empty"), 315, 0, true)));
            event.registerTest(id("dinah_transform"), new FunctionGameTestInstance(DINAH_TRANSFORM.getKey(),
                    new TestData<>(event.registerEnvironment(id("alone_dinah_transform")), Identifier.withDefaultNamespace("empty"), 315, 0, true)));
            event.registerTest(id("library_boss"), new FunctionGameTestInstance(LIBRARY_BOSS.getKey(),
                    new TestData<>(event.registerEnvironment(id("alone_library_boss")), Identifier.withDefaultNamespace("empty"), 130, 0, true)));
            if (net.neoforged.neoforge.server.loading.ServerModLoader.isGameTestServer())
                event.registerTest(id("troop_revive"), new FunctionGameTestInstance(REVIVE.getKey(),
                        new TestData<>(event.registerEnvironment(id("alone_troop_revive")), Identifier.withDefaultNamespace("empty"), 40, 0, true)));
            if (net.neoforged.neoforge.server.loading.ServerModLoader.isGameTestServer())
                event.registerTest(id("spell_group"), new FunctionGameTestInstance(SPELL_GROUP.getKey(),
                        new TestData<>(event.registerEnvironment(id("alone_spell_group")), Identifier.withDefaultNamespace("empty"), 40, 0, true)));
            if (net.neoforged.neoforge.server.loading.ServerModLoader.isGameTestServer())
                event.registerTest(id("spell_poison"), new FunctionGameTestInstance(POISON.getKey(),
                        new TestData<>(event.registerEnvironment(id("alone_poison")), Identifier.withDefaultNamespace("empty"), 64, 0, true)));
            if (net.neoforged.neoforge.server.loading.ServerModLoader.isGameTestServer())
                event.registerTest(id("spell_drain"), new FunctionGameTestInstance(DRAIN.getKey(),
                        new TestData<>(event.registerEnvironment(id("alone_drain")), Identifier.withDefaultNamespace("empty"), 40, 0, true)));
            if (net.neoforged.neoforge.server.loading.ServerModLoader.isGameTestServer())
                event.registerTest(id("party_heal"), new FunctionGameTestInstance(PARTY_HEAL.getKey(),
                        new TestData<>(event.registerEnvironment(id("alone_heal")), Identifier.withDefaultNamespace("empty"), 40, 0, true)));
            if (net.neoforged.neoforge.server.loading.ServerModLoader.isGameTestServer())
                event.registerTest(id("command_catalog"), new FunctionGameTestInstance(COMMANDS.getKey(),
                        new TestData<>(event.registerEnvironment(id("alone_commands")), Identifier.withDefaultNamespace("empty"), 40, 0, true)));
            if (net.neoforged.neoforge.server.loading.ServerModLoader.isGameTestServer())
                event.registerTest(id("dash_contacts"), new FunctionGameTestInstance(DASH_CONTACTS.getKey(),
                        new TestData<>(event.registerEnvironment(id("alone_steps")), Identifier.withDefaultNamespace("empty"), 40, 0, true)));
            // A real party transfer affects every connected player. Never register it for /test in a dev world.
            if (net.neoforged.neoforge.server.loading.ServerModLoader.isGameTestServer())
                event.registerTest(id("party_wipe_reload"), new FunctionGameTestInstance(PARTY_WIPE.getKey(),
                        new TestData<>(event.registerEnvironment(id("alone_wipe")), Identifier.withDefaultNamespace("empty"), 60, 0, true)));
            event.registerTest(id("bonfire_events"), new FunctionGameTestInstance(BONFIRE_EVENTS.getKey(),
                    new TestData<>(environment, Identifier.withDefaultNamespace("empty"), 40, 0, true)));
            event.registerTest(id("frederick_roars_at_half"), new FunctionGameTestInstance(BOSS_PHASE.getKey(),
                    new TestData<>(environment, Identifier.withDefaultNamespace("empty"), 100, 0, true)));
            event.registerTest(id("enemy_from_game"), new FunctionGameTestInstance(ENEMY_FROM_GAME.getKey(),
                    new TestData<>(environment, Identifier.withDefaultNamespace("empty"), 100, 0, true)));
            event.registerTest(id("troop_event_lethal_hp"), new FunctionGameTestInstance(EVENT_KILL.getKey(),
                    new TestData<>(environment, Identifier.withDefaultNamespace("empty"), 20, 0, true)));
            event.registerTest(id("unbreakable_charge"), new FunctionGameTestInstance(UNBREAKABLE.getKey(),
                    new TestData<>(environment, Identifier.withDefaultNamespace("empty"), 20, 0, true)));
            event.registerTest(id("settings_from_scripts"), new FunctionGameTestInstance(SCRIPT_SETTINGS.getKey(),
                    new TestData<>(environment, Identifier.withDefaultNamespace("empty"), 20, 0, true)));
        }
    }

    private static void partyRestOfflineGuest(GameTestHelper helper) {
        var leader = survivalPlayerInLevel(helper, new Vec3(1, 2, 1));
        var guest = survivalPlayerInLevel(helper, new Vec3(1, 2, 2));
        try {
            dev.bs2mc.story.PartyWipeGameTest.offlineRest(helper, leader, guest);
        } finally {
            helper.getLevel().getServer().getPlayerList().remove(guest);
            helper.getLevel().getServer().getPlayerList().remove(leader);
        }
    }

    /** Login must not revive a ghost, even when vanilla restored its old game mode before the login event. */
    private static void ghostReturn(GameTestHelper helper) {
        var player = survivalPlayerInLevel(helper, new Vec3(1, 1, 1));
        try {
            var data = player.getPersistentData();
            data.putInt("bs2mc_ghost", net.minecraft.world.level.GameType.ADVENTURE.getId());
            data.putLong("bs2mc_fallen_at", Long.MAX_VALUE); // no newer rest, even in an existing test world
            dev.bs2mc.story.PartyDeath.loggedIn(player, false);
            helper.assertTrue(player.isSpectator() && dev.bs2mc.story.PartyDeath.ghost(player), "free revival on login");
            helper.assertTrue(!dev.bs2mc.story.PartyDeath.downed(player), "ghost is still downed");
        } finally {
            helper.getLevel().getServer().getPlayerList().remove(player);
        }
        helper.succeed();
    }

    private static void storyPrompt(GameTestHelper helper) {
        long id = (1L << 40) + 9;
        var choices = java.util.stream.IntStream.range(0, 19).mapToObj(Integer::toString).toList();
        var prompt = new StoryPayload("", 0, 2, "Выбор", choices, 0, true, false, false, id);
        var reply = new StoryInputPayload(false, 18, "", id);
        var buf = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),
                helper.getLevel().registryAccess(), net.neoforged.neoforge.network.connection.ConnectionType.OTHER);
        try {
            StoryPayload.CODEC.encode(buf, prompt);
            StoryInputPayload.CODEC.encode(buf, reply);
            helper.assertTrue(prompt.equals(StoryPayload.CODEC.decode(buf)), "prompt changed in transit");
            helper.assertTrue(reply.equals(StoryInputPayload.CODEC.decode(buf)) && !buf.isReadable(), "reply changed in transit");
        } finally {
            buf.release();
        }
        helper.assertTrue(prompt.accepts(reply), "valid choice refused");
        helper.assertTrue(!prompt.forReader(true, id + 1).accepts(reply), "answer reused after a handover");
        helper.assertTrue(!prompt.accepts(new StoryInputPayload(false, -1, "", id)), "cancelled a mandatory choice");
        helper.assertTrue(!prompt.accepts(new StoryInputPayload(false, 19, "", id)), "out-of-range choice accepted");
        helper.assertTrue(!prompt.accepts(StoryInputPayload.examine()) && !StoryPayload.closed().accepts(reply), "invalid input");
        var name = new StoryPayload("", 0, 2, "", List.of("6", ""), Interpreter.NAME_INPUT, true, false, false, id);
        var typed = new StoryInputPayload(false, 0, "Имя", id);
        helper.assertTrue(name.accepts(typed) && !prompt.accepts(typed), "name answered a choice");
        var number = new StoryPayload("", 0, 2, "", List.of("0", "50", "2"), Interpreter.NUMBER_INPUT, true, false, false, id);
        helper.assertTrue(number.accepts(reply), "number treated as a list index");
        helper.succeed();
    }

    /** GameTestServer has no Wonderland. Use private layouts on its test level and two real server players. */
    private static void partyReturn(GameTestHelper helper) {
        var level = helper.getLevel();
        var players = level.getServer().getPlayerList();
        var codec = PartyPosition.TYPE.codecFactory().create(level);
        var position = codec.parse(NbtOps.INSTANCE, new net.minecraft.nbt.CompoundTag()).getOrThrow();
        var origin = helper.absolutePos(BlockPos.ZERO);
        var first = new MapLayout(9001, 0, origin.getX(), origin.getY(), origin.getZ(), 2, 2,
                new int[12], new int[0], new int[0], false);
        int h = origin.getY() + 1;
        var next = new MapLayout(9002, 0, origin.getX() + 6, h, origin.getZ(), 2, 2,
                new int[12], new int[] {h, h, h, MapLayout.NO_TOP}, new int[0], false);
        var maps = List.of(first, next);
        ServerPlayer leader = null, guest = null;
        try {
            leader = survivalPlayerInLevel(helper, new Vec3(7, 2, 1));
            guest = survivalPlayerInLevel(helper, new Vec3(1, 1, 1));
            var food = guest.getFoodData();
            food.setFoodLevel(4);
            food.setSaturation(2f);
            dev.bs2mc.map.MapWorld.adventureFood(guest, true);
            guest.setHealth(10f);
            for (int i = 0; i < 100; i++) {
                food.addExhaustion(1.0f);
                food.tick(guest);
                dev.bs2mc.map.MapWorld.adventureFood(guest, true);
                helper.assertTrue(food.hasEnoughFood() && guest.getHealth() == 10f, "vanilla hunger or healing in Wonderland");
            }
            dev.bs2mc.map.MapWorld.adventureFood(guest, false);
            helper.assertTrue(food.getFoodLevel() == 4 && food.getSaturationLevel() == 2f, "lost overworld food");
            position.remember(next, 1, 0, 180);
            var encoded = codec.encodeStart(NbtOps.INSTANCE, position).getOrThrow();
            guest.fallDistance = 16;
            guest.setDeltaMovement(0, -1, 0);
            position.restore(guest, level, maps, 0);
            helper.assertTrue(guest.fallDistance == 0 && guest.getDeltaMovement().equals(Vec3.ZERO),
                    "fall carried across party transfer");
            helper.assertTrue(guest.position().equals(leader.position()), "guest stayed on the old map");
            guest.teleportTo(next.ox() + 1, h + 1, next.oz() + 3);
            position.restore(guest, level, maps, 0);
            helper.assertTrue(guest.getBlockZ() == next.oz() + 3 && leader.getBlockZ() == next.oz() + 1,
                    "same-map join moved a player");
            // A spectator can save in mid-air. Only a newer rest or wipe invalidates that position.
            var data = guest.getPersistentData();
            data.putInt("bs2mc_ghost", net.minecraft.world.level.GameType.ADVENTURE.getId());
            data.putLong("bs2mc_fallen_at", Long.MAX_VALUE);
            guest.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
            guest.teleportTo(next.ox() + 1, h + 9, next.oz() + 3);
            position.restore(guest, level, maps, 0);
            helper.assertTrue(guest.getY() == h + 9, "a ghost was grounded without a new rest");
            data.putLong("bs2mc_fallen_at", -1L);
            level.setBlock(new BlockPos(next.ox() + 1, h, next.oz() + 1), Blocks.STONE.defaultBlockState(), 3);
            boolean landed = position.restore(guest, level, maps, 0);
            helper.assertTrue(guest.position().equals(leader.position()), "reviving guest left in mid-air");
            dev.bs2mc.story.PartyDeath.loggedIn(guest, landed);
            helper.assertTrue(!guest.isSpectator() && !dev.bs2mc.story.PartyDeath.ghost(guest), "rest did not revive guest");
            players.remove(leader);
            leader = null;
            guest.teleportTo(first.ox() + 1, h, first.oz() + 1);
            var loaded = codec.parse(NbtOps.INSTANCE, encoded).getOrThrow();
            loaded.restore(guest, level, maps, 0);
            helper.assertTrue(guest.blockPosition().equals(new BlockPos(next.ox() + 3, h + 1, next.oz() + 1))
                    && guest.getYRot() == 180, "first login ignored saved arrival");
            guest.teleportTo(first.ox() + 1, h, first.oz() + 1);
            loaded.remember(next, 1, 1, 0);
            loaded.restore(guest, level, maps, 0);
            helper.assertTrue(guest.getBlockX() == first.ox() + 1, "empty arrival sent player into a pit");

            // A cached empty 185 has no support during the fade to 7. Repeat on the same layout.
            var start = new MapLayout(185, 0, origin.getX(), h + 2, origin.getZ(), 3, 3,
                    new int[27], new int[0], new int[0], true);
            var at = new Vec3(start.ox() + 3, start.oy(), start.oz() + 3);
            helper.assertFalse(dev.bs2mc.map.MapWorld.hasStandingRoom(guest, level, at), "expected empty opening");
            for (int i = 0; i < 2; i++) {
                dev.bs2mc.map.MapWorld.supportOpening(level, start, 1, 1);
                helper.assertTrue(dev.bs2mc.map.MapWorld.hasStandingRoom(guest, level, at), "no support during 185/e1");
            }
        } finally {
            if (guest != null) players.remove(guest);
            if (leader != null) players.remove(leader);
        }
        helper.succeed();
    }

    /** Use private story data even when /test runall is invoked in a player's world. */
    private static void storyBattleReload(GameTestHelper helper) {
        class Host implements Interpreter.Host {
            StoryState story = new StoryState();
            int outcome = -1;
            public StoryState state() { return story; }
            public void message(String face, int index, int position, String text, List<String> choices, int cancel) {}
            public void transfer(int map, int x, int y, int dir) {}
            public Interpreter.Battle battle(int troop, boolean escape, boolean lose, boolean boss, int map, int event) {
                helper.assertTrue(troop == 174 && map == 52 && event == 23, "wrong encounter restored");
                return () -> outcome;
            }
            public void battleOver(int result) { story.setBattle(null); }
        }
        var commands = List.of(cmd(122, 0, 11, 11, 1, 0, 1), cmd(111, 0, 0, 7, 0),
                cmd(301, 1, 1, 9, true, true), cmd(601, 1), cmd(121, 2, 56, 56, 0),
                cmd(602, 1), cmd(121, 2, 57, 57, 0), cmd(603, 1), cmd(123, 2, "A", 0),
                cmd(604, 1), cmd(411, 0), cmd(121, 1, 99, 99, 0), cmd(412, 0), cmd(0, 0));
        Host host = new Host();
        host.story.setSw(7, true);
        host.story.setVar(9, 174);
        var original = new Interpreter(host, 52, 23, commands);
        original.tick();
        helper.assertTrue(original.fighting(), "no battle before save");
        host.story.setBattle(original.checkpoint(52, 0, 174));
        host.story.setVar(9, 42); // changing the variable must not change the troop on reload
        var codec = StoryState.TYPE.codecFactory().create(helper.getLevel());
        var saved = codec.encodeStart(NbtOps.INSTANCE, host.story).getOrThrow();
        for (int result = 0; result <= 3; result++) {
            Host loaded = new Host();
            loaded.story = codec.parse(NbtOps.INSTANCE, saved).getOrThrow();
            var checkpoint = loaded.story.battle();
            helper.assertValueEqual(checkpoint, host.story.battle(), "checkpoint after NBT round trip");
            helper.assertTrue(Interpreter.resumeBattle(loaded, checkpoint, commands.subList(1, commands.size())) == null,
                    "shifted command accepted");
            var resumed = Interpreter.resumeBattle(loaded, checkpoint, commands);
            resumed.tick();
            helper.assertTrue(resumed.fighting(), "battle skipped on reload");
            loaded.outcome = result;
            resumed.tick();
            StoryState state = loaded.story;
            helper.assertTrue(!resumed.running() && state.battle() == null, "battle did not finish");
            helper.assertTrue(state.var(11) == 1 && !state.sw(99), "intro repeated or outer branch lost");
            helper.assertTrue(state.sw(56) == (result == 0) && state.sw(57) == (result == 1)
                    && state.self(52, 23, "A") == (result == 2), "wrong outcome branch " + result);
        }
        Host defeated = new Host();
        defeated.story = codec.parse(NbtOps.INSTANCE, saved).getOrThrow();
        var loss = Interpreter.resumeBattle(defeated, defeated.story.battle(), commands);
        helper.assertTrue(loss.resumeDefeat() && !loss.resumeDefeat(), "wipe must resolve once");
        loss.tick();
        helper.assertTrue(!loss.running() && defeated.story.battle() == null && defeated.story.self(52, 23, "A")
                && !defeated.story.sw(56) && defeated.story.var(11) == 1, "wipe replayed the encounter");
        var required = new java.util.ArrayList<>(commands);
        required.set(2, cmd(301, 1, 1, 9, true, false));
        var mandatory = new Interpreter(host, 52, 23, required);
        host.story.setVar(9, 174);
        mandatory.tick();
        var retry = Interpreter.resumeBattle(host, mandatory.checkpoint(52, 0, 174), required);
        helper.assertTrue(retry != null && !retry.resumeDefeat(), "loss allowed for a mandatory win");
        // A bad cursor must not make the rest of the story unreadable.
        var damaged = ((net.minecraft.nbt.CompoundTag) saved).copy();
        damaged.getCompoundOrEmpty("battle").getListOrEmpty("frames").getCompoundOrEmpty(0)
                .getCompoundOrEmpty("branches").putInt("invalid", 1);
        var recovered = codec.parse(NbtOps.INSTANCE, damaged).getOrThrow();
        helper.assertTrue(recovered.battle() == null && recovered.var(11) == 1 && recovered.sw(7),
                "invalid checkpoint lost story data");
        StoryState pending = new StoryState();
        pending.setBattle(host.story.battle());
        try {
            helper.assertFalse(pending.beginNewGame(false, () -> helper.fail("unconfirmed start")), "lost pending battle");
            pending.beginNewGame(true, () -> { throw new IOException("missing map"); });
            helper.fail("failed transfer reported success");
        } catch (IOException expected) {
            helper.assertTrue(pending.battle() != null, "failed start cleared pending battle");
        }
        try {
            helper.assertTrue(pending.beginNewGame(true, () -> {}) && pending.battle() == null,
                    "confirmed restart kept old battle");
        } catch (IOException e) {
            helper.fail(e.toString());
        }
        var enemy = Bs2Mc.ENEMY.get().create(helper.getLevel(), EntitySpawnReason.EVENT);
        var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, helper.getLevel().registryAccess());
        helper.assertTrue(enemy.save(out), "field enemy no longer persistent");
        enemy.onStoryDeath(() -> {});
        helper.assertFalse(enemy.save(out), "story enemy leaked into chunk data");
        helper.succeed();
    }

    private static void commandCatalog(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var source = server.createCommandSourceStack().withSuppressedOutput();
        var state = StoryState.get(server);
        var dispatcher = server.getCommands().getDispatcher();
        int oldSen = state.var(38);
        int oldCount = state.count('i', 26);
        try {
            var matches = dispatcher.getCompletionSuggestions(dispatcher.parse("bs2 var сен", source)).join().getList();
            helper.assertTrue(matches.stream().anyMatch(s -> s.getText().equals("38") && s.getTooltip() != null),
                    "SEN missing from localized completion");
            server.getCommands().performPrefixedCommand(source, "bs2 sen 30");
            helper.assertTrue(state.var(38) == 30 && state.sw(15) && !state.sw(14), "SEN alias missed thresholds");
            server.getCommands().performPrefixedCommand(source, "bs2 var 38 -1");
            helper.assertTrue(state.var(38) == -1 && state.sw(14), "numeric var failed");
            state.add('i', 26, -oldCount);
            server.getCommands().performPrefixedCommand(source, "bs2 find item 26");
            helper.assertTrue(state.count('i', 26) == 0, "search modified bag");
            server.getCommands().performPrefixedCommand(source, "bs2 give item 26 5");
            helper.assertTrue(state.count('i', 26) == 5, "grant failed");
            server.getCommands().performPrefixedCommand(source, "bs2 item 26 -2");
            helper.assertTrue(state.count('i', 26) == 3, "legacy command failed");
            server.getCommands().performPrefixedCommand(source, "bs2 give item 9999");
            helper.assertTrue(state.count('i', 9999) == 0, "invalid item created");
        } finally {
            state.setVar(38, oldSen);
            state.add('i', 26, oldCount - state.count('i', 26));
        }
        helper.succeed();
    }

    private static void newGameSafeRestart(GameTestHelper helper) {
        StoryState state = new StoryState();
        state.setSw(28, true);
        state.setVar(31, 52);
        state.add('i', 9, 2);
        state.setSelf(52, 23, "A", true);
        state.setName(2, "Grimm");
        state.setFlag("fog", "1");
        int version = state.version();
        try {
            state.beginNewGame(true, () -> { throw new IOException("missing start map"); });
            helper.fail("failed transfer reported success");
        } catch (IOException expected) {
            helper.assertTrue(state.sw(28) && state.var(31) == 52 && state.count('i', 9) == 2,
                    "failed transfer lost the switches, variables or bag");
            helper.assertTrue(state.self(52, 23, "A") && "Grimm".equals(state.name(2)) && "1".equals(state.flag("fog"))
                    && state.version() == version, "failed transfer changed event state");
        }
        try {
            helper.assertTrue(!state.beginNewGame(false, () -> helper.fail("unconfirmed transfer")), "old save reset");
            helper.assertTrue(state.beginNewGame(true, () ->
                    helper.assertTrue(state.version() == version, "reset before arrival")), "confirmed restart refused");
            helper.assertTrue(!state.sw(28) && state.var(31) == 0 && state.count('i', 9) == 0
                    && !state.self(52, 23, "A") && state.name(2) == null && state.flag("fog") == null, "incomplete restart");
            StoryState fresh = new StoryState();
            try {
                fresh.beginNewGame(false, () -> { throw new IOException("missing prologue"); });
                helper.fail("missing prologue reported success");
            } catch (IOException expected) {
                helper.assertTrue(fresh.version() == 0, "failed start changed fresh story");
            }
            helper.assertTrue(fresh.beginNewGame(false, () -> {}), "retry refused");
            var codec = StoryState.TYPE.codecFactory().create(helper.getLevel());
            fresh.step();
            fresh.step();
            var saved = codec.encodeStart(NbtOps.INSTANCE, fresh).getOrThrow();
            StoryState loaded = codec.parse(NbtOps.INSTANCE, saved).getOrThrow();
            helper.assertTrue(loaded.steps() == 2, "CE30 steps lost on reload");
            helper.assertTrue(!loaded.beginNewGame(false, () -> helper.fail("repeated transfer")), "double start after reload");
            helper.assertTrue(loaded.beginNewGame(true, () -> {}) && loaded.steps() == 0, "steps carried to new game");
        } catch (IOException ex) {
            helper.fail(ex.toString());
        }
        helper.succeed();
    }

    /** A lethal command 331 must follow the same death callback as a player's attack. */
    private static void troopEventKill(GameTestHelper helper) {
        helper.setBlock(BlockPos.ZERO, Blocks.STONE);
        var enemy = helper.spawnWithNoFreeWill(Bs2Mc.ENEMY.get(), new Vec3(0.5, 1, 0.5));
        enemy.setEnemy(1, true);
        enemy.matchFieldHeight(2F);
        helper.assertTrue(enemy.getBbHeight() == 2F && enemy.pictureHeight() == 2F, "field size lost on battle start");
        helper.assertTrue(enemy.getExperienceReward(helper.getLevel(), null) == 0, "vanilla XP on an RPG enemy");
        int[] callbacks = {0};
        enemy.onStoryDeath(() -> callbacks[0]++);
        enemy.addGameHp(-99999, false);
        helper.assertTrue(enemy.isAlive() && callbacks[0] == 0, "nonlethal 331 defeated a member");
        enemy.addGameHp(-99999, true);
        enemy.addGameHp(-99999, true);
        helper.assertTrue(!enemy.isAlive() && callbacks[0] == 1, "lethal 331 must record one defeat");
        helper.succeed();
    }

    /**
     * An enemy's charge on itself (the game's skill 161 "Gather Power Unbreakable", state 33 among its effects): no
     * Break stops it while it lasts; recover-all clears it.
     */
    private static void unbreakableCharge(GameTestHelper helper) {
        helper.setBlock(BlockPos.ZERO, Blocks.STONE);
        Bs2Enemy enemy = helper.spawnWithNoFreeWill(Bs2Mc.ENEMY.get(), new Vec3(0.5, 1, 0.5));
        enemy.setEnemy(1, true);
        var charge = Bs2Game.skill(161);
        helper.assertTrue(charge != null && charge.addsStates().stream().anyMatch(e -> e.dataId() == 33), "skill 161 adds state 33");
        helper.assertTrue(!enemy.unbreakableNow(), "not at first");
        enemy.selfBuff(helper.getLevel(), charge);
        helper.assertTrue(enemy.unbreakableNow(), "unbreakable after the charge");
        helper.assertTrue(!enemy.breakOpen(), "no Break opens it");
        // Field enemies have a vanilla entity tag instead of a troop slot.
        var level = helper.getLevel();
        var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        enemy.saveWithoutId(out);
        var tag = out.buildResult();
        var copy = Bs2Mc.ENEMY.get().create(level, EntitySpawnReason.LOAD);
        copy.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
        helper.assertTrue(copy.unbreakableNow() && enemy.battleStatus(1).buffs().equals(copy.battleStatus(1).buffs()),
                "loading a field enemy reset its charge or rerolled the expiry");
        copy.backHome(enemy.position(), 0);
        helper.assertTrue(copy.statesNow().isEmpty(), "rest left a field enemy charged");
        var buffs = tag.getListOrEmpty("EnemyBuffs");
        for (int i = 0; i < buffs.size(); i++) buffs.getCompoundOrEmpty(i).putLong("until", level.getGameTime() - 600);
        copy.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
        helper.assertTrue(copy.statesNow().isEmpty(), "expired field buffs returned after a long absence");
        enemy.recoverAll();
        helper.assertTrue(!enemy.unbreakableNow(), "recover all clears it");
        if (helper.getLevel().getServer() instanceof net.minecraft.gametest.framework.GameTestServer server) {
            enemy.setEnemy(184, true);
            enemy.selfBuff(helper.getLevel(), Bs2Game.skill(52));
            helper.assertTrue(enemy.statesNow().contains(32), "52 prepares the charge");
            var state = StoryState.get(server);
            boolean before = state.sw(24);
            try {
                state.setSw(24, true);
                enemy.breakEnemy();
                helper.assertFalse(enemy.statesNow().contains(32) || state.sw(24), "Break left the charge armed");
            } finally {
                state.setSw(24, before);
            }
        }
        helper.succeed();
    }

    /**
     * An instant-death skill is an execution: crimson, 2 s at least; one at full health loses 60% of max HP, one below
     * 30% dies.
     */
    private static void executionSparesTheHealthy(GameTestHelper helper) {
        for (int x = -1; x <= 4; x++) for (int z = -1; z <= 1; z++) helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        Bs2Enemy enemy = helper.spawn(Bs2Mc.ENEMY.get(), new Vec3(0.5, 1, 0.5));   // its AI runs the wind-up
        ServerPlayer healthy = survivalPlayerInLevel(helper, new Vec3(2.0, 1, 0.5)), weak = survivalPlayerInLevel(helper, new Vec3(2.0, 1, 0.8));
        Vec3 at1 = helper.absoluteVec(new Vec3(2.0, 1, 0.5)), at2 = helper.absoluteVec(new Vec3(2.0, 1, 0.8));
        helper.onEachTick(() -> {                         // pinned: two players side by side push each other apart
            if (healthy.isAlive()) healthy.teleportTo(at1.x, at1.y, at1.z);
            if (weak.isAlive()) weak.teleportTo(at2.x, at2.y, at2.z);
        });
        var behead = new dev.bs2mc.data.SkillData(151, "behead", 1, "a.atk * 3 - b.def * 2", 20, 1, 1, 0, 1, "",
                List.of(new dev.bs2mc.data.SkillData.Effect(21, 1, 0.3, 0)));
        helper.assertTrue(Moves.executes(behead), "an instant death is an execution");
        weak.setHealth(5.0F);
        enemy.forceAction(healthy, behead);
        var tg = enemy.telegraph();
        helper.assertTrue(tg.end() - tg.start() >= 40, "2 s to see it coming, " + (tg.end() - tg.start()) + " ticks");
        helper.assertTrue((tg.color() & 0xFFFFFF) == 0xB0001E, "crimson, " + Integer.toHexString(tg.color()));
        helper.succeedWhen(() -> {
            helper.assertTrue(enemy.phase() != Bs2Enemy.Phase.WINDUP, "not struck yet");
            helper.assertTrue(Math.abs(healthy.getHealth() - 8.0F) < 0.01F, "full health: 60% of 20 lost, health " + healthy.getHealth());
            helper.assertTrue(weak.isDeadOrDying(), "below 30%: dead, health " + weak.getHealth());
            helper.getLevel().getServer().getPlayerList().remove(healthy);
            helper.getLevel().getServer().getPlayerList().remove(weak);
        });
    }

    /** Frederick (enemy 10) at half HP opens Decapitate: a roar first - unhurt meanwhile, the phase named. */
    private static void frederickRoarsAtHalf(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Bs2Enemy boss = helper.spawnWithNoFreeWill(Bs2Mc.ENEMY.get(), new Vec3(0.5, 1, 0.5));
        helper.assertTrue(boss.setEnemy(10, true), "enemy 10 should exist");
        boss.setBoss(true);
        helper.assertTrue(boss.maxHp() > 29999 && boss.maxHp() < 30001, "a boss: 5000 × 6 HP, got " + boss.maxHp());
        boss.setHealth(boss.getMaxHealth() * 0.502F);   // one blow (148 ± 20% of 30000) takes it under half
        Player p = helper.makeMockPlayer(GameType.SURVIVAL);
        long now = level.getGameTime();
        var poison = new EnemyAfflictions.Saved(now + 40, List.of(new EnemyAfflictions.Effect(2, 2, now + 1200)));
        boss.restoreMagic(0, poison);
        boss.forceAction(p, Moves.PLAIN_ATTACK);
        helper.assertTrue(boss.phase() == Bs2Enemy.Phase.WINDUP, "expected an attack to interrupt");
        PlayerCombat.recordSwing(p, now, 0.8F); // do not Break the wind-up before the roar
        boss.hurtServer(level, level.damageSources().playerAttack(p), 1.0F);
        helper.assertTrue(boss.spellStates().equals(poison), "an interrupted swing consumed a turn of poison");
        helper.assertTrue(boss.bossPhase() == 1, "half HP crossed: phase 2, got " + boss.bossPhase());
        helper.assertFalse(boss.acceptsSpell(), "a roar must block targeting before MP payment");
        float hp = boss.getHealth();
        boss.forgetHits();
        helper.assertFalse(boss.hurtServer(level, level.damageSources().playerAttack(p), 1.0F) && boss.getHealth() < hp, "unhurt while it roars");
        boss.forceAction(p, Bs2Game.skill(2));
        helper.assertTrue(boss.phase() == Bs2Enemy.Phase.GUARD && boss.spellStates().effects().getFirst().actions() == 1,
                "guard did not count as an action");
        boss.forceAction(p, Bs2Game.skill(7));
        helper.assertTrue(boss.spellStates().effects().isEmpty(), "wait did not use the last turn of poison");
        boss.setBoss(false);
        helper.succeed();
    }

    private static void partyWipeReload(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var players = server.getPlayerList();
        helper.assertTrue(server instanceof net.minecraft.gametest.framework.GameTestServer && players.getPlayers().isEmpty(),
                "wipe test needs an isolated GameTestServer");
        ServerPlayer leader = null, guest = null;
        try {
            leader = survivalPlayerInLevel(helper, new Vec3(1, 1, 1));
            guest = survivalPlayerInLevel(helper, new Vec3(2, 1, 1));
            dev.bs2mc.story.PartyWipeGameTest.run(helper, leader, guest);
        } finally {
            if (guest != null) players.remove(guest);
            if (leader != null) players.remove(leader);
        }
        helper.succeed();
    }

    /** Run the real bonfire and death events without moving other GameTests' players. */
    private static void bonfireEvents(GameTestHelper helper) {
        class Host implements Interpreter.Host {
            final StoryState story = new StoryState();
            int map, x, y, rests, heals, transfers, returns;
            boolean allowRest, hasPartyRest;
            public StoryState state() { return story; }
            public void message(String face, int index, int pos, String text, List<String> choices, int cancel) {}
            public boolean rest() { if (allowRest) rests++; return allowRest; }
            public void recover(int actor) { heals++; }
            public boolean returnToBonfire() { returns++; return hasPartyRest; }
            public void transfer(int map, int x, int y, int dir) {
                this.map = map;
                this.x = x;
                this.y = y;
                transfers++;
            }
            public int gameData(int type, int p1, int p2, int mapId, int eventId) {
                if (type == 7 && p1 == 0) return map;
                if (type == 5 && p1 == -1) return p2 == 0 ? x : y;
                return 0;
            }
            void run(int event, List<StoryData.Cmd> commands) {
                var i = new Interpreter(this, map, event, commands);
                for (int n = 0; n < 500 && i.running(); n++) {
                    i.tick();
                    if (i.awaiting()) i.answer(1); // leave the travel menu
                }
                helper.assertTrue(!i.running(), "bonfire event stalled at " + i.where());
            }
            void use(int event) { run(event, story.page(map, StoryData.event(map, event)).list()); }
            void common(int id) { run(0, StoryData.common(id).list()); }
        }
        for (int map : new int[] {53, 101}) {
            Host h = new Host();
            h.map = map;
            int event = map == 53 ? 13 : 2;
            h.story.setVar(31, 1);
            h.allowRest = true;
            h.use(event);
            helper.assertTrue(h.story.self(map, event, "A") && (map == 53 ? h.story.sw(129) : h.story.sw(127) && h.story.sw(128)),
                    "bonfire did not light on " + map);
            helper.assertTrue(h.rests == 0 && h.heals == 0 && h.story.var(31) == 1, "lighting rested on " + map);
            h.allowRest = false;
            h.use(event);
            helper.assertTrue(h.heals == 0 && h.story.var(31) == 1, "denied CE1 still healed or moved checkpoint");
            h.allowRest = true;
            h.x = map == 53 ? 50 : 21;
            h.y = map == 53 ? 52 : 21;
            h.use(event);
            helper.assertTrue(h.rests == 1 && h.heals == 1 && h.story.var(29) == h.x && h.story.var(30) == h.y
                    && h.story.var(31) == map, "wrong CE1 rest on " + map);
        }

        Host h = new Host();
        h.hasPartyRest = true;
        h.common(11);
        helper.assertTrue(h.story.sw(28) && h.map == 101 && h.transfers == 1 && h.returns == 0, "lost first Library visit");
        h.map = 1;
        h.x = 20;
        h.y = 59;
        h.common(2);
        h.map = 51;
        h.common(11);
        helper.assertTrue(h.returns == 1 && h.transfers == 1 && h.story.var(31) == 1 && h.story.var(39) == 2,
                "ordinary wipe lost its rest, overwrote CE2 or skipped death effects");
        h.hasPartyRest = false;
        h.common(11);
        helper.assertTrue(h.map == 1 && h.x == 20 && h.y == 59 && h.transfers == 2, "missing CE11 fallback");
        h.hasPartyRest = true;
        h.story.setVar(31, 42);
        h.story.setSw(223, true);
        h.common(11);
        helper.assertTrue(h.map == 19 && h.transfers == 3 && h.returns == 2, "lost map 42 exception");
        helper.succeed();
    }

    /** Resting at a bonfire heals to full and sets a forced respawn point in this dimension. */
    private static void bonfireRest(GameTestHelper helper) {
        BlockPos bonfire = BlockPos.ZERO;
        helper.setBlock(bonfire, Bs2Mc.BONFIRE.get());

        @SuppressWarnings("removal") // vanilla marks the mock server player for removal, but it is the only one with a connection
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        try {
            player.setHealth(5.0F);
            int mmp = dev.bs2mc.rpg.Hero.params(player)[1];
            if (mmp > 5) {                                    // MP spent by a skill, back at the bonfire
                dev.bs2mc.rpg.Hero.addMp(player, -5);
                helper.assertTrue(dev.bs2mc.rpg.Hero.mp(player) == mmp - 5, "MP should be " + (mmp - 5) + ", is " + dev.bs2mc.rpg.Hero.mp(player));
            }
            if (dev.bs2mc.rpg.Skills.raw(13) != null) {       // (with the game) a skill the story teaches is in the list, one it takes is not
                dev.bs2mc.rpg.Hero.learn(player, 13, true);
                helper.assertTrue(dev.bs2mc.rpg.Skills.known(player).contains(13), "a learned skill should be known");
                dev.bs2mc.rpg.Hero.learn(player, 13, false);
                helper.assertTrue(!dev.bs2mc.rpg.Skills.known(player).contains(13), "a forgotten skill should not be known");

                // The saw's art 117 costs 10 MP, unlike the free Break (13). A bare hand cannot claim it.
                dev.bs2mc.rpg.Hero.learn(player, 117, true);
                int mp = dev.bs2mc.rpg.Hero.mp(player);
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                helper.assertTrue(dev.bs2mc.rpg.Skills.use(player, 117), "failed to arm skill 117");
                helper.assertTrue(dev.bs2mc.rpg.Skills.takeArmed(player) == null
                        && dev.bs2mc.rpg.Hero.mp(player) == mp, "charged without a blade");
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bs2Mc.KNIGHT_SWORD.get()));
                var art = dev.bs2mc.rpg.Skills.takeArmed(player);
                helper.assertTrue(art != null && art.i("id") == 117 && dev.bs2mc.rpg.Skills.takeArmed(player) == null
                        && dev.bs2mc.rpg.Hero.mp(player) == mp - art.i("mp_cost"), "a blade must spend the charge once");
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                dev.bs2mc.rpg.Hero.learn(player, 117, false);
            }
            helper.useBlock(bonfire, player);
            helper.assertTrue(dev.bs2mc.rpg.Hero.mp(player) == mmp, "bonfire should refill MP");

            helper.assertTrue(player.getHealth() >= player.getMaxHealth(),
                    "bonfire should heal to full, health is " + player.getHealth());
            ServerPlayer.RespawnConfig respawn = player.getRespawnConfig();
            helper.assertTrue(respawn != null && respawn.forced(), "bonfire should set a forced respawn point");
            helper.assertTrue(respawn.respawnData().globalPos().dimension() == helper.getLevel().dimension(),
                    "respawn point should be in the bonfire's dimension");
        } finally {
            helper.getLevel().getServer().getPlayerList().remove(player);
        }
        helper.succeed();
    }

    /**
     * Enemy 3 (Headless Knight, picture "4", 162×190 px, 700 HP, ATK 90) takes its name, stats and size from the game,
     * and keeps them through saving and loading.
     */
    /** What the mod reads from the game's Ruby scripts: the roaming monsters' settings, the bonfires one travels to. */
    private static void settingsFromScripts(GameTestHelper helper) {
        var normal = dev.bs2mc.story.Symbols.setting(1);       // 通常シンボル: notices at 3 cells, 4 running, stands
        helper.assertValueEqual(normal.range() + "/" + normal.dashRange() + "/" + normal.idleMode(), "3/4/1", "symbol setting 1");
        var list = dev.bs2mc.story.Bonfires.all();
        helper.assertTrue(list.size() > 20, "bonfires in the travel list, got " + list.size());
        var crash = list.stream().filter(b -> b.index() == 1).findFirst().orElse(null);
        helper.assertTrue(crash != null && crash.mapId() == 1 && crash.x() == 20 && crash.y() == 59 && crash.switchId() == 128,
                "MOVE_LIST[1]: the crash room, map 1 (20, 59), switch 128 - got " + crash);
        helper.succeed();
    }

    private static void enemyFromGame(GameTestHelper helper) {
        Bs2Enemy enemy = helper.spawnWithNoFreeWill(Bs2Mc.ENEMY.get(), BlockPos.ZERO);
        helper.assertTrue(enemy.setEnemy(3, true), "enemy 3 should exist");
        helper.assertTrue(enemy.getCustomName() != null && enemy.getCustomName().getString().equals("Безголовый рыцарь"),
                "name from Enemies.rvdata2, got " + enemy.getCustomName());
        helper.assertTrue(enemy.battler().equals("4"), "picture name");
        helper.assertTrue(enemy.getMaxHealth() == 70.0F && enemy.getHealth() == 70.0F, "700 HP × 0.1, got " + enemy.getMaxHealth());
        // 190 px / 105 = 1.81 m tall, × 4/3 blocks per metre = 2.41 blocks; 162 px wide -> 2.06 blocks
        float h = 190F / 105F * Bs2Enemy.BLOCKS_PER_METER, w = h * 162F / 190F;
        helper.assertTrue(Math.abs(enemy.pictureHeight() - h) < 1e-4 && Math.abs(enemy.pictureWidth() - w) < 1e-4,
                "billboard size " + enemy.pictureWidth() + "×" + enemy.pictureHeight());
        helper.assertTrue(Math.abs(enemy.getBbHeight() - h) < 1e-4, "hitbox as tall as the picture, got " + enemy.getBbHeight());

        enemy.setHealth(30.0F);
        TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, helper.getLevel().registryAccess());
        enemy.saveWithoutId(out);
        Bs2Enemy copy = Bs2Mc.ENEMY.get().create(helper.getLevel(), EntitySpawnReason.LOAD);
        copy.load(TagValueInput.create(ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), out.buildResult()));
        helper.assertTrue(copy.enemyId() == 3 && copy.battler().equals("4"), "id and picture survive saving");
        helper.assertTrue(copy.getHealth() == 30.0F && copy.getMaxHealth() == 70.0F, "wounds survive saving, got " + copy.getHealth());
        helper.assertTrue(Math.abs(copy.getBbHeight() - h) < 1e-4, "size survives saving");
        helper.succeed();
    }

    // ---- the fight ------------------------------------------------------------------------------------------
    private static void bossCounter(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Bs2Enemy boss = helper.spawn(Bs2Mc.ENEMY.get(), new Vec3(0.5, 1, 0.5));
        boss.setBoss(true);
        tough(boss);
        Player p = helper.makeMockPlayer(GameType.SURVIVAL);
        p.setPos(boss.getX() + 2, boss.getY(), boss.getZ());
        boss.forceAction(p, Moves.PLAIN_ATTACK);
        helper.assertTrue(boss.blowsLeft() >= 1 && boss.blowsLeft() <= 3, "combo length before impact");
        helper.assertTrue(boss.telegraph().covers(p.getX(), p.getZ(), 0.3), "near player warned");
        helper.assertFalse(boss.telegraph().covers(p.getX() + 6, p.getZ(), 0.3), "retreat clears warning");
        PlayerCombat.recordSwing(p, level.getGameTime(), 1);
        boss.hurtServer(level, level.damageSources().playerAttack(p), 1);
        helper.assertTrue(boss.braced() && boss.blowsLeft() == 0, "first interrupt clears combo and arms counter");
        boss.forceAction(p, Moves.PLAIN_ATTACK);
        Player guest = helper.makeMockPlayer(GameType.SURVIVAL);
        PlayerCombat.recordSwing(guest, level.getGameTime(), 1);
        boss.hurtServer(level, level.damageSources().playerAttack(guest), 1);
        helper.assertTrue(boss.phase() == Bs2Enemy.Phase.WINDUP, "second player cannot chain basic interrupts");
        helper.succeedWhen(() -> helper.assertFalse(boss.braced(), "released attack clears protection"));
    }

    private static void personalGodMode(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Player p = helper.makeMockPlayer(GameType.SURVIVAL);
        Player guest = helper.makeMockPlayer(GameType.SURVIVAL);
        Bs2Enemy boss = helper.spawnWithNoFreeWill(Bs2Mc.ENEMY.get(), new Vec3(3.5, 1, 0.5));
        tough(boss);
        boss.setBoss(true);
        PlaytestMode.set(p, true);
        try {
            float hp = p.getHealth();
            p.hurtServer(level, level.damageSources().fall(), 8);
            helper.assertTrue(p.getHealth() == hp, "fall damage blocked");
            p.hurtServer(level, level.damageSources().magic(), 3);
            helper.assertTrue(p.getHealth() == hp, "magic damage blocked");
            helper.assertTrue(PlayerCombat.takeBlow(level, p, boss, 50, false, true) == PlayerCombat.Outcome.EVADED,
                    "even a certain blow misses");
            guest.hurtServer(level, level.damageSources().magic(), 3);
            helper.assertTrue(guest.getHealth() < guest.getMaxHealth(), "other player remains vulnerable");
            boss.hurtServer(level, level.damageSources().playerAttack(guest), 1);
            helper.assertTrue(boss.isAlive(), "guest still has normal boss cap");
            if (dev.bs2mc.data.Bs2Game.state(10) != null) {
                boss.eventState(10, true);
                boss.hurtServer(level, level.damageSources().playerAttack(p), 1);
                helper.assertTrue(boss.isAlive() && boss.hpPercent() <= 1, "story transformation still possible");
                boss.eventState(10, false);
                boss.setHealth(boss.getMaxHealth());
                boss.forgetHits();
            }
            boss.forceAction(p, Moves.PLAIN_ATTACK);
            helper.assertFalse(boss.telegraph().none(), "visible attack before lethal hit");
            boss.hurtServer(level, level.damageSources().playerAttack(p), 1);
            helper.assertFalse(boss.isAlive(), "one legal hit kills the vulnerable form");
            helper.assertTrue(boss.telegraph().none() && boss.parts().isEmpty(), "death clears all warnings");
            boss.forceAction(p, Moves.PLAIN_ATTACK);
            helper.assertTrue(boss.phase() != Bs2Enemy.Phase.WINDUP, "dead enemy cannot restart a strike");
        } finally {
            PlaytestMode.set(p, false);
        }
        p.hurtServer(level, level.damageSources().magic(), 3);
        helper.assertTrue(p.getHealth() < p.getMaxHealth(), "off restores ordinary damage");
        helper.succeed();
    }


    private static List<dev.bs2mc.entity.AnimEntity> effectsOn(net.minecraft.world.entity.Entity target, int animation) {
        return target.level().getEntitiesOfClass(dev.bs2mc.entity.AnimEntity.class, target.getBoundingBox().inflate(3),
                effect -> effect.targetId() == target.getId() && effect.animation() == animation);
    }

    private static void weaponArtAnimation(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = survivalPlayerInLevel(helper, new Vec3(0.5, 1, 1.5));
        try {
            var enemy = helper.spawnWithNoFreeWill(Bs2Mc.ENEMY.get(), new Vec3(0.5, 1, 0.5));
            tough(enemy);
            Hero.learn(player, 117, true);
            Hero.addParam(player, 1, 100);
            Hero.addMp(player, 100);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bs2Mc.KNIGHT_SWORD.get()));
            int mp = Hero.mp(player);
            helper.assertTrue(Skills.use(player, 117) && effectsOn(enemy, 233).isEmpty(), "art before impact");
            var source = level.damageSources().playerAttack(player);
            helper.assertTrue(enemy.hurtServer(level, source, 1) && !enemy.hurtServer(level, source, 1), "one hit");
            enemy.forgetHits();
            helper.assertTrue(enemy.hurtServer(level, source, 1), "plain follow-up");
            var contacts = effectsOn(enemy, dev.bs2mc.entity.AnimEntity.STRIKE);
            helper.assertTrue(contacts.size() == 1, "only the accepted plain blade hit should add a contact");
            var arts = effectsOn(enemy, 233);
            helper.assertTrue(arts.size() == 1 && arts.getFirst().life == 8 && arts.getFirst().rate() == 2
                    && Hero.mp(player) == mp - 10, "one blade animation and cost");
            double hp = enemy.hp();
            helper.assertTrue(dev.bs2mc.story.StoryRunner.animateSkill(enemy, 218, false), "backstab effect");
            var stabs = effectsOn(enemy, 218);
            helper.assertTrue(stabs.size() == 1 && stabs.getFirst().rate() == 4 && stabs.getFirst().life == 9
                    && hp == enemy.hp(), "337 must leave damage to 331");
            enemy.discard();
            // The test chunk may start ticking entities after the GameTest clock.
            helper.succeedWhen(() -> {
                helper.assertTrue(arts.getFirst().isRemoved() && stabs.getFirst().isRemoved() && contacts.getFirst().isRemoved(),
                        "effect outlived target, ages " + arts.getFirst().tickCount + "/" + stabs.getFirst().tickCount);
                helper.assertTrue(arts.getFirst().tickCount == 1 && stabs.getFirst().tickCount == 1,
                        "must discard on first effect tick, not wait for animation timeout");
            });
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
    }

    private static void patrolOpeningStrike(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        for (boolean surprise : new boolean[] {false, true}) {
            Bs2Enemy enemy = helper.spawnWithNoFreeWill(Bs2Mc.ENEMY.get(), new Vec3(0.5, 1, 0.5));
            tough(enemy);
            PlayerCombat.recordSwing(player, level.getGameTime(), 1F);
            double before = enemy.hp(), expected = enemy.playerBlowBase(player) * (surprise ? 2 : 1);
            helper.assertTrue(enemy.openingStrike(level, player, surprise), "first patrol hit");
            double lost = before - enemy.hp();
            helper.assertTrue(lost >= expected * 0.79 && lost <= expected * 1.21,
                    "surprise=" + surprise + " expected " + expected + " lost " + lost);
            helper.assertTrue(enemy.getTarget() == player, "patrol noticed attacker");
            enemy.forgetHits();
            helper.assertFalse(enemy.openingStrike(level, player, true), "duplicate opening hit");
            enemy.discard();
        }
        Bs2Enemy boss = helper.spawnWithNoFreeWill(Bs2Mc.ENEMY.get(), new Vec3(0.5, 1, 0.5));
        boss.setBoss(true);
        helper.assertFalse(boss.openingStrike(level, player, false), "boss accepted a patrol hit");
        helper.succeed();
    }

    /** A straight run, a turn out of sight, then a closed room. No forced target or manual mob movement. */
    private static void patrolPursuit(GameTestHelper helper, boolean search) {
        // Keep the whole track inside the test's own ticking chunk.
        var origin = helper.absolutePos(BlockPos.ZERO);
        int dx = -(origin.getX() & 15), dz = -(origin.getZ() & 15);
        var previous = new java.util.HashMap<BlockPos, net.minecraft.world.level.block.state.BlockState>();
        Consumer<BlockPos> stone = p -> {
            p = p.offset(dx, 0, dz);
            previous.putIfAbsent(p, helper.getBlockState(p));
            helper.setBlock(p, Blocks.STONE);
        };
        for (int x = 0; x <= 15; x++) for (int z = 1; z <= 14; z++) stone.accept(new BlockPos(x, 7, z));
        for (int x = 0; x <= 9; x++) for (int y = 8; y <= 10; y++) stone.accept(new BlockPos(x, y, 4));
        var player = survivalPlayerInLevel(helper, search ? new Vec3(dx + 12.5, 8, dz + 12.5) : new Vec3(dx + 15.5, 8, dz + 2.5));
        var enemy = helper.spawn(Bs2Mc.ENEMY.get(), new Vec3(dx + 0.5, 8, dz + 2.5));
        enemy.snapTo(enemy.position(), -90, 0);
        enemy.setYBodyRot(-90);
        enemy.setYHeadRot(-90);
        enemy.onStoryDeath(() -> {});
        enemy.setPatrol(true);
        enemy.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0.2);
        var start = enemy.position();
        if (search) enemy.investigate(start.add(12, 0, 0));
        var corner = helper.absoluteVec(new Vec3(dx + 12.5, 8, dz + 12.5));
        // Use height for the two distance boundaries so both actors stay in this chunk.
        var near = helper.absoluteVec(new Vec3(dx + 1.5, 8, dz + 9.5));
        var turn = new StringBuilder();
        helper.onEachTick(() -> {
            player.setDeltaMovement(Vec3.ZERO);
            boolean done = false;
            try {
                // Wait for actual entity ticks before measuring acquisition and speed.
                helper.assertTrue(helper.getTick() < (search ? 115 : 315), "patrol stopped ticking at age " + enemy.tickCount);
                if (search) {
                    done = patrolSearch(helper, player, enemy, start);
                    if (done) helper.succeed();
                    return;
                }
                if (enemy.tickCount >= 40 && enemy.tickCount <= 90 && enemy.tickCount % 10 == 0) {
                    var path = enemy.getNavigation().getPath();
                    turn.append(" t").append(enemy.tickCount).append(" at ").append(enemy.position().subtract(start))
                            .append(" toward ").append(path == null || path.isDone() ? "none" : path.getNextEntityPos(enemy).subtract(start))
                            .append(" blocked=").append(enemy.horizontalCollision).append(" speed=").append(enemy.getSpeed())
                            .append(" target=").append(enemy.getTarget() == player);
                }
                switch (enemy.tickCount) {
                    case 5 -> helper.assertTrue(enemy.getTarget() == player, "missed a visible player");
                    case 10 -> helper.assertTrue(Math.abs(enemy.getSpeed() - 0.283) < 0.003, "far pace: " + enemy.getSpeed());
                    case 30 -> {
                        // 0.2 on stone: ~1.76 blocks/s walking, ~2.8 in pursuit, ~3.5 at 14+ blocks.
                        double ran = enemy.getX() - start.x;
                        helper.assertTrue(ran > 4.1 && ran < 4.9, "unexpected distance after 30 ticks: " + ran);
                        player.teleportTo(enemy.getX() + 6.5, start.y, start.z);
                    }
                    case 40 -> {
                        helper.assertTrue(Math.abs(enemy.getSpeed() - 0.253) < 0.003, "near pace: " + enemy.getSpeed());
                        player.teleportTo(corner.x, corner.y, corner.z);
                        helper.assertFalse(enemy.hasLineOfSight(player), "turn did not break sight");
                    }
                    case 45 -> helper.assertTrue(player.blockPosition().equals(enemy.getNavigation().getTargetPos()),
                            "still pursuing the previous position");
                    case 90 -> {
                        helper.assertTrue(enemy.getTarget() == player && enemy.hasLineOfSight(player)
                                && enemy.getZ() > start.z + 2, "did not round the corner:" + turn);
                        for (int x = 11; x <= 13; x++) for (int z = 11; z <= 13; z++) if (x != 12 || z != 12)
                            for (int y = 8; y <= 10; y++) stone.accept(new BlockPos(x, y, z));
                    }
                    case 160 -> helper.assertTrue(enemy.getTarget() == player && !enemy.hasLineOfSight(player),
                            "lost the player too soon");
                    case 205 -> {
                        helper.assertTrue(enemy.getTarget() == null, "kept tracking through a sealed wall");
                        player.teleportTo(near.x, near.y + 26, near.z);
                    }
                    case 215 -> {
                        helper.assertTrue(enemy.hasLineOfSight(player) && enemy.getTarget() == null,
                                "pursuit range leaked into initial detection");
                        player.teleportTo(near.x, near.y, near.z);
                    }
                    case 220 -> {
                        helper.assertTrue(enemy.getTarget() == player, "visible player was not reacquired");
                        player.teleportTo(near.x, near.y + 26, near.z);
                    }
                    case 225 -> {
                        double gap = enemy.distanceTo(player);
                        helper.assertTrue(gap > 24 && gap < 32 && enemy.getTarget() == player,
                                "dropped a fleeing player at distance " + gap);
                        player.teleportTo(near.x, near.y + 34, near.z);
                    }
                    case 230 -> {
                        helper.assertTrue(enemy.getTarget() == null, "kept chasing beyond 32 blocks");
                        helper.succeed();
                        done = true;
                    }
                }
            } catch (RuntimeException | Error failure) {
                done = true;
                throw failure;
            } finally {
                if (done) {
                    helper.getLevel().getServer().getPlayerList().remove(player);
                    enemy.discard();
                    previous.forEach(helper::setBlock);
                }
            }
        });
    }

    /** The player rounded the corner before spawn. Search until a visible target takes priority. */
    private static boolean patrolSearch(GameTestHelper helper, ServerPlayer player, Bs2Enemy enemy, Vec3 start) {
        if (enemy.tickCount == 20) {
            helper.assertTrue(!enemy.hasLineOfSight(player) && enemy.getTarget() == null && enemy.telegraph().none(),
                    "the alert granted a target through a wall");
            helper.assertTrue(enemy.getX() > start.x + 1
                    && BlockPos.containing(start.add(12, 0, 0)).equals(enemy.getNavigation().getTargetPos()),
                    "did not investigate the last visible position");
            player.teleportTo(enemy.getX() + 2, start.y, start.z);
        }
        if (enemy.tickCount != 25) return false;
        helper.assertTrue(enemy.getTarget() == player && enemy.phase() == Bs2Enemy.Phase.WINDUP
                && enemy.getNavigation().isDone(), "kept searching instead of attacking the visible player");
        return true;
    }

    /**
     * Break: a weak swing during a wind-up does not break it, a charged one does (stagger); a charged swing on the
     * staggered enemy is the big attack - double damage - and it gets up.
     */
    private static void breakAndBigAttack(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Bs2Enemy enemy = helper.spawnWithNoFreeWill(Bs2Mc.ENEMY.get(), new Vec3(0.5, 1, 0.5));
        tough(enemy);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        long now = level.getGameTime();

        enemy.forceAction(player, Moves.PLAIN_ATTACK);
        helper.assertTrue(enemy.phase() == Bs2Enemy.Phase.WINDUP, "forced action winds up, phase " + enemy.phase());
        helper.assertTrue(enemy.breakOpen(), "a fresh wind-up is open to Break");

        PlayerCombat.recordSwing(player, now, 0.3F);
        enemy.hurtServer(level, level.damageSources().playerAttack(player), 1.0F);
        helper.assertTrue(enemy.phase() == Bs2Enemy.Phase.WINDUP, "a weak swing does not break, phase " + enemy.phase());

        PlayerCombat.recordSwing(player, now, 1.0F);
        enemy.forgetHits();
        enemy.hurtServer(level, level.damageSources().playerAttack(player), 1.0F);
        helper.assertTrue(enemy.phase() == Bs2Enemy.Phase.STAGGER, "a charged swing breaks, phase " + enemy.phase());

        double before = enemy.hp(), base = enemy.playerBlowBase(player);
        enemy.forgetHits();
        enemy.hurtServer(level, level.damageSources().playerAttack(player), 2.0F);
        double lost = before - enemy.hp();
        helper.assertTrue(lost >= 2 * base * 0.79 && lost <= 2 * base * 1.21, "big attack doubles the game's blow " + base + ", lost " + lost);
        helper.assertTrue(enemy.phase() == Bs2Enemy.Phase.RECOVER, "the big attack ends the stagger, phase " + enemy.phase());
        helper.succeed();
    }

    /**
     * Groggy: weak swings never Break, but each takes at most a tenth of the gauge; about ten of them empty it, and the
     * enemy is broken on its next tick (staggered) - even one whose Break rate is 0 would be.
     */
    /** Tests without the game: the default enemy (200 HP) falls to one blow of the hero (208); this one has 10000. */
    private static void tough(Bs2Enemy enemy) {
        enemy.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000.0);
        enemy.setHealth(1000.0F);
    }

    /** Ten plain swings use the whole bar (VR: 0.1 each); a dodge then fails; it comes back after the pause. */
    private static void staminaRunsOut(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Player p = helper.makeMockPlayer(GameType.SURVIVAL);
        long now = level.getGameTime();
        for (int i = 0; i < 10; i++) PlayerCombat.recordSwing(p, now - 20 + i, 0.5F);
        helper.assertTrue(PlayerCombat.stamina(p) <= PlayerCombat.EMPTY_STAMINA, "ten blows empty it, left " + PlayerCombat.stamina(p));
        helper.assertTrue(PlayerCombat.damageMult(p, now) == 0.5F, "the last of the stamina hits for half");
        helper.assertFalse(PlayerCombat.evade(p, now), "no dodge without stamina");
        PlayerCombat.refill(p);
        helper.assertTrue(PlayerCombat.evade(p, now), "a dodge with it");
        helper.assertTrue(Math.abs(PlayerCombat.stamina(p) - (1 - PlayerCombat.DODGE_STAMINA)) < 1e-9, "a dodge costs 0.15");
        helper.succeed();
    }

    private static void partyHitsAllLand(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Bs2Enemy enemy = helper.spawnWithNoFreeWill(Bs2Mc.ENEMY.get(), new Vec3(0.5, 1, 0.5));
        tough(enemy);
        long now = level.getGameTime();
        // three players hit it in one tick: all three land (Minecraft's 10 ticks of mercy would eat two)
        for (int i = 0; i < 3; i++) {
            Player p = helper.makeMockPlayer(GameType.SURVIVAL);
            PlayerCombat.recordSwing(p, now, 0.5F);
            float before = enemy.getHealth();
            enemy.hurtServer(level, level.damageSources().playerAttack(p), 1.0F);
            helper.assertTrue(enemy.getHealth() < before, "player " + (i + 1) + " of 3 hits in the same tick");
            if (i == 0) {
                before = enemy.getHealth();
                enemy.hurtServer(level, level.damageSources().playerAttack(p), 1.0F);
                helper.assertTrue(enemy.getHealth() == before, "the same player again at once does not");
            }
        }
        // a boss: one blow takes at most 8% of its HP however strong the player
        Bs2Enemy boss = helper.spawnWithNoFreeWill(Bs2Mc.ENEMY.get(), new Vec3(3.5, 1, 0.5));
        boss.setBoss(true);
        Player p = helper.makeMockPlayer(GameType.SURVIVAL);
        PlayerCombat.recordSwing(p, now, 1.0F);
        double before = boss.hp();
        boss.hurtServer(level, level.damageSources().playerAttack(p), 1.0F);
        double lost = before - boss.hp();
        helper.assertTrue(lost > 0 && lost <= boss.maxHp() * Bs2Enemy.BOSS_HIT_CAP + 1e-3, "a boss loses at most 8% a blow, lost " + lost + " of " + boss.maxHp());
        boss.setBoss(false);
        helper.succeed();
    }

    private static void groggyGaugeStuns(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Bs2Enemy enemy = helper.spawnWithNoFreeWill(Bs2Mc.ENEMY.get(), new Vec3(0.5, 1, 0.5));
        tough(enemy);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        long now = level.getGameTime();
        double max = enemy.groggyMax();
        helper.assertTrue(max > 0, "an enemy that can be stunned has a gauge, max " + max);
        helper.assertTrue(enemy.groggyLeft() == 1.0F, "the gauge starts full, " + enemy.groggyLeft());

        PlayerCombat.recordSwing(player, now, 0.5F);
        enemy.hurtServer(level, level.damageSources().playerAttack(player), 0.05F);
        double took = max - enemy.groggy();
        helper.assertTrue(took > 0 && took <= max * 0.1 + 1e-6, "one blow takes at most a tenth, took " + took + " of " + max);

        int blows = 1;
        while (enemy.groggy() > 0 && blows < 20) {
            PlayerCombat.recordSwing(player, now, 0.5F);
            enemy.forgetHits();
            enemy.hurtServer(level, level.damageSources().playerAttack(player), 0.05F);
            blows++;
        }
        helper.assertTrue(blows <= 11, "ten-odd blows empty it, took " + blows);
        helper.assertTrue(enemy.phase() != Bs2Enemy.Phase.STAGGER, "weak swings do not Break");
        helper.succeedWhen(() -> helper.assertTrue(enemy.phase() == Bs2Enemy.Phase.STAGGER,
                "an empty gauge staggers it, phase " + enemy.phase()));
    }

    /** A mock player standing at (x, 1, 0.5) of the test, with the knight sword, looking along {@code yaw}. */
    private static Player swordsman(GameTestHelper helper, double x, float yaw) {
        Player p = helper.makeMockPlayer(GameType.SURVIVAL);
        Vec3 at = helper.absoluteVec(new Vec3(x, 1, 0.5));
        p.snapTo(at.x, at.y, at.z, yaw, 0.0F);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bs2Mc.KNIGHT_SWORD.get()));
        helper.assertFalse(p.getMainHandItem().isDamageableItem(), "BS2 sword takes vanilla durability damage");
        return p;
    }

    /**
     * Guard: an enemy's blow from in front does half to a guarding player, nothing at all to one whose guard went up
     * just now (perfect guard: +20% health, blows ×1.5), and full to one guarding the other way.
     */
    private static void guardAndPerfectGuard(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        long now = level.getGameTime();
        Bs2Enemy enemy = helper.spawnWithNoFreeWill(Bs2Mc.ENEMY.get(), new Vec3(0.5, 1, 0.5));
        // yaw 90 looks towards -x, at the enemy
        Player plain = swordsman(helper, 3.5, 90), guard = swordsman(helper, 3.5, 90), perfect = swordsman(helper, 3.5, 90),
                away = swordsman(helper, 3.5, -90);
        for (Player p : new Player[] {guard, perfect, away}) {
            p.startUsingItem(InteractionHand.MAIN_HAND);
            helper.assertTrue(PlayerCombat.guarding(p), "holding use with the knight sword guards");
        }
        PlayerCombat.startGuard(guard, now - 20);
        PlayerCombat.startGuard(away, now - 20);
        PlayerCombat.startGuard(perfect, now);
        perfect.setHealth(10.0F);

        expect(helper, PlayerCombat.takeBlow(level, plain, enemy, 6.0F, true, false), PlayerCombat.Outcome.HIT, "no guard");
        expect(helper, PlayerCombat.takeBlow(level, guard, enemy, 6.0F, true, false), PlayerCombat.Outcome.GUARDED, "guard");
        expect(helper, PlayerCombat.takeBlow(level, perfect, enemy, 6.0F, true, false), PlayerCombat.Outcome.PERFECT, "perfect guard");
        expect(helper, PlayerCombat.takeBlow(level, away, enemy, 6.0F, true, false), PlayerCombat.Outcome.HIT, "guard facing away");

        float lostPlain = 20.0F - plain.getHealth(), lostGuard = 20.0F - guard.getHealth();
        helper.assertTrue(lostPlain > 0 && Math.abs(lostGuard * 2 - lostPlain) < 1e-3, "guard halves: " + lostGuard + " of " + lostPlain);
        helper.assertTrue(Math.abs(perfect.getHealth() - 14.0F) < 1e-3, "perfect guard: no damage, +4 health, got " + perfect.getHealth());
        helper.assertTrue(PlayerCombat.damageMult(perfect, now) == PlayerCombat.POWER_MULT, "perfect guard gives power");
        helper.assertTrue(PlayerCombat.damageMult(guard, now) == 1.0F, "a plain guard does not");

        Player untimed = swordsman(helper, 3.5, 90);
        untimed.startUsingItem(InteractionHand.MAIN_HAND);
        expect(helper, PlayerCombat.takeBlow(level, untimed, enemy, 6.0F, true, false), PlayerCombat.Outcome.GUARDED,
                "using a sword without a guard-start event must not grant a perfect guard");
        var clashes = level.getEntitiesOfClass(dev.bs2mc.entity.AnimEntity.class, guard.getBoundingBox().inflate(2),
                dev.bs2mc.entity.AnimEntity::clash);
        helper.assertTrue(clashes.size() == 3 && clashes.stream().filter(e -> e.animation() == dev.bs2mc.entity.AnimEntity.PARRY).count() == 1,
                "expected two shield impacts and one perfect guard at the point of contact");

        Player heavy = swordsman(helper, 3.5, 90);
        heavy.startUsingItem(InteractionHand.MAIN_HAND);
        PlayerCombat.startGuard(heavy, now - 20);
        expect(helper, PlayerCombat.takeBlow(level, heavy, enemy, 6.0F, false, false), PlayerCombat.Outcome.HIT, "a heavy blow through the guard");
        Player parry = swordsman(helper, 3.5, 90);
        parry.startUsingItem(InteractionHand.MAIN_HAND);
        PlayerCombat.startGuard(parry, now);
        expect(helper, PlayerCombat.takeBlow(level, parry, enemy, 6.0F, false, false), PlayerCombat.Outcome.PERFECT, "a perfect guard stops even a heavy blow");
        helper.succeed();
    }

    /** Evade: i-frames make a blow miss, but not a sure hit; the next dodge waits for its cool-down. */
    private static void evadeIframes(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        long now = level.getGameTime();
        Bs2Enemy enemy = helper.spawnWithNoFreeWill(Bs2Mc.ENEMY.get(), new Vec3(0.5, 1, 0.5));
        Player p = swordsman(helper, 3.5, 90);
        PlayerCombat.joining(p);
        Player ally = swordsman(helper, 2.5, 90);
        expect(helper, PlayerCombat.takeBlow(level, p, enemy, 6, false, true), PlayerCombat.Outcome.EVADED, "still loading");
        expect(helper, PlayerCombat.takeBlow(level, ally, enemy, 6, false, true), PlayerCombat.Outcome.HIT, "ally already playing");
        PlayerCombat.recordSwing(p, now, .5F);
        helper.assertFalse(PlayerCombat.loading(p), "attacking while loading kept protection");
        PlayerCombat.joining(p);
        PlayerCombat.arrived(p);
        helper.assertFalse(PlayerCombat.loading(p), "terrain loaded but grace did not end");
        helper.assertTrue(PlayerCombat.evade(p, now), "first dodge");
        helper.assertTrue(!PlayerCombat.evade(p, now + 1), "no second dodge during the cool-down");
        expect(helper, PlayerCombat.takeBlow(level, p, enemy, 6.0F, true, false), PlayerCombat.Outcome.EVADED, "dodged blow");
        helper.assertTrue(p.getHealth() == 20.0F, "a dodged blow does nothing");
        expect(helper, PlayerCombat.takeBlow(level, p, enemy, 6.0F, true, true), PlayerCombat.Outcome.HIT, "a sure hit ignores i-frames");
        helper.assertTrue(PlayerCombat.evade(p, now + PlayerCombat.EVADE_COOLDOWN), "dodge again after the cool-down");
        helper.succeed();
    }

    private static void expect(GameTestHelper helper, PlayerCombat.Outcome got, PlayerCombat.Outcome want, String what) {
        helper.assertTrue(got == want, what + ": expected " + want + ", got " + got);
    }

    /**
     * The whole loop: an enemy winds up its plain attack (a long fan in front of it) at a player 3 blocks off, and
     * when the wind-up runs out the player inside takes damage.
     */
    private static void enemyStrikesInZone(GameTestHelper helper) {
        for (int x = -2; x <= 6; x++) for (int z = -3; z <= 3; z++) helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        Bs2Enemy enemy = helper.spawn(Bs2Mc.ENEMY.get(), new Vec3(0.5, 1, 0.5));
        ServerPlayer player = survivalPlayerInLevel(helper, new Vec3(3.5, 1, 0.5));
        helper.onEachTick(() -> player.setDeltaMovement(Vec3.ZERO));
        enemy.forceAction(player, Moves.PLAIN_ATTACK);
        helper.assertTrue(enemy.phase() == Bs2Enemy.Phase.WINDUP, "winds up at once");
        helper.succeedWhen(() -> {
            helper.assertTrue(player.getHealth() < player.getMaxHealth(), "the blow has not landed yet");
            helper.getLevel().getServer().getPlayerList().remove(player);
        });
    }

    /**
     * A thrown bottle (skill 78, the game's "lob" look) comes down where the player stood as it was wound up: the
     * player steps away, the bottle lands in the spot - on a second player who stayed there, not on the first.
     */
    private static void lobLandsWherePlayerStood(GameTestHelper helper) {
        for (int x = -2; x <= 6; x++) for (int z = -3; z <= 7; z++) helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        Bs2Enemy enemy = helper.spawn(Bs2Mc.ENEMY.get(), new Vec3(0.5, 1, 0.5));
        ServerPlayer player = survivalPlayerInLevel(helper, new Vec3(3.5, 1, 0.5));
        ServerPlayer stayed = survivalPlayerInLevel(helper, new Vec3(3.5, 1, 0.5));
        enemy.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE).setBaseValue(8.0);   // not other tests' players
        // both are pinned where they stand (two players on one spot push each other apart)
        Vec3 spot = helper.absoluteVec(new Vec3(3.5, 1, 0.5)), away = helper.absoluteVec(new Vec3(3.5, 1, 6.5));
        long t0 = helper.getLevel().getGameTime();
        var bottle = new dev.bs2mc.data.SkillData(78, "lob", 1, "a.atk * 4 - b.def * 2", 20, 1, 1, 0, 1, "");
        enemy.forceAction(player, bottle);
        var first = enemy.telegraph();
        boolean started = enemy.phase() == Bs2Enemy.Phase.WINDUP && !first.none();
        helper.onEachTick(() -> {
            // A combo starts its next windup on the very tick the bottle lands, skipping RECOVER.
            boolean winding = enemy.phase() == Bs2Enemy.Phase.WINDUP && enemy.telegraph().start() == first.start();
            if (started && winding && helper.getTick() < LOB_TIMEOUT - 1) {
                Vec3 at = helper.getLevel().getGameTime() - t0 >= 2 ? away : spot;
                player.teleportTo(at.x, at.y, at.z);
                stayed.teleportTo(spot.x, spot.y, spot.z);
                player.setDeltaMovement(Vec3.ZERO);
                stayed.setDeltaMovement(Vec3.ZERO);
                return;
            }
            try {
                helper.assertTrue(started, "winds up at once");
                helper.assertTrue(first.radius() < 3.0, "a small circle where the player stands, r " + first.radius());
                helper.assertFalse(winding, "the first bottle did not land in time");
                helper.assertTrue(player.getHealth() >= player.getMaxHealth(), "the bottle should miss the player who stepped away");
                helper.assertTrue(stayed.getHealth() < stayed.getMaxHealth(), "the bottle should hit the one who stayed");
            } finally {
                // A failed assertion must not leave players in the next test's boss arena.
                helper.getLevel().getServer().getPlayerList().remove(player);
                helper.getLevel().getServer().getPlayerList().remove(stayed);
                enemy.discard();
            }
            helper.succeed();
        });
    }

    /**
     * The game's states on a player: a poison takes its share of max HP every turn (6 s) but never the last point;
     * a frostbite lowers MDF while it lasts; a blow wakes from sleep; a bonfire's rest clears them all.
     */
    private static void statesOnPlayer(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        ServerPlayer player = survivalPlayerInLevel(helper, new Vec3(0.5, 1, 0.5));
        var poison = new dev.bs2mc.data.StateData(2, "Яд", 0, 10, 10, 1, false, 100, " был отравлен!", " очищается от яда.",
                List.of(new dev.bs2mc.data.StateData.Feature(22, 7, -0.6)));
        var frost = new dev.bs2mc.data.StateData(162, "Обморожение", 0, 3, 4, 2, false, 100, "", "",
                List.of(new dev.bs2mc.data.StateData.Feature(21, 5, 0.8)));
        var sleep = new dev.bs2mc.data.StateData(6, "Сон", 4, 3, 5, 1, true, 100, " засыпает!", " пробуждается!", List.of());
        var rnd = level.getRandom();
        PlayerStates.add(level, player, poison, rnd);
        PlayerStates.add(level, player, frost, rnd);
        PlayerStates.add(level, player, sleep, rnd);
        helper.assertTrue(Math.abs(PlayerStates.paramRate(player, 5) - 0.8) < 1e-9, "frostbite: MDF x0.8");
        PlayerStates.struck(player, level.getGameTime(), rnd);
        helper.assertTrue(!PlayerStates.has(player, 6), "a blow wakes the player");
        helper.assertTrue(PlayerStates.has(player, 2), "but does not cure the poison");
        helper.onEachTick(() -> PlayerStates.tick(player));      // (a test player's own ticks may not run)
        long start = level.getGameTime();
        helper.succeedWhen(() -> {
            helper.assertTrue(level.getGameTime() - start > 2 * 20 * dev.bs2mc.data.StateData.TURN_SECONDS, "two turns have not passed");
            // 20 HP: -12 after the first turn, then only down to 1
            helper.assertTrue(Math.abs(player.getHealth() - 1.0F) < 1e-3, "poison leaves 1 HP, health " + player.getHealth());
            BonfireBlock.rest(level, helper.absolutePos(BlockPos.ZERO), player);
            helper.assertTrue(PlayerStates.states(player).isEmpty(), "a bonfire's rest clears every state");
            helper.getLevel().getServer().getPlayerList().remove(player);
        });
    }

    /**
     * Boss arena: the fog does not let a player inside out (they are put back in); when no one is left inside the
     * fight is lost - the fog lifts and the boss is healed.
     */
    private static void bossArenaFog(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (int x = -2; x <= 6; x++) for (int z = -2; z <= 2; z++) helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        // (no free will: it must not go for the players of the tests next to this one; a small arena, for the same reason)
        Bs2Enemy boss = helper.spawnWithNoFreeWill(Bs2Mc.ENEMY.get(), new Vec3(0.5, 1, 0.5));
        boss.setBoss(true);
        ServerPlayer player = survivalPlayerInLevel(helper, new Vec3(3.5, 1, 0.5));
        Vec3 c = boss.position();
        double r = 6;
        boss.startArena(level, c, r);
        helper.assertTrue(boss.arenaRadius() == (float) r, "the fog closes, r " + boss.arenaRadius());
        helper.runAfterDelay(3, () -> player.teleportTo(c.x + 10, c.y, c.z));
        helper.runAfterDelay(8, () -> {
            double d = Math.hypot(player.getX() - c.x, player.getZ() - c.z);
            helper.assertTrue(d < r, "the fog should send the player back in, at " + d);
            boss.setHealth(boss.getMaxHealth() / 2);
            helper.getLevel().getServer().getPlayerList().remove(player);
        });
        helper.runAfterDelay(10, () -> helper.succeedWhen(() -> {
            helper.assertTrue(boss.arenaRadius() == 0, "the fog lifts when no one is left inside");
            helper.assertTrue(boss.getHealth() >= boss.getMaxHealth(), "and the boss is healed");
        }));
    }

    /**
     * CLAUDE.md 9.11: resting at a bonfire brings the beaten field enemies back at home and sends the living ones home
     * healed; a beaten boss stays beaten.
     */
    private static void bonfireBringsEnemiesBack(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        EnemyRoster roster = EnemyRoster.get(level);
        Bs2Enemy fallen = helper.spawnWithNoFreeWill(Bs2Mc.ENEMY.get(), new Vec3(2.5, 1, 0.5));
        Bs2Enemy wounded = helper.spawnWithNoFreeWill(Bs2Mc.ENEMY.get(), new Vec3(4.5, 1, 0.5));
        Bs2Enemy boss = helper.spawnWithNoFreeWill(Bs2Mc.ENEMY.get(), new Vec3(6.5, 1, 0.5));
        boss.setBoss(true);
        for (Bs2Enemy e : new Bs2Enemy[] {fallen, wounded, boss}) roster.add(e);
        Vec3 fallenHome = fallen.position(), woundedHome = wounded.position();
        java.util.UUID fallenId = fallen.getUUID();

        fallen.kill(level);
        boss.kill(level);
        wounded.setHealth(5.0F);
        wounded.teleportTo(woundedHome.x + 3, woundedHome.y, woundedHome.z);
        helper.assertTrue(roster.entries().stream().filter(EnemyRoster.Entry::dead).count() >= 2, "deaths are on the roster");

        helper.setBlock(BlockPos.ZERO, Bs2Mc.BONFIRE.get());
        @SuppressWarnings("removal")
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        try {
            helper.useBlock(BlockPos.ZERO, player);
        } finally {
            level.getServer().getPlayerList().remove(player);
        }

        var back = level.getEntitiesOfClass(Bs2Enemy.class, new net.minecraft.world.phys.AABB(fallenHome, fallenHome).inflate(0.5),
                e -> e.isAlive() && !e.getUUID().equals(fallenId));
        helper.assertTrue(back.size() == 1, "the fallen enemy is back at home, found " + back.size());
        helper.assertTrue(wounded.getHealth() == wounded.getMaxHealth(), "the living one is healed, " + wounded.getHealth());
        helper.assertTrue(wounded.position().distanceTo(woundedHome) < 0.01, "and back home, at " + wounded.position());
        helper.assertTrue(roster.entries().stream().anyMatch(e -> e.boss() && e.dead()), "the boss stays beaten");
        helper.assertTrue(level.getEntitiesOfClass(Bs2Enemy.class, boss.getBoundingBox().inflate(1), Bs2Enemy::isAlive).isEmpty(),
                "no boss came back");
        helper.succeed();
    }

    /**
     * Co-op "при смерти": one lies down, enemies would not take them, an ally holding use on them raises them with
     * 30% HP (in steps, as the held key sends them); someone else's use does nothing.
     */
    private static void allyRaisesTheDying(GameTestHelper helper) {
        for (int x = -1; x <= 2; x++) for (int z = -1; z <= 1; z++) helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        ServerPlayer down = survivalPlayerInLevel(helper, new Vec3(0.5, 1, 0.5));
        ServerPlayer ally = survivalPlayerInLevel(helper, new Vec3(1.5, 1, 0.5));
        try {
            dev.bs2mc.story.PartyDeath.lieDown(down);
            helper.assertTrue(dev.bs2mc.story.PartyDeath.downed(down), "lies down");
            helper.assertTrue(down.getHealth() == 1.0F, "at 1 health, " + down.getHealth());
            helper.assertTrue(!dev.bs2mc.story.PartyDeath.use(down, ally), "one lying raises nobody");
            int steps = 0;
            while (dev.bs2mc.story.PartyDeath.downed(down) && steps < 300) {
                helper.assertTrue(dev.bs2mc.story.PartyDeath.use(ally, down), "the ally's use is taken");
                steps++;
            }
            helper.assertTrue(!dev.bs2mc.story.PartyDeath.downed(down), "raised after " + steps + " steps");
            helper.assertTrue(steps >= 60, "not at once: " + steps);
            helper.assertTrue(Math.abs(down.getHealth() - down.getMaxHealth() * 0.3F) < 0.01F, "30% HP, " + down.getHealth());
            helper.assertTrue(!dev.bs2mc.story.PartyDeath.use(ally, down), "once up, nothing to raise");
        } finally {
            helper.getLevel().getServer().getPlayerList().remove(down);
            helper.getLevel().getServer().getPlayerList().remove(ally);
        }
        helper.succeed();
    }

    private static void spellGroup(GameTestHelper helper) {
        // Place the sightlines above walls and entities left by adjacent game-test templates.
        int floor = (int) Skills.RANGE * 2 + 12;
        Vec3 origin = new Vec3(0.5, floor, 0.5);
        ServerPlayer caster = survivalPlayerInLevel(helper, origin);
        try {
            Hero.addParam(caster, 4, 20);
            Hero.addMp(caster, 100);
            int mp = Hero.mp(caster);
            Hero.learn(caster, 25, true);
            Hero.learn(caster, 29, true);
            caster.setYRot(0);
            caster.setXRot(0);
            var front = helper.spawnWithNoFreeWill(Bs2Mc.ENEMY.get(), origin.add(0, 0, 5));
            var side = helper.spawnWithNoFreeWill(Bs2Mc.ENEMY.get(), origin.add(-5, 0, 1));
            var hidden = helper.spawnWithNoFreeWill(Bs2Mc.ENEMY.get(), origin.add(4, 0, 4));
            for (var enemy : java.util.List.of(front, side, hidden)) enemy.setEnemy(13, true);
            for (int y = floor; y < floor + 4; y++) helper.setBlock(new BlockPos(2, y, 2), Blocks.STONE);
            double full = front.hp();
            helper.assertTrue(Skills.use(caster, 25) && front.hp() < full && side.hp() < full
                    && hidden.hp() == full && Hero.mp(caster) == mp - 12, "two visible foes, one behind wall");
            double afterArea = side.hp();
            front.recoverAll();
            // Keep the target alive through four rolls (55 each, ±20% against E13).
            Hero.addParam(caster, 4, 17 - Hero.params(caster)[4]);
            helper.assertTrue(Skills.use(caster, 29) && front.isAlive() && full - front.hp() >= 175
                    && full - front.hp() <= 265 && side.hp() == afterArea
                    && hidden.hp() == full && Hero.mp(caster) == mp - 40, "four draws on one foe for one cost");
            var effects = helper.getLevel().getEntitiesOfClass(dev.bs2mc.entity.AnimEntity.class,
                    front.getBoundingBox().inflate(3), e -> e.targetId() == front.getId() && e.animation() == 296);
            helper.assertTrue(effects.size() == 1, "one visual for repeated hits");
        } finally {
            for (int y = floor; y < floor + 4; y++) helper.setBlock(new BlockPos(2, y, 2), Blocks.AIR);
            helper.getLevel().getServer().getPlayerList().remove(caster);
        }
        helper.succeed();
    }

    private static void spellPoison(GameTestHelper helper) {
        // Keep the entire radius away from neighbouring templates and the other spell tests.
        Vec3 origin = new Vec3(0.5, Skills.RANGE * 3 + 16, 0.5);
        var caster = survivalPlayerInLevel(helper, origin);
        var door = helper.spawn(Bs2Mc.MAP_EVENT.get(), origin.add(0, 0, 3));
        var foes = new java.util.ArrayList<Bs2Enemy>();
        try {
            Hero.learn(caster, 35, true);
            Hero.addMp(caster, 20);
            int mp = Hero.mp(caster);
            caster.setYRot(0);
            caster.setXRot(0);
            var front = helper.spawnWithNoFreeWill(Bs2Mc.ENEMY.get(), origin.add(0, 0, 6));
            foes.add(front);
            front.setEnemy(13, true);
            door.place(MapEventEntity.PLANE, 1);
            door.show("!_doors", 3, 2, 1, true);
            helper.assertTrue(!Skills.use(caster, 35) && Hero.mp(caster) == mp && front.getTarget() == null,
                    "closed event door must cancel the cast before cost and aggro");
            door.show("!_doors", 3, 2, 1, false);
            for (int id : new int[]{42, 272, 212, 13}) {
                var enemy = helper.spawnWithNoFreeWill(Bs2Mc.ENEMY.get(), origin.add(foes.size() * 3, 0, 6));
                enemy.setEnemy(id, true);
                foes.add(enemy);
            }
            foes.get(4).eventState(25, true);
            // LegacyRandomSource seed 6144 rolls 0.281, between 0.5 and 0.5 × 0.3.
            for (var enemy : foes) enemy.getRandom().setSeed(6144L);
            helper.assertTrue(Skills.use(caster, 35) && Hero.mp(caster) == mp - 4, "one group poison cost");
            for (var enemy : foes) {
                helper.assertTrue(enemy.getTarget() == caster, "visible enemy missed: " + enemy.enemyId());
                helper.assertTrue(enemy.statesNow().contains(2) == (enemy == front), "wrong state rate on " + enemy.enemyId());
            }
            // Seed 4096 rolls 0.098. Resistance allows this hit, immunity still prevents it.
            for (var enemy : foes) enemy.getRandom().setSeed(4096L);
            helper.assertTrue(Skills.use(caster, 35) && Hero.mp(caster) == mp - 8
                    && foes.get(3).statesNow().contains(2) && !foes.get(1).statesNow().contains(2)
                    && !foes.get(2).statesNow().contains(2) && !foes.get(4).statesNow().contains(2), "partial resistance");
            var level = helper.getLevel();
            front.addGameMp(-50);
            var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
            front.saveWithoutId(out);
            var copy = Bs2Mc.ENEMY.get().create(level, EntitySpawnReason.LOAD);
            var tag = out.buildResult();
            copy.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
            helper.assertTrue(copy.mp() == 0 && copy.statesNow().contains(2) && copy.spellStates().equals(front.spellStates()),
                    "loading reset MP or the poison timer");
            tag.remove("EnemyMp");
            tag.remove("EnemyEffects");
            var legacy = Bs2Mc.ENEMY.get().create(level, EntitySpawnReason.LOAD);
            legacy.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
            helper.assertTrue(legacy.mp() == 50 && legacy.statesNow().isEmpty(), "legacy save defaults");
            // T174 p1 transforms before recovery. The two commands have distinct effects.
            legacy.setEnemy(185, true);
            legacy.restoreMagic(7, front.spellStates());
            legacy.setHealth(legacy.getMaxHealth() / 2);
            int remaining = Math.min(legacy.mp(), Bs2Game.enemy(184).mmp());
            legacy.transform(184);
            helper.assertTrue(legacy.enemyId() == 184 && legacy.mp() == remaining
                    && legacy.spellStates().equals(front.spellStates())
                    && Math.abs(legacy.getHealth() / legacy.getMaxHealth() - 0.5f) < 0.001f,
                    "336 reset health, MP or the poison timer before recovery");
            legacy.transform(-1);
            helper.assertTrue(legacy.enemyId() == 184 && legacy.mp() == remaining
                    && legacy.spellStates().equals(front.spellStates()), "unknown form corrupted the active enemy");
            legacy.recoverAll();
            helper.assertTrue(legacy.mp() == Bs2Game.enemy(184).mmp() && legacy.statesNow().isEmpty()
                    && legacy.getHealth() == legacy.getMaxHealth(), "334 must recover the new form");
            front.recoverAll();
            helper.assertTrue(front.mp() == 50 && front.statesNow().isEmpty(), "334 must restore MP and remove poison");
            copy.setUUID(UUID.randomUUID());
            // The six-block cast can cross the template's chunk boundary. Its neighbouring
            // chunk may stop ticking when the mock caster leaves, before the first pulse.
            copy.snapTo(helper.absoluteVec(origin), 0, 0);
            copy.setNoGravity(true);
            copy.setNoAi(true);
            helper.assertTrue(level.addFreshEntity(copy), "could not spawn the loaded target");
            helper.runAfterDelay(42, () -> {
                try {
                    helper.assertTrue(Math.round(copy.hp()) == 343 && copy.mp() == 0,
                            "first poison pulse after load: " + copy.hp() + " HP, " + copy.mp() + " MP at age " + copy.tickCount);
                    copy.eventState(2, false);
                    helper.assertFalse(copy.statesNow().contains(2), "333 must remove spell poison");
                    helper.succeed();
                } finally {
                    copy.discard();
                }
            });
        } finally {
            door.discard();
            for (var enemy : foes) enemy.discard();
            helper.getLevel().getServer().getPlayerList().remove(caster);
        }
    }

    private static void spellDrain(GameTestHelper helper) {
        // This one-tick test needs an empty spell radius after the kill. The tiny
        // empty structures are closer together than RANGE, even across batches.
        Vec3 origin = new Vec3(0.5, Skills.RANGE + 8, 0.5);
        ServerPlayer caster = survivalPlayerInLevel(helper, origin);
        try {
            Hero.addParam(caster, 1, 100);
            Hero.addParam(caster, 4, 30);
            Hero.addMp(caster, 40 - Hero.mp(caster));
            for (int id : new int[]{49, 50, 25}) Hero.learn(caster, id, true);
            caster.setYRot(0);
            caster.setXRot(0);
            var foe = helper.spawnWithNoFreeWill(Bs2Mc.ENEMY.get(), origin.add(0, 0, 4));
            foe.setEnemy(13, true);
            helper.assertTrue(foe.mp() == 50, "E13 base MP");
            foe.addGameMp(-43);
            double hp = foe.hp();
            helper.assertTrue(Skills.use(caster, 50) && foe.mp() == 0 && Hero.mp(caster) == 37
                    && foe.hp() == hp, "only seven MP available after the ten MP cost");
            var effects = helper.getLevel().getEntitiesOfClass(dev.bs2mc.entity.AnimEntity.class,
                    foe.getBoundingBox().inflate(3), e -> e.targetId() == foe.getId() && e.animation() == 49);
            helper.assertTrue(effects.size() == 1, "one animation attached to the target");
            foe.recoverAll();
            helper.assertTrue(foe.mp() == 50, "334 restores enemy MP");
            caster.setHealth(2);
            foe.addGameHp(20 - (int) foe.hp(), false);
            float maxGain = 21F * caster.getMaxHealth() / Hero.params(caster)[0];
            helper.assertTrue(Skills.use(caster, 49) && !foe.isAlive() && caster.getHealth() > 2
                    && caster.getHealth() <= 2 + maxGain && Hero.mp(caster) == 27, "overkill must not heal beyond lost HP");
            helper.assertFalse(Skills.use(caster, 25), "no live area target");
            helper.assertTrue(Hero.mp(caster) == 27, "no cost for a failed cast");
        } finally {
            helper.getLevel().getServer().getPlayerList().remove(caster);
        }
        helper.succeed();
    }

    private static void partyHeal(GameTestHelper helper) {
        ServerPlayer caster = survivalPlayerInLevel(helper, new Vec3(0.5, 1, 0.5));
        ServerPlayer ally = null;
        try {
            Hero.addParam(caster, 1, 100);
            Hero.addParam(caster, 4, 10);
            Hero.addMp(caster, 100);
            for (int id : new int[]{15, 31, 33, 34}) Hero.learn(caster, id, true);
            int mp = Hero.mp(caster);
            caster.setHealth(2);
            helper.assertTrue(Skills.use(caster, 15) && caster.getHealth() > 2 && Hero.mp(caster) == mp - 12, "solo heal");
            ally = survivalPlayerInLevel(helper, new Vec3(0.5, 1, 3.5));
            int guestMp = Hero.mp(ally);
            caster.setHealth(2);
            ally.setHealth(2);
            helper.assertTrue(Skills.use(caster, 15) && caster.getHealth() > 2 && ally.getHealth() > 2
                    && Hero.mp(caster) == mp - 24 && Hero.mp(ally) == guestMp, "two wounds, one cost");
            caster.setHealth(caster.getMaxHealth());
            ally.setHealth(2);
            var door = helper.spawn(Bs2Mc.MAP_EVENT.get(), new Vec3(0.5, 1, 2));
            try {
                door.place(MapEventEntity.PLANE, 1);
                door.show("!_doors", 3, 2, 1, true);
                helper.assertTrue(!Skills.use(caster, 15) && ally.getHealth() == 2 && Hero.mp(caster) == mp - 24,
                        "closed door hides the only wounded ally");
            } finally {
                door.discard();
            }
            helper.assertTrue(Skills.use(caster, 15) && ally.getHealth() > 2 && Hero.mp(caster) == mp - 36, "healthy caster");
            ally.setHealth(ally.getMaxHealth());
            helper.assertTrue(!Skills.use(caster, 15) && Hero.mp(caster) == mp - 36, "healthy party");
            helper.assertTrue(effectsOn(caster, 37).size() == 2 && effectsOn(ally, 37).size() == 2,
                    "one heal animation for each wound, none on a healthy player");

            caster.setYRot(0);
            caster.setXRot(0);
            PlayerStates.add(helper.getLevel(), ally, Bs2Game.state(2), ally.getRandom());
            PlayerStates.add(helper.getLevel(), caster, Bs2Game.state(2), caster.getRandom());
            helper.assertTrue(Skills.use(caster, 31) && PlayerStates.has(caster, 2) && !PlayerStates.has(ally, 2)
                    && Hero.mp(caster) == mp - 39, "cleanse the aimed ally only");
            helper.assertTrue(!Skills.use(caster, 31) && Hero.mp(caster) == mp - 39, "no removable state");
            caster.setYRot(180);
            helper.assertTrue(Skills.use(caster, 31) && !PlayerStates.has(caster, 2), "self cleanse");
            dev.bs2mc.story.PartyDeath.lieDown(ally);
            helper.assertTrue(!Skills.use(caster, 15) && !Skills.use(caster, 33) && !Skills.use(caster, 34)
                    && ally.getHealth() == 1 && dev.bs2mc.story.PartyDeath.downed(ally)
                    && Hero.mp(caster) == mp - 42, "no revival or charge");
            Hero.addMp(caster, 11 - Hero.mp(caster));
            caster.setHealth(2);
            helper.assertTrue(!Skills.use(caster, 15) && caster.getHealth() == 2 && Hero.mp(caster) == 11, "insufficient MP");
        } finally {
            if (ally != null) helper.getLevel().getServer().getPlayerList().remove(ally);
            helper.getLevel().getServer().getPlayerList().remove(caster);
        }
        helper.succeed();
    }

    /** A real server player in the level (in survival: it can be hurt), like vanilla's mock one, which is creative. */
    static ServerPlayer survivalPlayerInLevel(GameTestHelper helper, Vec3 relative) {
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "test-swordsman"), false);
        ServerPlayer player = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(new ChannelHandler[] {connection});
        helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        // a player whose client has not "loaded" yet takes no harm (Minecraft gives it a while); this one has none
        player.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
        Vec3 at = helper.absoluteVec(relative);
        player.teleportTo(at.x, at.y, at.z);
        return player;
    }

    private static void senThresholds(GameTestHelper helper) {
        StoryState state = new StoryState();
        var changes = new java.util.ArrayList<Integer>();
        Interpreter.Host host = new Interpreter.Host() {
            public StoryState state() { return state; }
            public void message(String face, int index, int position, String text, List<String> choices, int cancel) {}
            public void transfer(int map, int x, int y, int dir) {}
            public void senChanged(int value, int delta) { changes.add(delta); }
        };
        var codec = StoryState.TYPE.codecFactory().create(helper.getLevel());
        state.setSw(25, true);
        for (int n : new int[]{71, 70, 31, 30, 1, 0, -1, 1, 31, 71}) {
            state.setVar(38, n);
            helper.assertTrue(state.sw(14) == (n <= 0) && state.sw(15) == (n <= 30) && state.sw(16) == (n <= 70),
                    "SEN thresholds at " + n);
            state.setSw(14, true);
            state.setSw(15, false);
            state.setSw(16, false);
            var saved = (net.minecraft.nbt.CompoundTag) codec.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
            var loaded = codec.parse(NbtOps.INSTANCE, saved).getOrThrow();
            helper.assertTrue(loaded.sw(14) && !loaded.sw(15) && !loaded.sw(16), "explicit switches lost");
            saved.remove("sen_synced");
            var old = codec.parse(NbtOps.INSTANCE, saved).getOrThrow();
            helper.assertTrue(old.sw(14) && old.sw(15) == (n <= 30) && old.sw(16) == (n <= 70), "old save at " + n);
            state.setVar(38, n);
            helper.assertTrue(state.sw(14) == (n <= 0), "same-value write must refresh SEN");
        }
        var fresh = codec.parse(NbtOps.INSTANCE, new net.minecraft.nbt.CompoundTag()).getOrThrow();
        helper.assertTrue(!fresh.sw(14) && !fresh.sw(15) && !fresh.sw(16), "uninitialized SEN before prologue");
        new Interpreter(host, 1, 9, List.of(cmd(122, 0, 38, 38, 0, 0, 100), cmd(122, 0, 38, 38, 1, 0, 0),
                cmd(122, 0, 38, 38, 2, 0, 1), cmd(122, 0, 38, 38, 1, 0, 1))).tick();
        helper.assertTrue(changes.equals(List.of(-1, 1)), "silent reset vs increase to 100");
        if (Bs2Game.files() != null) {
            var cat = dev.bs2mc.story.StoryData.event(51, 95);
            var mirror = dev.bs2mc.story.StoryData.event(2, 58);
            state.setSw(107, true);
            state.setVar(38, 60);
            for (int stage : new int[]{0, 1}) {
                state.setSw(109, stage == 1);
                helper.assertTrue(state.page(51, cat) == cat.pages().get(stage == 0 ? 0 : 3), "cat at 60");
                for (int i = 1; i <= 2; i++) {
                    // I48 calls CE47, twice from 60 to reach both thresholds.
                    new Interpreter(host, 51, 0, dev.bs2mc.story.StoryData.common(47).list()).tick();
                    int page = i == 2 ? 7 : stage == 0 ? 1 : 5;
                    helper.assertTrue(state.var(38) == 60 - 30 * i && state.page(51, cat) == cat.pages().get(page)
                            && state.page(2, mirror) == mirror.pages().get(i - 1), "cat or mirror after CE47");
                }
                state.setVar(38, 60);
            }
            state.setVar(11, 1);
            helper.assertTrue(state.page(51, cat) == cat.pages().get(6), "progress hides early cat");
        }
        helper.succeed();
    }

    /**
     * The event interpreter on a list of its own (no game files): a switch, an if/else on it, a message with \\V[3]
     * put in and two choices (the second picked), a loop left with "break" when a variable reaches 3.
     */
    private static void storyBranchesAndChoices(GameTestHelper helper) {
        var state = new dev.bs2mc.story.StoryState();
        java.util.List<String> shown = new java.util.ArrayList<>();
        java.util.List<dev.bs2mc.story.StoryData.Cmd> list = java.util.List.of(
                cmd(121, 0, 5, 5, 0),
                cmd(111, 0, 0, 5, 0),
                cmd(122, 1, 3, 3, 0, 0, 7),
                cmd(411, 0),
                cmd(122, 1, 3, 3, 0, 0, 9),
                cmd(412, 0),
                cmd(101, 0, "Actor1", 1, 0, 2),
                cmd(401, 0, "Hello \\V[3]"),
                cmd(102, 0, java.util.List.of("A", "B"), 2),
                cmd(402, 0, 0, "A"),
                cmd(123, 1, "A", 0),
                cmd(0, 1),
                cmd(402, 0, 1, "B"),
                cmd(122, 1, 4, 4, 0, 0, 1),
                cmd(0, 1),
                cmd(404, 0),
                cmd(112, 0),
                cmd(122, 1, 6, 6, 1, 0, 1),
                cmd(111, 1, 1, 6, 0, 3, 1),
                cmd(113, 2),
                cmd(0, 2),
                cmd(412, 1),
                cmd(0, 1),
                cmd(413, 0),
                cmd(0, 0));
        var in = new dev.bs2mc.story.Interpreter(new dev.bs2mc.story.Interpreter.Host() {
            public dev.bs2mc.story.StoryState state() { return state; }
            public void message(String face, int faceIndex, int position, String text, java.util.List<String> choices, int cancel) {
                shown.add(face + "|" + text + "|" + choices);
            }
            public void transfer(int mapId, int x, int y, int dir) {}
        }, 1, 1, list);
        in.tick();
        helper.assertTrue(in.awaiting(), "waits on the message");
        helper.assertValueEqual(shown, java.util.List.of("Actor1|Hello 7|[A, B]"), "the message and its choices");
        in.answer(1);
        in.tick();
        helper.assertFalse(in.running(), "ran to the end");
        helper.assertValueEqual(state.var(3), 7, "if switch 5: var 3 = 7");
        helper.assertValueEqual(state.var(4), 1, "choice B: var 4 = 1");
        helper.assertFalse(state.self(1, 1, "A"), "choice A did not run");
        helper.assertValueEqual(state.var(6), 3, "the loop broke at 3");
        // a battle: the event waits for it, then takes the branch of its result (601 won / 603 lost)
        int[] result = {-1};
        java.util.List<dev.bs2mc.story.StoryData.Cmd> fight = java.util.List.of(
                cmd(301, 0, 0, 7, false, true),
                cmd(601, 0), cmd(122, 1, 7, 7, 0, 0, 1), cmd(0, 1),
                cmd(603, 0), cmd(122, 1, 7, 7, 0, 0, 2), cmd(0, 1),
                cmd(604, 0), cmd(0, 0));
        var fi = new dev.bs2mc.story.Interpreter(new dev.bs2mc.story.Interpreter.Host() {
            public dev.bs2mc.story.StoryState state() { return state; }
            public void message(String face, int faceIndex, int position, String text, java.util.List<String> choices, int cancel) {}
            public void transfer(int mapId, int x, int y, int dir) {}
            public dev.bs2mc.story.Interpreter.Battle battle(int troopId, boolean canEscape, boolean canLose, boolean boss, int mapId, int eventId) {
                return () -> result[0];
            }
        }, 1, 2, fight);
        fi.tick();
        helper.assertTrue(fi.fighting() && fi.running(), "waits for the battle");
        result[0] = 2;
        fi.tick();
        helper.assertFalse(fi.running(), "went on after it");
        helper.assertValueEqual(state.var(7), 2, "lost: the lose branch");
        // a number input as Nod's level-up asks it (CE 35): the range set by the game's script, the answer kept in it
        java.util.List<String> asked = new java.util.ArrayList<>();
        java.util.List<dev.bs2mc.story.StoryData.Cmd> number = java.util.List.of(
                cmd(355, 0, "set_number_range(0, $game_party.gold)"), cmd(103, 0, 26, 6), cmd(0, 0));
        var ni = new dev.bs2mc.story.Interpreter(new dev.bs2mc.story.Interpreter.Host() {
            public dev.bs2mc.story.StoryState state() { return state; }
            public void message(String face, int faceIndex, int position, String text, java.util.List<String> choices, int cancel) {
                asked.add(choices + "|" + cancel);
            }
            public void transfer(int mapId, int x, int y, int dir) {}
            public int gold() { return 500; }
        }, 1, 3, number);
        ni.tick();
        helper.assertValueEqual(asked, java.util.List.of("[0, 500, 6]|" + dev.bs2mc.story.Interpreter.NUMBER_INPUT), "asks a number up to the souls");
        ni.answer(9000);
        ni.tick();
        helper.assertValueEqual(state.var(26), 500, "no more than the souls one has");
        helper.assertFalse(ni.running(), "went on after the number");
        // select item (104): the chosen key item's id; the menu closed (135); scrolling text (105) as one message
        java.util.List<String> listed = new java.util.ArrayList<>();
        java.util.List<dev.bs2mc.story.StoryData.Cmd> sel = java.util.List.of(
                cmd(135, 0, 0), cmd(104, 0, 15), cmd(105, 0, 2, false), cmd(405, 0, "a"), cmd(405, 0, "b"), cmd(0, 0));
        var si = new dev.bs2mc.story.Interpreter(new dev.bs2mc.story.Interpreter.Host() {
            public dev.bs2mc.story.StoryState state() { return state; }
            public void message(String face, int faceIndex, int position, String text, java.util.List<String> choices, int cancel) {
                listed.add(text + choices);
            }
            public void transfer(int mapId, int x, int y, int dir) {}
            public java.util.List<Object[]> keyItems() { return java.util.List.of(new Object[] {40, "Key"}, new Object[] {41, "Rose"}); }
        }, 1, 4, sel);
        si.tick();
        helper.assertTrue(state.flag("noMenu") != null, "the menu closed");
        si.answer(1);
        si.tick();
        helper.assertValueEqual(state.var(15), 41, "the chosen key item");
        si.answer(0);
        si.tick();
        helper.assertValueEqual(listed, java.util.List.of("[Key, Rose]", "a\nb[]"), "the item list, then the text");
        helper.assertFalse(si.running(), "went on after the text");
        // joined choices (the game's script 選択肢拡張, the Cheshire cat's gift): two 102s in a row are one list of six,
        // one item is picked, and an item whose if(...) is false is left out
        java.util.List<String> offered = new java.util.ArrayList<>();
        java.util.List<dev.bs2mc.story.StoryData.Cmd> gift = java.util.List.of(
                cmd(102, 0, java.util.List.of("A", "B", "C", "D"), 0),
                cmd(402, 0, 0, "A"), cmd(122, 1, 8, 8, 1, 0, 1), cmd(0, 1),
                cmd(402, 0, 1, "B"), cmd(122, 1, 8, 8, 1, 0, 2), cmd(0, 1),
                cmd(402, 0, 2, "C"), cmd(122, 1, 8, 8, 1, 0, 4), cmd(0, 1),
                cmd(402, 0, 3, "D"), cmd(122, 1, 8, 8, 1, 0, 8), cmd(0, 1),
                cmd(404, 0),
                cmd(102, 0, java.util.List.of("E", "if(s[999])F"), 0),
                cmd(402, 0, 0, "E"), cmd(122, 1, 8, 8, 1, 0, 16), cmd(0, 1),
                cmd(402, 0, 1, "F"), cmd(122, 1, 8, 8, 1, 0, 32), cmd(0, 1),
                cmd(404, 0),
                cmd(122, 0, 9, 9, 0, 0, 1),
                cmd(0, 0));
        var gi = new dev.bs2mc.story.Interpreter(new dev.bs2mc.story.Interpreter.Host() {
            public dev.bs2mc.story.StoryState state() { return state; }
            public void message(String face, int faceIndex, int position, String text, java.util.List<String> choices, int cancel) {
                offered.add(String.valueOf(choices));
            }
            public void transfer(int mapId, int x, int y, int dir) {}
        }, 1, 5, gift);
        gi.tick();
        helper.assertValueEqual(offered, java.util.List.of("[A, B, C, D, E]"), "one list of the joined choices, F hidden");
        gi.answer(1);
        gi.tick();
        helper.assertValueEqual(state.var(8), 2, "only B given");
        helper.assertValueEqual(state.var(9), 1, "went on after the choices");
        var gi2 = new dev.bs2mc.story.Interpreter(new dev.bs2mc.story.Interpreter.Host() {
            public dev.bs2mc.story.StoryState state() { return state; }
            public void message(String face, int faceIndex, int position, String text, java.util.List<String> choices, int cancel) {}
            public void transfer(int mapId, int x, int y, int dir) {}
        }, 1, 6, gift);
        state.setVar(8, 0);
        gi2.tick();
        gi2.answer(4);
        gi2.tick();
        helper.assertValueEqual(state.var(8), 16, "only E (from the second list) given");
        state.setFlag("noMenu", null);
        // the game's Ruby lines (CE 221, 223 and the like): variables, the conditional, a loop, a call it does not know
        java.util.Map<Integer, Integer> vars = new java.util.HashMap<>(java.util.Map.of(38, 55, 204, 3, 14, 2));
        int[] added = new int[8];
        java.util.List<String> others = new java.util.ArrayList<>();
        var rw = new dev.bs2mc.story.Ruby.World() {
            public int var(int id) { return vars.getOrDefault(id, 0); }
            public void setVar(int id, int value) { vars.put(id, value); }
            public int items(int id) { return id == 9 ? 7 : 0; }
            public void gainItem(int id, int n) { vars.put(-id, n); }
            public int actor(int id, int what) { return what == -1 ? 5 : what == -2 ? 99 : 100 + what; }
            public void addParam(int actorId, int k, int v) { added[k] += v; }
        };
        dev.bs2mc.story.Ruby.run("""
                # SEN colour
                $game_variables[205] =
                  $game_variables[38] > 70 ? 3 :
                  $game_variables[38] > 30 ? 6 :
                  $game_variables[38] > 1 ? 14 : 2
                $game_party.gain_item($data_items[9], -
                $game_variables[204])
                actor = $game_actors[$game_variables[14]]
                actor.add_param(0, 20 * $game_variables[204])
                for i in 2..7
                  actor.add_param(i, 1)
                end
                rich_fog_start
                $game_variables[101] = actor.param(0)
                $game_variables[102]=((actor.max_level - actor.level).to_f / 10.0).ceil
                max = [$game_variables[204], 2].min
                $game_variables[103] = max if $game_variables[204] > max
                """, rw, others::add);
        helper.assertValueEqual(vars.get(205), 6, "SEN 55: colour 6");
        helper.assertValueEqual(vars.get(-9), -3, "3 green souls taken");
        helper.assertValueEqual(added[0], 60, "MHP +20 x 3");
        helper.assertValueEqual(added[2] + added[7], 2, "the loop: +1 to atk ... luk");
        helper.assertValueEqual(others, java.util.List.of("rich_fog_start"), "the weather line goes on as before");
        helper.assertValueEqual(vars.get(101), 100, "param(0)");
        helper.assertValueEqual(vars.get(102), 10, "(99 - 5) / 10, up");
        helper.assertValueEqual(vars.get(103), 2, "x if cond");
        helper.assertValueEqual(dev.bs2mc.story.Ruby.toInt(dev.bs2mc.story.Ruby.eval("$game_party.item_container(RPG::Item)[9]", rw)), 7, "a script's value");
        // the synthesis script's recipes (CE 7): turned on by the story's Ruby lines, asked about with ...?(id)
        java.util.Set<String> rcp = new java.util.HashSet<>();
        var recipes = new dev.bs2mc.story.Ruby.World() {
            public int var(int id) { return 0; }
            public void setVar(int id, int value) {}
            public void recipe(char kind, int id, boolean on) { if (on) rcp.add(kind + "" + id); else rcp.remove(kind + "" + id); }
            public boolean recipeOn(char kind, int id) { return rcp.contains(kind + "" + id); }
        };
        dev.bs2mc.story.Ruby.run("w_recipe_switch_on(102)\nw_recipe_switch_on(103)\nw_recipe_switch_off(103)\na_recipe_switch_on(7)", recipes, others::add);
        helper.assertValueEqual(rcp, java.util.Set.of("w102", "a7"), "recipes on and off");
        helper.assertTrue(dev.bs2mc.story.Ruby.truthy(dev.bs2mc.story.Ruby.eval("w_recipe_switch_on?(102)", recipes)), "asked: on");
        var w102 = dev.bs2mc.rpg.Synthesis.all().stream().filter(r -> r.kind() == 'w' && r.id() == 102).findFirst();
        if (!dev.bs2mc.rpg.Synthesis.all().isEmpty())                    // (with the game's scripts: its recipe for the Knight Sword +1)
            helper.assertValueEqual(w102.map(r -> r.parts().toString()).orElse(""),
                    "[Part[kind=i, id=26, count=1], Part[kind=w, id=101, count=1]]", "the recipe read from the game's script");
        // a move route: two steps right, a wait, a turn down; the event ends up two cells on, looking down
        var ev = new dev.bs2mc.story.StoryData.Event(9, "mover", 5, 5, java.util.List.of());
        var route = new dev.bs2mc.data.RObject("RPG::MoveRoute");
        java.util.List<Object> moves = new java.util.ArrayList<>();
        for (int[] m : new int[][] {{3}, {3}, {15, 6}, {16}, {0}}) {
            var mc = new dev.bs2mc.data.RObject("RPG::MoveCommand");
            mc.fields.put("code", m[0]);
            mc.fields.put("parameters", m.length > 1 ? java.util.List.<Object>of(m[1]) : java.util.List.of());
            moves.add(mc);
        }
        route.fields.put("list", moves);
        var done = dev.bs2mc.story.EventMotion.start(-77, ev, null, route);
        for (int t = 0; t < 200 && !done.getAsBoolean(); t++) dev.bs2mc.story.EventMotion.tick(-77, state, java.util.List.of());
        helper.assertTrue(done.getAsBoolean(), "the route ran out");
        helper.assertValueEqual(java.util.Arrays.toString(dev.bs2mc.story.EventMotion.cell(-77, 9)), "[7, 5]", "two cells right");
        helper.assertValueEqual(dev.bs2mc.story.EventMotion.of(-77, ev, null).dir, 2, "looking down");
        dev.bs2mc.story.EventMotion.forget(-77);
        // passage as the game: cell 0 floor, cell 1 a wall, cell 2 floor under a "star" tile (drawn over, says nothing),
        // cell 3 a fence closed only on its left side
        short[] flags = new short[8];
        flags[0] = 0x10;                       // (tile 0: the empty one, always a star in VX Ace)
        flags[1] = 0x0F;
        flags[2] = 0x10;
        flags[3] = 0x02;
        short[] tiles = new short[4 * 3];
        tiles[0] = 4;
        tiles[2] = 4;
        tiles[1] = 1;
        tiles[2 + 4 * 2] = 2;
        tiles[3] = 3;
        var pass = new dev.bs2mc.story.StoryData.Passage(4, 1, new dev.bs2mc.data.RTable(3, 4, 1, 3, tiles),
                new dev.bs2mc.data.TilesetData(1, "t", java.util.List.of(), flags));
        helper.assertTrue(pass.passable(0, 0, 6), "floor");
        helper.assertFalse(pass.passable(1, 0, 4), "a wall");
        helper.assertTrue(pass.passable(2, 0, 6), "a star tile over the floor");
        helper.assertFalse(pass.passable(3, 0, 4), "the fence's closed side");
        helper.assertTrue(pass.passable(3, 0, 8), "the fence's open side");
        helper.assertFalse(pass.passable(4, 0, 4), "off the map");
        helper.succeed();
    }

    private static dev.bs2mc.story.StoryData.Cmd cmd(int code, int indent, Object... params) {
        return new dev.bs2mc.story.StoryData.Cmd(code, indent, java.util.Arrays.asList(params));
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Bs2Mc.MODID, path);
    }
}
