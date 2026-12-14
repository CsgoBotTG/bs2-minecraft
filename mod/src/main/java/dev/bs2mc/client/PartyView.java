package dev.bs2mc.client;

import dev.bs2mc.map.MapWorld;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

/** Party transfers and rejoins share one event cell. Keep that exact position for the story and its triggers. */
final class PartyView {
    private PartyView() {}

    static void render(RenderPlayerEvent.Pre<?> event) {
        if (ScreenFx.falling()) { event.setCanceled(true); return; }
        var mc = Minecraft.getInstance();
        var me = mc.player;
        if (me == null || me.level().dimension() != MapWorld.WONDERLAND || !mc.options.getCameraType().isFirstPerson()) return;
        var camera = mc.gameRenderer.getMainCamera();
        var other = event.getRenderState();
        if (camera.entity() != me || camera.isDetached() || other.id == me.getId()) return;
        var eye = camera.position();
        if (inside(eye.x - other.x, eye.y - other.y, eye.z - other.z, other.boundingBoxWidth, other.boundingBoxHeight))
            event.setCanceled(true);
    }

    // Render state and camera use the same interpolated coordinates. Do not hide a nearby or downed ally.
    static boolean inside(double dx, double dy, double dz, double width, double height) {
        return dy >= 0 && dy <= height && Math.abs(dx) < width / 2 && Math.abs(dz) < width / 2;
    }
}
