package dev.bs2mc.client;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bs2mc.map.MapLayout;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import java.util.List;
import org.joml.Matrix4f;

/** Light scattered by air around the panes. The lamp itself is part of the chunk. */
final class LanternGlow {
    static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath("bs2mc", "pipeline/lantern"))
            .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
            .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, false))
            .withCull(false).build();
    static final RenderType GLOW = RenderType.create("bs2mc_lantern",RenderSetup.builder(PIPELINE).createRenderSetup());
    private static final float[] RADIUS = {0, .28F, .55F, .90F, 1.65F, 2.85F};
    private static final int[] OPACITY = {202, 119, 62, 33, 12, 0};
    private static final float[] SIN = new float[21];
    static {
        for (int i=0; i<SIN.length; i++) SIN[i] = (float)Math.sin(i * Math.PI / 8);
    }

    private LanternGlow() {}

    static void submit(SubmitCustomGeometryEvent event, MapLayout map, long time) {
        if (!map.vox() || !Bs2ClientConfig.LANTERNS.get() || !LanternLight.supports(map.mapId())) return;
        var cached = ClientVox.loaded(map.mapId());
        if (cached == null || cached.lanterns == null || cached.lanterns.lamps.isEmpty()) return;
        lights(event, map, time, cached.lanterns.lamps, 1);
    }

    static void lights(SubmitCustomGeometryEvent event, MapLayout map, long time, List<LanternLight.Lamp> lamps, float gainScale) {
        if (lamps.isEmpty()) return;
        var pos = event.getLevelRenderState().cameraRenderState.pos;
        float x = (float)(pos.x-map.ox()), y = (float)(pos.y-map.oy()), z = (float)(pos.z-map.oz());
        event.getSubmitNodeCollector().submitCustomGeometry(event.getPoseStack(), GLOW, (pose, out) -> {
            var facing = new Matrix4f();
            var transform = new Matrix4f();
            for (var lamp : lamps) {
                float dx = lamp.x()-x, dy = lamp.y()-y, dz = lamp.z()-z;
                float horizontal = (float)Math.sqrt(dx*dx+dz*dz);
                float distance = (float)Math.sqrt(horizontal*horizontal+dy*dy);
                if (horizontal < .1F || distance < 1 || distance > 49) continue;
                float gain = Math.min(1,(distance-1)*.37F) * Math.min(1,(49-distance)/21);
                float phase = lamp.x()*17 + lamp.z()*3;
                gain *= gainScale * (float)(.92+.047*Math.sin(phase+time*.21)+.033*Math.sin(phase+time*.37));
                // Shift the halo just in front of the glass so depth still rejects intervening scenery.
                float scale = 1-.39F/distance;
                // Limit the angular size near the camera. Two lamps on opposite walls
                // should not add a flat orange veil across the entire passage.
                float radius = Math.min(1,distance/6.4F);
                float rightX = -dz/horizontal, rightZ = dx/horizontal;
                float upX = -rightZ*dy/distance, upY = horizontal/distance, upZ = rightX*dy/distance;
                facing.set(rightX*radius,0,rightZ*radius,0,
                        upX*radius,upY*radius,upZ*radius,0,
                        0,0,1,0, dx*scale,dy*scale,dz*scale,1);
                pose.pose().mul(facing,transform);
                for (int i=0; i<16; i++) for (int ring=0; ring<RADIUS.length-1; ring++) {
                    point(out,transform,gain,i,ring);
                    point(out,transform,gain,i,ring+1);
                    point(out,transform,gain,i+1,ring+1);
                    point(out,transform,gain,i+1,ring);
                }
            }
        });
    }

    private static void point(VertexConsumer out, Matrix4f pose, float gain, int i, int ring) {
        out.addVertex(pose,SIN[i+4]*RADIUS[ring],SIN[i]*RADIUS[ring]*1.1F,0)
                .setColor(255,154,56,Math.round(OPACITY[ring]*gain));
    }
}
