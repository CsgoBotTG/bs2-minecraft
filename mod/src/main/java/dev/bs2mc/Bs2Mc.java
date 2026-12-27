package dev.bs2mc;

import com.mojang.logging.LogUtils;
import dev.bs2mc.block.BonfireBlock;
import dev.bs2mc.combat.PlayerCombat;
import dev.bs2mc.combat.TelegraphData;
import dev.bs2mc.guide.world.GuideWorld;
import dev.bs2mc.guide.yard.GuideYard;
import dev.bs2mc.dev.DevShot;
import dev.bs2mc.diagnostics.PerformanceLog;
import dev.bs2mc.entity.Bs2Enemy;
import dev.bs2mc.item.KnightSwordItem;
import dev.bs2mc.net.EvadePayload;
import dev.bs2mc.test.Bs2McGameTests;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.slf4j.Logger;

/**
 * The mod's entry point. NeoForge creates this class when the game loads the mod (the id must match neoforge.mods.toml).
 *
 * Terms:
 *  - registry: Minecraft's list of everything of one kind (blocks, items...), each under an id like "bs2mc:bonfire".
 *  - DeferredRegister: NeoForge's helper that adds our entries to a registry at the right moment of loading.
 *  - mod event bus: where NeoForge announces loading steps to this mod (the registers listen on it).
 */
