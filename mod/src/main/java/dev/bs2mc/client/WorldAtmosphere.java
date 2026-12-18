package dev.bs2mc.client;

import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bs2mc.map.MapLayout;
import dev.bs2mc.map.MapWorld;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.material.FogType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

/** Camera-local depth haze. Story pictures and arena walls are separate effects. */
final class WorldAtmosphere {
    private WorldAtmosphere() {}

    private static final RenderPipeline HORIZON = RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath("bs2mc", "pipeline/horizon"))
            .withDepthStencilState(DepthStencilState.DEFAULT).withCull(false).build();
    private static final RenderType ROOFS = RenderType.create("bs2mc_roofs", RenderSetup.builder(HORIZON).createRenderSetup());
    private static int lastMap, lastWidth, lastHeight;
    private static java.util.List<CityBackdrop.Panel> panels = java.util.List.of();

    static void register(IEventBus bus) {
        bus.addListener((RegisterRenderPipelinesEvent event) -> event.registerPipeline(HORIZON));
        NeoForge.EVENT_BUS.addListener(WorldAtmosphere::horizon);
        NeoForge.EVENT_BUS.addListener(WorldAtmosphere::fog);
        NeoForge.EVENT_BUS.addListener(WorldAtmosphere::settings);
    }

    private static void settings(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof VideoSettingsScreen) || !Bs2ClientConfig.SPEC.isLoaded()) return;
        for (var entry : event.getListenersList()) {
            if (entry instanceof OptionsList options) {
                options.addHeader(Component.literal("BS2"));
                options.addSmall(toggle("options.bs2mc.roofs", Bs2ClientConfig.DISTANT_ROOFS),
                        toggle("options.bs2mc.park_mist", Bs2ClientConfig.PARK_MIST),
                        toggle("options.bs2mc.torch_glow", Bs2ClientConfig.TORCH_GLOW),
                        toggle("options.bs2mc.ward_light", Bs2ClientConfig.WARD_LIGHT),
                        toggle("options.bs2mc.cottage_woods", Bs2ClientConfig.COTTAGE_WOODS));
                break;
            }
        }
    }

    private static OptionInstance<Boolean> toggle(String label, ModConfigSpec.BooleanValue config) {
        return OptionInstance.createBoolean(label, config.get(), value -> {
            config.set(value);
            Bs2ClientConfig.SPEC.save();
            if (config == Bs2ClientConfig.WARD_LIGHT) {
                ClientVox.clear();
                var mc = Minecraft.getInstance();
                if (mc.level != null) mc.levelRenderer.allChanged();
            }
        });
    }

    private static void horizon(SubmitCustomGeometryEvent event) {
        var scene = event.getLevelRenderState().cameraRenderState;
        var level = Minecraft.getInstance().level;
        if (level == null || level.dimension() != MapWorld.WONDERLAND
                || scene.fogType != FogType.NONE && scene.fogType != FogType.ATMOSPHERIC) return;
        var m = ClientMaps.at(scene.blockPos.getX(), scene.blockPos.getZ());
        if (m == null) return;
        boolean woods = CottageBackdrop.outside(m.mapId());
        if (woods ? !Bs2ClientConfig.COTTAGE_WOODS.get()
                : !CityBackdrop.city(m.mapId()) || !Bs2ClientConfig.DISTANT_ROOFS.get()) return;
        if (lastMap != m.mapId() || lastWidth != m.width() || lastHeight != m.height()) {
            lastMap = m.mapId();
            lastWidth = m.width();
            lastHeight = m.height();
            panels = woods ? CottageBackdrop.build(lastMap, lastWidth * MapLayout.BLOCKS, lastHeight * MapLayout.BLOCKS)
                    : CityBackdrop.build(lastMap, lastWidth * MapLayout.BLOCKS, lastHeight * MapLayout.BLOCKS);
        }
        var batch = panels;
        var stack = event.getPoseStack();
        stack.pushPose();
        stack.translate(m.ox() - scene.pos.x, m.oy() - scene.pos.y, m.oz() - scene.pos.z);
        event.getSubmitNodeCollector().submitCustomGeometry(stack, ROOFS, (pose, buffer) -> {
            for (var q : batch) {
                vertex(pose.pose(), buffer, q.a());
                vertex(pose.pose(), buffer, q.b());
                vertex(pose.pose(), buffer, q.c());
                vertex(pose.pose(), buffer, q.d());
            }
        });
        stack.popPose();
    }

    private static void vertex(Matrix4f pose, VertexConsumer buffer, CityBackdrop.Point p) {
        buffer.addVertex(pose, p.x(), p.y(), p.z()).setColor(p.colour());
    }

    private static void fog(ViewportEvent.RenderFog event) {
        if (!(event.getEnvironment() instanceof AtmosphericFogEnvironment)) return;
        var camera = event.getCamera();
        if (camera.entity().level().dimension() != MapWorld.WONDERLAND) return;
        var pos = camera.blockPosition();
        var map = ClientMaps.at(pos.getX(), pos.getZ());
        if (map == null) return;
        var fog = event.getFogData();
        if (CityBackdrop.city(map.mapId()) && Bs2ClientConfig.DISTANT_ROOFS.get()) {
            fog.environmentalStart = Math.min(fog.environmentalStart, 12);
            fog.environmentalEnd = Math.min(fog.environmentalEnd, 113);
            fog.color.set(0.118F, 0.095F, 0.133F, fog.color.w);
            return;
        }
        if (map.mapId() != 6 || !Bs2ClientConfig.PARK_MIST.get()) return;
        fog.environmentalStart = Math.min(fog.environmentalStart, 7);
        fog.environmentalEnd = Math.min(fog.environmentalEnd, 49);
        fog.color.set(0.135F, 0.175F, 0.178F, fog.color.w);
    }
}
