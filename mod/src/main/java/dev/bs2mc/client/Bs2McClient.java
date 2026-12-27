package dev.bs2mc.client;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.dev.DevShotClient;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * The mod's client-only entry point (dist = CLIENT: a dedicated server never loads this class,
 * which matters because it has no rendering code at all).
 */
@Mod(value = Bs2Mc.MODID, dist = Dist.CLIENT)
public class Bs2McClient {
    public Bs2McClient(IEventBus modEventBus, net.neoforged.fml.ModContainer modContainer) {
        ClientDiagnostics.register(modEventBus);
        modContainer.registerConfig(net.neoforged.fml.config.ModConfig.Type.CLIENT, Bs2ClientConfig.SPEC);
        ScreenFx.register(modEventBus);
        CombatLight.register(modEventBus);
        WorldAtmosphere.register(modEventBus);
        modEventBus.addListener(Bs2McClient::registerRenderers);
        EvadeKey.register(modEventBus);
        GuideClient.register(modEventBus);
        TalkKey.register(modEventBus);
        FlaskKey.register(modEventBus);
        AvatarHands.register(modEventBus);
        MenuScreen.register(modEventBus);
        StatesHud.register(modEventBus);
        LocationTitle.register(modEventBus);
        ThreatHud.register(modEventBus);
        QuickSkillHud.register(modEventBus);
        // the maps built from the game: their tiles - the pack of sheets, the block model, the layouts from the server
        modEventBus.addListener(ClientVox::stitched);
        modEventBus.addListener((net.neoforged.neoforge.client.event.RegisterBlockStateModels event) -> {
            event.registerModel(net.minecraft.resources.Identifier.fromNamespaceAndPath(dev.bs2mc.Bs2Mc.MODID, "tile"), TileModel.Unbaked.MAP_CODEC);
            event.registerModel(net.minecraft.resources.Identifier.fromNamespaceAndPath(dev.bs2mc.Bs2Mc.MODID, "standee"), TileModel.Unbaked.STANDEE_CODEC);
        });
        modEventBus.addListener((net.neoforged.neoforge.event.AddPackFindersEvent event) -> {
            if (event.getPackType() == net.minecraft.server.packs.PackType.CLIENT_RESOURCES) {
                event.addRepositorySource(TilePack::load);
                event.addRepositorySource(GameAudio::load);
            }
        });
        dev.bs2mc.net.MapLayoutPayload.receiver = ClientMaps::set;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                (net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) -> {
                    ClientMaps.clear();
                    ClientVox.clear();
                    WorldAtmosphere.clear();
                });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(PartyView::render);
        GameAudio.register(modEventBus);
        Atmosphere.register();
        TravelScreen.register();
        DevShotClient.register();                        // development only (-Dbs2mc.devShot=true)
    }

    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(Bs2Mc.ENEMY.get(), Bs2EnemyRenderer::new);
        event.registerEntityRenderer(Bs2Mc.MAP_EVENT.get(), MapEventRenderer::new);
        event.registerEntityRenderer(Bs2Mc.ANIM.get(), AnimRenderer::new);
    }
}