@Mod(Bs2Mc.MODID)
public class Bs2Mc {
    public static final String MODID = "bs2mc";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);
    public static final DeferredRegister.Entities ENTITIES = DeferredRegister.createEntities(MODID);
    /** How our own kinds of entity data travel to clients (an enemy's telegraph). */
    public static final DeferredRegister<EntityDataSerializer<?>> DATA_SERIALIZERS =
            DeferredRegister.create(NeoForgeRegistries.Keys.ENTITY_DATA_SERIALIZERS, MODID);

    static {
        DATA_SERIALIZERS.register("telegraph", () -> TelegraphData.SERIALIZER);
        DATA_SERIALIZERS.register("telegraph_list", () -> TelegraphData.LIST_SERIALIZER);
    }

    /**
     * Any enemy of the game: which one is chosen per entity (Bs2Enemy#setEnemy). The size here is only the
     * starting hitbox; each enemy then takes the size of its picture.
     */
    public static final DeferredHolder<EntityType<?>, EntityType<Bs2Enemy>> ENEMY = ENTITIES.registerEntityType("enemy",
            Bs2Enemy::new, MobCategory.MONSTER, b -> b.sized(0.8F, 2.4F).clientTrackingRange(10).updateInterval(1));   // every tick: a lunge must read on time

    /** One of the game's animations playing in the world (Show Animation 212): drawn by each client from its own game. */
    public static final DeferredHolder<EntityType<?>, EntityType<dev.bs2mc.entity.AnimEntity>> ANIM = ENTITIES.registerEntityType("anim",
            dev.bs2mc.entity.AnimEntity::new, MobCategory.MISC, b -> b.sized(4.0F, 4.0F).clientTrackingRange(10).updateInterval(20).noSummon().noSave());

    /** One of the game's events on a map (dev.bs2mc.story.MapEvents): its picture, a cell wide, in the way or not. */
    public static final DeferredHolder<EntityType<?>, EntityType<dev.bs2mc.entity.MapEventEntity>> MAP_EVENT = ENTITIES.registerEntityType("map_event",
            dev.bs2mc.entity.MapEventEntity::new, MobCategory.MISC, b -> b.sized(1.8F, 2.8F).clientTrackingRange(10).updateInterval(2).noSummon());   // (often: its steps read smoothly)

    /** Bonfire (костёр): rest to heal and set the respawn point - BLACK SOULS II's checkpoint. */
    public static final DeferredBlock<BonfireBlock> BONFIRE = BLOCKS.registerBlock("bonfire", BonfireBlock::new,
            p -> p.mapColor(MapColor.PODZOL).strength(-1.0F, 3600000.0F)    // unbreakable, like bedrock (adventure world)
                    .sound(SoundType.WOOD).lightLevel(state -> state.getValue(dev.bs2mc.block.BonfireBlock.LIT) ? 15 : 6).noOcclusion());
    public static final DeferredItem<BlockItem> BONFIRE_ITEM = ITEMS.registerSimpleBlockItem("bonfire", BONFIRE);
    /** A block of a map built from the game (/bs2 dev build): its look comes from the player's copy of the game. */
    public static final DeferredBlock<dev.bs2mc.block.TileBlock> TILE = BLOCKS.registerBlock("tile", dev.bs2mc.block.TileBlock::new,
            p -> p.mapColor(MapColor.STONE).strength(1.5F, 6.0F).sound(SoundType.STONE));
    /** A picture standing on a map (a tree, a stump): solid only over cells the game does not let one into, drawn by {@code client.TileModel}. */
    public static final DeferredBlock<dev.bs2mc.block.StandeeBlock> STANDEE = BLOCKS.registerBlock("standee", dev.bs2mc.block.StandeeBlock::new,
            p -> p.mapColor(MapColor.PLANT).noOcclusion().instabreak().sound(SoundType.GRASS).isViewBlocking((s, l, pos) -> false).isSuffocating((s, l, pos) -> false));

    /** An invisible wall over a map's cell the game does not let one into (map.MapBuilder.SHUT). */
    public static final DeferredBlock<dev.bs2mc.block.ShutBlock> SHUT = BLOCKS.registerBlock("shut", dev.bs2mc.block.ShutBlock::new,
            p -> p.mapColor(MapColor.NONE).strength(-1.0F, 3600000.0F).noLootTable().noOcclusion().isViewBlocking((s, l, pos) -> false)
                    .isSuffocating((s, l, pos) -> false).isValidSpawn((s, l, pos, t) -> false));

    /**
     * A first weapon (placeholder until weapons come from the game's Weapons.rvdata2): strikes, and guards while the
     * use button is held. sword(material, damage, speed): attack damage and speed on top of the material's (iron: +2).
     */
    public static final DeferredItem<KnightSwordItem> KNIGHT_SWORD = ITEMS.registerItem("knight_sword", KnightSwordItem::new,
            p -> p.sword(ToolMaterial.IRON, 3.0F, -2.4F)
                    .component(net.minecraft.core.component.DataComponents.UNBREAKABLE, net.minecraft.util.Unit.INSTANCE));

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.bs2mc"))
            .withTabsBefore(CreativeModeTabs.COMBAT)
            .icon(() -> BONFIRE_ITEM.get().getDefaultInstance())
            .displayItems((params, output) -> {
                output.accept(BONFIRE_ITEM.get());
                output.accept(KNIGHT_SWORD.get());
            }).build());

    public Bs2Mc(IEventBus modEventBus, ModContainer modContainer) {
        if (PerformanceLog.ENABLED) {
            var version = net.neoforged.fml.loading.FMLLoader.getCurrent().getVersionInfo();
            PerformanceLog.start(net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().resolve("logs"),
                    modContainer.getModInfo().getVersion().toString(), version.mcVersion(), version.neoForgeVersion());
        }
        modContainer.registerConfig(ModConfig.Type.COMMON, Bs2Config.SPEC);
        GuideWorld.RULES.register(modEventBus);
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        TABS.register(modEventBus);
        ENTITIES.register(modEventBus);
        DATA_SERIALIZERS.register(modEventBus);
        dev.bs2mc.rpg.HeldGear.register(modEventBus);
        modEventBus.addListener((EntityAttributeCreationEvent event) -> event.put(ENEMY.get(), Bs2Enemy.createAttributes().build()));
        // game events (not loading steps) arrive on NeoForge.EVENT_BUS
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> GuideWorld.commands(event.getDispatcher()));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.EntityTeleportEvent.TeleportCommand event) -> {
            if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp) dev.bs2mc.map.MapWorld.discontinuity(sp);
        });
        // a swing begins: remember how charged it was (Minecraft resets the charge before the blow lands)
        NeoForge.EVENT_BUS.addListener((AttackEntityEvent event) -> {
            var p = event.getEntity();
            if (!p.level().isClientSide()) PlayerCombat.recordSwing(p, p.level().getGameTime(), p.getAttackStrengthScale(0.5F));
        });
        // the game's states on players (poison...): they run out, hurt every turn, and go with death
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) -> {
            if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp) {
                dev.bs2mc.combat.PlayerStates.tick(sp);
                PlayerCombat.tick(sp);
                if (GuideWorld.active(sp)) {
                    GuideYard.tick(sp);
                    dev.bs2mc.rpg.Hero.tick(sp);
                    dev.bs2mc.rpg.HeldGear.tick(sp);
                    return;
                }
                dev.bs2mc.map.MapWorld.tick(sp);
                dev.bs2mc.rpg.Hero.tick(sp);
                dev.bs2mc.rpg.HeldGear.tick(sp);
                if (sp.tickCount % 3 == 0) dev.bs2mc.story.StoryRunner.hint(sp);
                dev.bs2mc.map.PlayerTorch.tick(sp);
            }
        });
        // the maps built in the level: to a player arriving in it
        NeoForge.EVENT_BUS.addListener(dev.bs2mc.combat.PlaytestMode::protect);
        NeoForge.EVENT_BUS.addListener(dev.bs2mc.map.MapWorld::protectStairs);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp) {
                if (GuideWorld.active(sp)) {
                    GuideWorld.join(sp);
                    return;
                }
                var before = sp.level();
                boolean landed = dev.bs2mc.map.PartyPosition.join(sp);
                // A cross-dimension teleport already sent the layout and effects via PlayerChangedDimensionEvent.
                if (sp.level() == before) dev.bs2mc.map.MapBuilder.send(sp);
                if (sp.connection.hasChannel(dev.bs2mc.net.WorldReadyPayload.TYPE)) PlayerCombat.joining(sp);
                dev.bs2mc.story.PartyDeath.loggedIn(sp, landed);
                dev.bs2mc.story.StoryRunner.recoverBattle(sp);
                dev.bs2mc.story.StoryRunner.joined(sp);
                if (sp.level() == before) dev.bs2mc.story.StoryRunner.effectsTo(sp);
            }
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp) {
                dev.bs2mc.combat.PlaytestMode.set(sp, false);
                dev.bs2mc.map.PlayerTorch.leave(sp);
                if (GuideWorld.active(sp)) {
                    GuideYard.leave(sp);
                    return;
                }
                dev.bs2mc.map.MapWorld.leave(sp);
                dev.bs2mc.story.StoryRunner.leave(sp);
                dev.bs2mc.rpg.Menus.leave(sp);
            }
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent event) -> {
            if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp) {
                if (GuideWorld.active(sp)) return;
                dev.bs2mc.map.MapBuilder.send(sp);
                dev.bs2mc.story.StoryRunner.effectsTo(sp);
            }
        });
        // An operator can still place a campaign bonfire using vanilla commands.
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) -> {
            if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp && GuideWorld.active(sp)
                    && sp.level().getBlockState(event.getPos()).is(BONFIRE.get())) event.setCanceled(true);
        });
        // co-op: holding use on an ally lying "при смерти" raises them (dev.bs2mc.story.PartyDeath)
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract event) -> {
            if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp && event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND
                    && !GuideWorld.active(sp) && dev.bs2mc.story.PartyDeath.use(sp, event.getTarget())) {
                event.setCanceled(true);
                event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            }
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.living.LivingDeathEvent event) -> {
            if (event.getEntity() instanceof net.minecraft.world.entity.player.Player p && !p.level().isClientSide())
                dev.bs2mc.combat.PlayerStates.clear(p);
            if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer pupil && GuideWorld.active(pupil)) {
                event.setCanceled(true);
                GuideYard.retry(pupil);
                return;
            }
            // in Wonderland: a ghost by the party, or the party's wipe (dev.bs2mc.story.PartyDeath), not the death screen
            if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp && dev.bs2mc.story.PartyDeath.died(sp))
                event.setCanceled(true);
        });
        // the game's events: the one running goes on, autoruns start (dev.bs2mc.story)
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) ->
            {
                if (GuideWorld.active(event.getServer())) return;
                dev.bs2mc.story.StoryRunner.tick(event.getServer());
                dev.bs2mc.story.MapEvents.tick(event.getServer());
                dev.bs2mc.story.PartyDeath.tick(event.getServer());
                dev.bs2mc.map.MapBuilder.tick(event.getServer());
            });
        // the maps: the first ones queued as the server starts, then built in the background (MapBuilder.tick)
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStartedEvent event) -> {
            dev.bs2mc.combat.Tune.load(event.getServer());
            GuideWorld.start(event.getServer());
            if (GuideWorld.active(event.getServer())) return;
            dev.bs2mc.map.MapBuilder.prebuild(event.getServer());
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent event) ->
            {
                dev.bs2mc.map.MapWorld.reset();
                dev.bs2mc.map.MapBuilder.reset();
                dev.bs2mc.story.StoryRunner.reset();
                dev.bs2mc.story.MapEvents.reset();
                dev.bs2mc.story.PartyDeath.reset();
                dev.bs2mc.rpg.Menus.reset();
            });
        modEventBus.addListener(EvadePayload::register);
        modEventBus.addListener(dev.bs2mc.net.GuidePayload::register);
        Bs2McGameTests.register(modEventBus);
        dev.bs2mc.guide.yard.GuideGameTests.register(modEventBus);
        DevShot.register();                              // development only (-Dbs2mc.devShot=true)
        LOGGER.info("BS2 Minecraft loaded");
    }
}
