package dev.bs2mc.client;

import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.logging.LogUtils;
import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.map.MapWorld;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.level.material.FogType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

/** The map's own sky follows the camera, including on stairs and shafts. Only the current picture lives on the GPU. */
final class MapPanorama {
    private MapPanorama() {}

    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("bs2mc", "dynamic/map_panorama");
    private static final RenderPipeline SKY = RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath("bs2mc", "pipeline/map_panorama"))
            .withVertexShader("core/position_tex_color").withFragmentShader("core/position_tex_color")
            .withSampler("Sampler0").withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS)
            .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, false)).withCull(false).build();
    private static final RenderType SPHERE = RenderType.create("bs2mc_map_panorama",
            RenderSetup.builder(SKY).withTexture("Sampler0", TEXTURE).createRenderSetup());

    private static GameFiles source;
    private static int current, fog;
    private static String resident;
    private static CompletableFuture<PanoramaImage.Selection> pending;

    static void register(IEventBus bus) {
        bus.addListener((RegisterRenderPipelinesEvent event) -> event.registerPipeline(SKY));
        NeoForge.EVENT_BUS.addListener(MapPanorama::render);
        NeoForge.EVENT_BUS.addListener(MapPanorama::fog);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> clear());
    }

    private static int mapId(BlockPos pos) {
        var level = Minecraft.getInstance().level;
        if (level == null || level.dimension() != MapWorld.WONDERLAND || !Bs2ClientConfig.MAP_PANORAMAS.get()) return 0;
        var map = ClientMaps.at(pos.getX(), pos.getZ());
        return map != null && PanoramaImage.MAPS.contains(map.mapId()) ? map.mapId() : 0;
    }

    private static void release() {
        if (resident != null) Minecraft.getInstance().getTextureManager().release(TEXTURE);
        resident = null;
        fog = 0;
    }

    private static void clear() {
        release();
        source = null;
        current = 0;
        pending = null;
    }

    private static void select(int id) {
        GameFiles files = id == 0 ? null : Bs2Game.files();
        if (id != current || files != source) {
            // Crossing an edge repeatedly must not queue several full-size pictures at once.
            if (pending != null && !pending.isDone()) return;
            if (files == null || files != source) clear();
            current = id;
            source = files;
            if (files == null) return;
            String previous = resident;
            pending = CompletableFuture.supplyAsync(() -> {
                try {
                    return PanoramaImage.select(files, id, previous);
                } catch (IOException | RuntimeException e) {
                    LogUtils.getLogger().warn("Could not load panorama for map {}", id, e);
                    return null;
                }
            }, Util.nonCriticalIoPool());
        }
        // Only the active request can upload. Late results from a previous map are ordinary heap arrays.
        if (pending == null || !pending.isDone()) return;
        var selection = pending.join();
        pending = null;
        if (selection != null && selection.name().equals(resident)) return;
        release();
        if (selection == null) return;
        var image = selection.image();
        var texture = new DynamicTexture("BS2 map panorama", PanoramaImage.WIDTH, PanoramaImage.HEIGHT, false);
        NativeImage pixels = texture.getPixels();
        for (int y = 0; y < PanoramaImage.HEIGHT; y++) for (int x = 0; x < PanoramaImage.WIDTH; x++)
            pixels.setPixel(x, y, image.pixels()[y * PanoramaImage.WIDTH + x]);
        texture.upload();
        Minecraft.getInstance().getTextureManager().register(TEXTURE, texture);
        resident = selection.name();
        fog = image.fog();
    }

    private static void fog(ViewportEvent.RenderFog event) {
        if (fog == 0 || pending != null || !(event.getEnvironment() instanceof AtmosphericFogEnvironment)
                || mapId(event.getCamera().blockPosition()) != current) return;
        var colour = event.getFogData().color;
        colour.set((fog >> 16 & 255) / 255F, (fog >> 8 & 255) / 255F, (fog & 255) / 255F, colour.w);
    }

    private static void render(SubmitCustomGeometryEvent event) {
        var scene = event.getLevelRenderState().cameraRenderState;
        int id = mapId(scene.blockPos);
        select(id);
        // A retained texture belongs to the previous map until its name has been checked.
        if (id != current || pending != null || fog == 0) return;
        if (scene.fogType != FogType.NONE && scene.fogType != FogType.ATMOSPHERIC) return;
        float radius = scene.depthFar * .92F;
        var stack = event.getPoseStack();
        stack.pushPose();
        stack.scale(radius, radius, radius);
        event.getSubmitNodeCollector().submitCustomGeometry(stack, SPHERE, (pose, buffer) -> {
            for (int y = 0; y < ROWS; y++) for (int x = 0; x < COLS; x++) {
                GRID[y][x].emit(pose.pose(), buffer);
                GRID[y][x + 1].emit(pose.pose(), buffer);
                GRID[y + 1][x + 1].emit(pose.pose(), buffer);
                GRID[y + 1][x].emit(pose.pose(), buffer);
            }
        });
        stack.popPose();
    }

    private record Point(float x, float y, float z, float u, float v) {
        void emit(Matrix4f pose, VertexConsumer buffer) {
            buffer.addVertex(pose, x, y, z).setUv(u, v).setColor(-1);
        }
    }

    private static final int COLS = 80, ROWS = 32;
    private static final Point[][] GRID = sphere();

    private static Point[][] sphere() {
        var points = new Point[ROWS + 1][COLS + 1];
        for (int row = 0; row <= ROWS; row++) {
            double theta = Math.PI * row / ROWS;
            double radius = row == ROWS ? 0 : Math.sin(theta);
            float v = (.5F + (PanoramaImage.HEIGHT - 1) * row / (float) ROWS) / PanoramaImage.HEIGHT;
            for (int col = 0; col <= COLS; col++) {
                double phi = Math.TAU * (col % COLS) / COLS;
                points[row][col] = new Point((float) (radius * Math.sin(phi)), (float) Math.cos(theta),
                        (float) (-radius * Math.cos(phi)), col / (float) COLS, v);
            }
        }
        return points;
    }
}
