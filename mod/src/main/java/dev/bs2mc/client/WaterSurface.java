package dev.bs2mc.client;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.bs2mc.entity.MapEventEntity;
import dev.bs2mc.map.MapLayout;
import dev.bs2mc.map.VoxMap;
import java.lang.ref.WeakReference;
import java.util.List;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import org.joml.Matrix4f;

/** One draw call on the current water map. No atlas, texture upload or blocking disk access. */
final class WaterSurface {
    private static final Identifier SHADER = Identifier.fromNamespaceAndPath("bs2mc", "core/water_surface");
    private static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET, RenderPipelines.GLOBALS_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath("bs2mc", "pipeline/water_surface"))
            .withVertexShader(SHADER).withFragmentShader(SHADER)
            .withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(DepthStencilState.DEFAULT).build();
    private static final RenderType SURFACE = RenderType.create("bs2mc_water", RenderSetup.builder(PIPELINE).createRenderSetup());

    private static WeakReference<VoxMap> source = new WeakReference<>(null);
    private static List<WaterMesh.Patch> mesh;
    private static float level;

    private WaterSurface() {}

    static void register(IEventBus bus) {
        bus.addListener((RegisterRenderPipelinesEvent event) -> event.registerPipeline(PIPELINE));
    }

    private static ClientVox current(MapLayout map) {
        var cached = ClientVox.loaded(map.mapId());
        if (cached == null || map.width() != cached.map.width || map.height() != cached.map.height) return null;
        if (source.get() != cached.map) {
            source = new WeakReference<>(cached.map);
            level = WaterMesh.height(cached.map);
            mesh = null;
        }
        return cached;
    }

    // With outdoor effects switched off keep the parallax beneath the map:
    // one untextured quad, no animation, scenery, region light or mesh build.
    static void still(SubmitCustomGeometryEvent event, MapLayout map, RenderType type) {
        if (!map.vox() || WaterMesh.material(map.mapId()) != WaterMesh.RIVER || current(map) == null) return;
        var camera = event.getLevelRenderState().cameraRenderState.pos;
        var stack = event.getPoseStack();
        stack.pushPose();
        stack.translate(map.ox()-camera.x, map.oy()-camera.y, map.oz()-camera.z);
        int w = map.width()*MapLayout.BLOCKS, h = map.height()*MapLayout.BLOCKS;
        float y = level;
        event.getSubmitNodeCollector().submitCustomGeometry(stack, type, (pose,out) -> {
            out.addVertex(pose.pose(),0,y,0).setColor(0xFF1F313C);
            out.addVertex(pose.pose(),0,y,h).setColor(0xFF273F47);
            out.addVertex(pose.pose(),w,y,h).setColor(0xFF1F313C);
            out.addVertex(pose.pose(),w,y,0).setColor(0xFF273F47);
        });
        stack.popPose();
    }

    /** Keep the boat, rock, moving hand and swimming sprites at the waterline.
     * The server still sees the same entity and can activate the original page. */
    static Vec3 offset(MapEventEntity e) {
        String sheet = e.sheet();
        boolean boat = sheet.equals("!$_boat");
        boolean swan = e.index() == 3 && sheet.equals("vx_chara07_a");
        boolean hand = e.index() == 3 && sheet.equals("手_女") || e.index() == 4 && sheet.equals("!Other3");
        boolean ripple = e.index() == 1 && sheet.equals("!Other_illust_5");
        if (!(boat || swan || hand || ripple)) return null;
        var map = ClientMaps.at(e.getBlockX(),e.getBlockZ());
        if (map == null || !map.vox()) return null;
        boolean inRiver = switch (map.mapId()) {
            case 31, 108 -> hand || ripple;
            case 32 -> hand;
            case 107 -> boat;
            case 130 -> swan;
            default -> false;
        };
        if (!inRiver) return null;
        double dy = e.getY() - map.oy();
        // Undo spotOnSolid's projection onto the south face (one block
        // to the centre of the cell and .05 to lift off the facade).
        double dz = e.mode() == MapEventEntity.PLANE ? -dy-1.05 : 0;
        int x = e.getBlockX()-map.ox(), z = (int)Math.floor(e.getZ()+dz-map.oz());
        var cached = current(map);
        if (cached == null || x<0 || z<0 || x>=cached.map.sx || z>=cached.map.sz
                || cached.map.top(x/2,z/2) != VoxMap.NO_TOP) return null;
        double dx = 0;
        if (boat) {
            // Centre the four-block-wide sprite a little farther out where
            // the bank bends around the landing, still inside its action cell.
            int y = (int)Math.floor(level);
            if (cached.map.isSolid(x-2,y,z) && !cached.map.isSolid(x+2,y,z)) dx = .75;
            if (cached.map.isSolid(x+2,y,z) && !cached.map.isSolid(x-2,y,z)) dx = -.75;
        }
        // The swan has a painted wake along its bottom row.
        return new Vec3(dx,level-dy+(swan ? .02 : -.12),dz);
    }

    static boolean submit(SubmitCustomGeometryEvent event, MapLayout map) {
        if (!map.vox() || WaterMesh.material(map.mapId()) == 0) return false;
        var cached = current(map);
        if (cached == null) return false;
        if (mesh == null) {
            mesh = WaterMesh.build(cached.map, level, i -> i >= 0 && i < cached.sprites.length && cached.sprites[i] != null
                    && cached.sprites[i].sprite().contents().isAnimated());
        }
        if (mesh.isEmpty()) return false;
        var patches = mesh;
        var camera = event.getLevelRenderState().cameraRenderState.pos;
        var stack = event.getPoseStack();
        stack.pushPose();
        stack.translate(map.ox()-camera.x, map.oy()-camera.y, map.oz()-camera.z);
        event.getSubmitNodeCollector().submitCustomGeometry(stack, SURFACE, (pose,out) -> {
            for (var q : patches) {
                point(out, pose.pose(), q.x(), q.y(), q.z(), q.nw());
                point(out, pose.pose(), q.x(), q.y(), q.endZ(), q.sw());
                point(out, pose.pose(), q.endX(), q.y(), q.endZ(), q.se());
                point(out, pose.pose(), q.endX(), q.y(), q.z(), q.ne());
            }
        });
        stack.popPose();
        return true;
    }

    private static void point(VertexConsumer out, Matrix4f pose, int x, float y, int z, int color) {
        out.addVertex(pose,x,y,z).setUv(x,z).setColor(color);
    }
}
