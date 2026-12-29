package dev.bs2mc.client;

import dev.bs2mc.map.DreamMeadow;
import dev.bs2mc.map.MapLayout;
import dev.bs2mc.map.MapWorld;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.common.NeoForge;

/** First-person descent through the collapsing path at 99/e2. */
final class PrologueFallView {
    private final MapLayout map;
    private final Marker camera;
    private final CameraType previousView;
    private final int duration;
    private int elapsed;
    private final net.minecraft.world.phys.Vec3 start;
    private final float yaw, pitch;

    // Register once on first use. While travelling between worlds the
    // renderer can still be submitting frames for the preceding camera.
    private static PrologueFallView active;

    static {
        NeoForge.EVENT_BUS.addListener(PrologueFallView::lineShaft);
    }

    private static void lineShaft(SubmitCustomGeometryEvent event) {
        var fall = active;
        if (fall == null || Minecraft.getInstance().getCameraEntity() != fall.camera) return;
        var scene = event.getLevelRenderState().cameraRenderState;
        var map = fall.map;
        var stack = event.getPoseStack();
        stack.pushPose();
        stack.translate(map.ox() + DreamMeadow.SHAFT_X * MapLayout.BLOCKS + 1 - scene.pos.x,
                map.oy() - scene.pos.y, map.oz() + DreamMeadow.SHAFT_Z * MapLayout.BLOCKS + 1 - scene.pos.z);
        stack.scale(.995F, 1F, .995F);
        event.getSubmitNodeCollector().submitCustomGeometry(stack, RenderTypes.debugQuads(), (pose, out) -> {
            for (var edge : FallShaft.EDGES) {
                int earth = edge.x() == edge.endX() ? 0xFF30221C : 0xFF201716;
                int rim = edge.x() == edge.endX() ? 0xFF533829 : 0xFF392921;
                out.addVertex(pose.pose(), edge.x(), -.02F, edge.z()).setColor(rim);
                out.addVertex(pose.pose(), edge.endX(), -.02F, edge.endZ()).setColor(rim);
                out.addVertex(pose.pose(), edge.endX(), FallShaft.LIP, edge.endZ()).setColor(earth);
                out.addVertex(pose.pose(), edge.x(), FallShaft.LIP, edge.z()).setColor(earth);
                out.addVertex(pose.pose(), edge.x(), FallShaft.LIP, edge.z()).setColor(earth);
                out.addVertex(pose.pose(), edge.endX(), FallShaft.LIP, edge.endZ()).setColor(earth);
                out.addVertex(pose.pose(), edge.endX(), FallShaft.BOTTOM, edge.endZ()).setColor(0xFF030206);
                out.addVertex(pose.pose(), edge.x(), FallShaft.BOTTOM, edge.z()).setColor(0xFF030206);
            }
        });
        stack.popPose();
    }

    static PrologueFallView begin(int duration, int elapsed) {
        Minecraft mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null || player.level().dimension() != MapWorld.WONDERLAND || duration <= 0) return null;
        var map = ClientMaps.at(player.getBlockX(), player.getBlockZ());
        if (map == null || map.mapId() != 99) return null;
        return new PrologueFallView(mc, map, duration, elapsed);
    }

    private PrologueFallView(Minecraft mc, MapLayout map, int duration, int elapsed) {
        this.map = map;
        this.duration = duration;
        this.elapsed = Math.clamp(elapsed, 0, duration);
        start = mc.player.getEyePosition();
        yaw = mc.player.getYRot();
        pitch = mc.player.getXRot();
        previousView = mc.options.getCameraType();
        camera = new Marker(EntityType.MARKER, mc.level);
        move();
        camera.setOldPosAndRot();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.setCameraEntity(camera);
        active = this;
    }

    boolean tick() {
        Minecraft mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null || mc.getCameraEntity() != camera || player.level() != camera.level()
                || !map.covers(player.getBlockX(), player.getBlockZ()) || elapsed >= duration + 20) return false;
        elapsed++;
        camera.setOldPosAndRot();
        move();
        return true;
    }

    private void move() {
        double progress = Math.min(1.0, elapsed / (double) duration);
        double drop = Math.max(0, (progress - 0.15) / 0.85);
        double t = Math.min(1, progress / 0.24);
        float blend = (float) (t * t * (3 - 2 * t));
        var target = new net.minecraft.world.phys.Vec3(map.ox() + DreamMeadow.SHAFT_X * MapLayout.BLOCKS + 1,
                map.oy() + 1.62 - 27 * drop * drop, map.oz() + DreamMeadow.SHAFT_Z * MapLayout.BLOCKS + 1);
        camera.setPos(start.lerp(target, blend));
        camera.setYRot(yaw);
        camera.setXRot(pitch + blend * ((float) (12 + 23 * Math.sin(progress * Math.PI * 2) - 74 * progress) - pitch));
    }

    int opacity(float partialTick) {
        int fadeTicks = 7;
        return Math.clamp(Math.round(255 * (elapsed + partialTick - duration + fadeTicks) / fadeTicks), 0, 255);
    }

    void close() {
        if (active == this) active = null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.getCameraEntity() == camera) mc.setCameraEntity(mc.player);
        if (mc.options.getCameraType().isFirstPerson()) mc.options.setCameraType(previousView);
    }
}
