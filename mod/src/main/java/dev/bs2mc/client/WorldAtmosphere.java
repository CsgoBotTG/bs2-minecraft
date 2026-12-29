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
import java.util.List;

/** Camera-local depth haze. Story pictures and arena walls are separate effects. */
final class WorldAtmosphere {
    private WorldAtmosphere() {}

    private static final RenderPipeline HORIZON = RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath("bs2mc", "pipeline/horizon"))
            .withDepthStencilState(DepthStencilState.DEFAULT).withCull(false).build();
    private static final RenderType ROOFS = RenderType.create("bs2mc_roofs", RenderSetup.builder(HORIZON).createRenderSetup());
    private static MapLayout previous;
    private static boolean moonlit;
    private static List<CityBackdrop.Panel> shafts = List.of();
    private static List<LanternLight.Lamp> lamps = List.of();
    private static List<CityBackdrop.Panel> panels = List.of(), landmarks = List.of();

    static void clear() {
        previous = null;
        lamps = List.of();
        panels = landmarks = shafts = List.of();
        moonlit = false;
    }

    static void register(IEventBus bus) {
        MapPanorama.register(bus);
        NightSky.register(bus);
        WaterSurface.register(bus);
        bus.addListener((RegisterRenderPipelinesEvent event) -> event.registerPipeline(LanternGlow.PIPELINE));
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
                        toggle("options.bs2mc.cottage_woods", Bs2ClientConfig.COTTAGE_WOODS),
                        toggle("options.bs2mc.regions", Bs2ClientConfig.REGIONS),
                        toggle("options.bs2mc.panoramas", Bs2ClientConfig.MAP_PANORAMAS),
                        toggle("options.bs2mc.region_light", Bs2ClientConfig.REGION_LIGHT),
                        toggle("options.bs2mc.air", Bs2ClientConfig.AIR),
                        toggle("options.bs2mc.rooms", Bs2ClientConfig.ROOMS),
                        toggle("options.bs2mc.lanterns", Bs2ClientConfig.LANTERNS),
                        toggle("options.bs2mc.night_sky", Bs2ClientConfig.NIGHT_SKY));
                break;
            }
        }
    }

    private static OptionInstance<Boolean> toggle(String label, ModConfigSpec.BooleanValue config) {
        return OptionInstance.createBoolean(label, config.get(), value -> {
            config.set(value);
            Bs2ClientConfig.SPEC.save();
            if (config == Bs2ClientConfig.NIGHT_SKY && !value) NightSky.clear();
            if (config == Bs2ClientConfig.LANTERNS || config == Bs2ClientConfig.WARD_LIGHT || config == Bs2ClientConfig.REGION_LIGHT || config == Bs2ClientConfig.ROOMS) {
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
        LanternGlow.submit(event, m, level.getGameTime());
        var hall = GreatHall.at(m.mapId(),m.width(),m.height());
        if (hall != null) {
            if (!m.vox() || !Bs2ClientConfig.ROOMS.get() || scene.pos.y >= m.oy()+hall.height) return;
            if (previous != m) {
                var mesh = hall.build();
                panels = mesh.panels();
                lamps = mesh.lamps();
                shafts = hall == GreatHall.RIPON ? RiponVault.shafts() : List.of();
                previous = m;
            }
            submit(event,m,panels,false);
            if (!shafts.isEmpty() && Bs2ClientConfig.AIR.get()) submit(event,m,shafts,false,LanternGlow.GLOW);
            if (Bs2ClientConfig.LANTERNS.get()) LanternGlow.lights(event,m,level.getGameTime(),lamps,.69F);
            return;
        }
        if (m.mapId() == 101 && m.width() == 44 && m.height() == 50 && m.vox()
                && Bs2ClientConfig.ROOMS.get() && scene.pos.y < m.oy()+LibraryVault.HEIGHT) {
            submit(event, m, LibraryVault.PANELS, false);
            return;
        }
        if (m.mapId() == 175 && m.width() == 23 && m.height() == 25 && m.vox() && Bs2ClientConfig.ROOMS.get()) {
            submit(event, m, LastCorridor.PANELS, false);
            return;
        }
        if (m.mapId() == 6) {
            ParkGround.glow(event, m);
            return;
        }
        boolean woods = CottageBackdrop.outside(m.mapId());
        Region region = Region.at(m.mapId());
        RoomCeiling room = RoomCeiling.at(m.mapId());
        if (room != null) {
            if (!m.vox() || !Bs2ClientConfig.ROOMS.get() || scene.pos.y >= m.oy()+room.height()) return;
        } else if (region != null ? !Bs2ClientConfig.REGIONS.get()
                : woods ? !Bs2ClientConfig.COTTAGE_WOODS.get()
                : !CityBackdrop.city(m.mapId()) || !Bs2ClientConfig.DISTANT_ROOFS.get()) {
            var ocean = RegionSky.basicOcean(m.mapId(), Bs2ClientConfig.MAP_PANORAMAS.get());
            if (!ocean.isEmpty()) submit(event, m, ocean, true);
            WaterSurface.still(event, m, ROOFS);
            return;
        }
        boolean night = NightSky.submit(event, m.mapId(), level.getGameTime());
        boolean water = WaterSurface.submit(event, m);
        if (previous != m || moonlit != night) {
            moonlit = night;
            shafts = List.of();
            lamps = List.of();
            previous = m;
            int w = m.width()*MapLayout.BLOCKS, h = m.height()*MapLayout.BLOCKS;
            landmarks = RegionLandmarks.build(m.mapId(),w,h);
            if (room != null) panels = room.build(m);
            else if (region != null) panels = RegionSky.build(region, night);
            else if (woods) panels = CottageBackdrop.build(m.mapId(),w,h);
            else panels = CityBackdrop.build(m.mapId(),w,h,night);
        }
        submit(event, m, panels, region != null);
        if ((!water || m.mapId() == 9) && !landmarks.isEmpty()) submit(event, m, landmarks, false);
    }

    private static void submit(SubmitCustomGeometryEvent event, MapLayout m, List<CityBackdrop.Panel> batch, boolean sky) {
        submit(event, m, batch, sky, ROOFS);
    }

    private static void submit(SubmitCustomGeometryEvent event, MapLayout m, List<CityBackdrop.Panel> batch,
                               boolean sky, RenderType type) {
        var scene = event.getLevelRenderState().cameraRenderState;
        var stack = event.getPoseStack();
        stack.pushPose();
        if (sky) {
            // Keep the entire cylinder beyond terrain but within the far plane, even at low view distance.
            float scale = scene.depthFar * .0058F;
            stack.scale(scale, scale, scale);
        } else stack.translate(m.ox() - scene.pos.x, m.oy() - scene.pos.y, m.oz() - scene.pos.z);
        event.getSubmitNodeCollector().submitCustomGeometry(stack, type, (pose, buffer) -> {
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
        Region region = Region.at(map.mapId());
        if (region != null && Bs2ClientConfig.REGIONS.get()) {
            fog.environmentalStart = Math.min(fog.environmentalStart, 11);
            fog.environmentalEnd = Math.min(fog.environmentalEnd, region.range);
            int colour = region.fog;
            fog.color.set((colour >> 16 & 255)/255F, (colour >> 8 & 255)/255F, (colour & 255)/255F, fog.color.w);
            return;
        }
        if (map.mapId() != 6 || !Bs2ClientConfig.PARK_MIST.get()) return;
        // Wonderland inherits FOG_START_DISTANCE = 0. Taking min(0, 18) would
        // leave all three RichFog layers stacked over haze right at the eye.
        // Leave shorter visibility effects alone and fade before the loop replica ends.
        float far = ParkGround.DEPTH - 1;
        fog.environmentalStart = ScreenFx.richFogActive() && fog.environmentalEnd >= far
                ? 18 : Math.min(fog.environmentalStart, 7);
        fog.environmentalEnd = Math.min(fog.environmentalEnd, far);
        fog.color.set(0.135F, 0.175F, 0.178F, fog.color.w);
    }
}
