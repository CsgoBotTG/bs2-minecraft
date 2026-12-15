package dev.bs2mc.client;

import dev.bs2mc.entity.MapEventEntity;
import dev.bs2mc.map.MapLayout;
import dev.bs2mc.map.MapWorld;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** Lutwidge 2/e87. Frame the crossing between the roofs, without changing body yaw or movement. */
final class FlyoverView {
    private MapEventEntity bird;
    private float yaw, pitch, turn, tilt, previousTurn, previousTilt;
    private int age, release;
    private boolean dismissed;

    boolean active() { return bird != null && !dismissed; }

    void clear() {
        bird = null;
        age = release = 0;
        dismissed = false;
    }

    static float ease(float f) {
        f = Math.clamp(f, 0, 1);
        return f * f * (3 - 2 * f);
    }

    private static boolean visible(MapEventEntity e) {
        return !e.isRemoved() && e.priority() == 2 && e.opacity() > 0 && e.sheet().equals("$ジャブジャブ");
    }

    void tick(boolean otherScene) {
        var mc = Minecraft.getInstance();
        var p = mc.player;
        if (p == null || p.level().dimension() != MapWorld.WONDERLAND) { clear(); return; }
        var map = ClientMaps.find(2);
        if (map == null || !map.covers(p.getBlockX(), p.getBlockZ())) { clear(); return; }
        if (bird == null) {
            if ((p.tickCount & 1) != 0 || mc.screen != null || !mc.options.getCameraType().isFirstPerson()) return;
            var actors = p.level().getEntitiesOfClass(MapEventEntity.class, p.getBoundingBox().inflate(48), FlyoverView::visible);
            if (actors.isEmpty()) return;
            bird = actors.getFirst();
            yaw = p.getYRot();
            pitch = p.getXRot();
            turn = tilt = previousTurn = previousTilt = 0;
        }
        // Never re-grab the camera if the player looked away or started fighting.
        if (otherScene || p.isSpectator() || mc.screen != null || !mc.options.getCameraType().isFirstPerson()
                || mc.options.keyAttack.isDown() || mc.options.keyUse.isDown()
                || Math.abs(Mth.wrapDegrees(p.getYRot() - yaw)) > 12 || Math.abs(p.getXRot() - pitch) > 12)
            dismissed = true;
        if (!visible(bird) || ++age > 90) {
            if (dismissed || ++release > 9) clear();
            return;
        }
        previousTurn = turn;
        previousTilt = tilt;
        // Let the bird cross the skyline. A slight pan leaves the street in view as it recedes.
        double center = map.ox() + 70.5 * MapLayout.BLOCKS;
        double dx = center + 0.18 * (bird.getX() - center) - p.getX();
        double dz = map.oz() + 20.5 * MapLayout.BLOCKS - p.getZ();
        double dy = map.oy() + 13.0 - p.getEyeY();
        turn += Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-dx, dz)) - yaw - turn);
        tilt = (float) Math.toDegrees(Math.atan2(-dy, Math.hypot(dx, dz))) - pitch;
        if (age == 1) { previousTurn = turn; previousTilt = tilt; }
    }

    void apply(ViewportEvent.ComputeCameraAngles e) {
        if (!active()) return;
        float dt = (float) e.getPartialTick();
        float weight = release == 0 ? ease((age - 1 + dt) / 9) : ease((10 - release - dt) / 9);
        e.setYaw(e.getYaw() + weight * Mth.lerp(release == 0 ? dt : 1, previousTurn, turn));
        e.setPitch(e.getPitch() + weight * Mth.lerp(release == 0 ? dt : 1, previousTilt, tilt));
    }
}
