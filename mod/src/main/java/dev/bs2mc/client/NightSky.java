package dev.bs2mc.client;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.logging.LogUtils;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

/** Camera centred, underneath the existing world-space rooflines. The moon stays still as clouds pass it. */
final class NightSky {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("bs2mc", "dynamic/moonlight");
    private static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath("bs2mc", "pipeline/moonlight"))
            .withVertexShader("core/position_tex_color").withFragmentShader("core/position_tex_color")
            .withSampler("Sampler0").withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, false)).withCull(false).build();
    private static final RenderType DOME = RenderType.create("bs2mc_moonlight",
            RenderSetup.builder(PIPELINE).withTexture("Sampler0",TEXTURE).createRenderSetup());

    private static CompletableFuture<int[]> pending;
    private static boolean ready;

    static void register(IEventBus bus) {
        bus.addListener((RegisterRenderPipelinesEvent event) -> event.registerPipeline(PIPELINE));
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> clear());
    }

    static void clear() {
        if (ready) Minecraft.getInstance().getTextureManager().release(TEXTURE);
        ready = false;
        pending = null;
    }

    private static boolean available() {
        if (ready) return true;
        if (pending == null) {
            pending = CompletableFuture.supplyAsync(Moonlight::bake, Util.nonCriticalIoPool())
                    .exceptionally(e -> {
                        LogUtils.getLogger().warn("Could not build night sky",e);
                        return null;
                    });
        }
        int[] pixels = pending.getNow(null);
        if (pixels == null) return false;
        int w = Moonlight.WIDTH, h = Moonlight.ROWS*2;
        var texture = new DynamicTexture("BS2 moonlight", w, h, false);
        var image = texture.getPixels();
        for (int y=0; y<h; y++) for (int x=0; x<w; x++) image.setPixel(x,y,pixels[y*w+x]);
        texture.upload();
        Minecraft.getInstance().getTextureManager().register(TEXTURE,texture);
        ready = true;
        pending = null;
        return true;
    }

    static boolean submit(SubmitCustomGeometryEvent event, int id, long time) {
        boolean city = CityBackdrop.city(id);
        if ((!city && id != 9) || !Bs2ClientConfig.NIGHT_SKY.get() || !available()) return false;
        var stack = event.getPoseStack();
        stack.pushPose();
        float radius = event.getLevelRenderState().cameraRenderState.depthFar*.92F;
        stack.scale(radius,radius,radius);
        int tint = city ? 0xFFFFC5B6 : 0xFFE9F4FF;
        float wind = (float)((time % 36000) * Math.TAU / 36000);
        event.getSubmitNodeCollector().submitCustomGeometry(stack, DOME, (pose,out) -> {
            draw(pose.pose(), out, 0, tint);
            draw(new Matrix4f(pose.pose()).rotateY(wind), out, .5F, tint);
        });
        stack.popPose();
        return true;
    }

    private static final int COLS = 80, ROWS = 20;
    private static final Point[][] GRID = dome();
    private record Point(float x, float y, float z, float u, float v) {
        void emit(Matrix4f pose, VertexConsumer out, float layer, int tint) {
            out.addVertex(pose,x,y,z).setUv(u,v+layer).setColor(tint);
        }
    }

    private static Point[][] dome() {
        var grid = new Point[ROWS+2][COLS+1];
        for (int y=0; y<=ROWS+1; y++) {
            double theta = y>ROWS ? Math.PI : y*Math.PI/32;
            double radius = y>ROWS ? 0 : Math.sin(theta);
            float v = (.5F+(Moonlight.ROWS-1)*Math.min(y,ROWS)/ROWS)/(2*Moonlight.ROWS);
            for (int x=0; x<=COLS; x++) {
                double phi = Math.TAU*(x%COLS)/COLS;
                grid[y][x] = new Point((float)(radius*Math.sin(phi)), (float)Math.cos(theta),
                        -(float)(radius*Math.cos(phi)), x/(float)COLS, v);
            }
        }
        return grid;
    }

    private static void draw(Matrix4f pose, VertexConsumer out, float layer, int tint) {
        int rows = layer == 0 ? ROWS+1 : ROWS*Moonlight.HORIZON/Moonlight.ROWS;
        for (int y=0; y<rows; y++) for (int x=0; x<COLS; x++) {
            GRID[y][x].emit(pose,out,layer,tint);
            GRID[y][x+1].emit(pose,out,layer,tint);
            GRID[y+1][x+1].emit(pose,out,layer,tint);
            GRID[y+1][x].emit(pose,out,layer,tint);
        }
    }
}
