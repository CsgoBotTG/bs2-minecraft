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
    public Bs2McClient(IEventBus modEventBus) {
        modEventBus.addListener(Bs2McClient::registerRenderers);
        EvadeKey.register(modEventBus);
        StatesHud.register(modEventBus);
        DevShotClient.register();                        // development only (-Dbs2mc.devShot=true)
    }

    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(Bs2Mc.ENEMY.get(), Bs2EnemyRenderer::new);
    }
}
