package dev.bs2mc.client;

import dev.bs2mc.map.MapLayout;
import dev.bs2mc.map.MapWorld;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;

/** First-person descent through the collapsing path at 99/e2. */
final class PrologueFallView {
    private final MapLayout map;
    private final Marker camera;
    private final CameraType previousView;
    private final int duration;
    private int elapsed;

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
        previousView = mc.options.getCameraType();
        camera = new Marker(EntityType.MARKER, mc.level);
        move();
        camera.setOldPosAndRot();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.setCameraEntity(camera);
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
        camera.setPos(map.ox() + 11 * MapLayout.BLOCKS + 1,
                map.oy() + 1.62 - 27 * drop * drop, map.oz() + 13 * MapLayout.BLOCKS + 1);
        camera.setYRot(90.0F);
        camera.setXRot((float) (12 + 23 * Math.sin(progress * Math.PI * 2) - 74 * progress));
    }

    int opacity(float partialTick) {
        int fadeTicks = 7;
        return Math.clamp(Math.round(255 * (elapsed + partialTick - duration + fadeTicks) / fadeTicks), 0, 255);
    }

    void close() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getCameraEntity() == camera) mc.setCameraEntity(mc.player);
        if (mc.options.getCameraType().isFirstPerson()) mc.options.setCameraType(previousView);
    }
}
