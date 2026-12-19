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
    private int nestTicks;

    void nest() {
        clear();
        nestTicks = 80;
    }

    private int request, remaining;

    void prepare(int id) {
        request = id;
        remaining = 160;
    }

    private void reportReady(Minecraft mc, MapLayout map) {
        if (mc.screen != null || mc.levelRenderer.countRenderedSections() < 2) return;
        // The player and the street in front belong to two different render sections.
        var street = new net.minecraft.core.BlockPos(map.ox() + 141, map.oy(), map.oz() + 41);
        if (!mc.levelRenderer.isSectionCompiledAndVisible(street)
                || !mc.levelRenderer.isSectionCompiledAndVisible(street.south(12))) return;
        net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(
                new dev.bs2mc.net.FlyoverReadyPayload(request));
        remaining = 0;
    }

    boolean active() { return bird != null && !dismissed; }

    void clear() {
        bird = null;
        nestTicks = 0;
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
        if (remaining > 0) remaining--;
        var p = mc.player;
        if (p == null || p.level().dimension() != MapWorld.WONDERLAND) { clear(); return; }
        boolean nest = nestTicks > 0;
        var map = ClientMaps.find(nest ? 43 : 2);
        if (map == null || !map.covers(p.getBlockX(), p.getBlockZ())) { clear(); return; }
        if (nest && --nestTicks == 0) { clear(); return; }
        if (!nest && remaining > 0) reportReady(mc, map);
        if (bird == null) {
            if ((p.tickCount & 1) != 0 || mc.screen != null || !mc.options.getCameraType().isFirstPerson()) return;
            var actors = p.level().getEntitiesOfClass(MapEventEntity.class, p.getBoundingBox().inflate(48),
                    e -> nest ? !e.isRemoved() && e.opacity() > 0 && e.sheet().equals("$ジャブジャブ") : visible(e));
            if (actors.isEmpty()) return;
            bird = actors.getFirst();
            yaw = p.getYRot();
            pitch = p.getXRot();
            turn = tilt = previousTurn = previousTilt = 0;
        }
        // Ordinary mouse motion should not cancel the shot. Combat still takes priority.
        if (otherScene || p.isSpectator() || mc.screen != null || !mc.options.getCameraType().isFirstPerson()
                || mc.options.keyAttack.isDown() || mc.options.keyUse.isDown())
            dismissed = true;
        if ((nest ? bird.isRemoved() || bird.opacity() == 0 : !visible(bird)) || ++age > 90) {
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
        if (nest) {
            dx = bird.getX() - p.getX();
            dz = bird.getZ() - p.getZ();
            dy = bird.getY() + 1.4 - p.getEyeY();
        }
        turn += Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-dx, dz)) - yaw - turn);
        tilt = (float) Math.toDegrees(Math.atan2(-dy, Math.hypot(dx, dz))) - pitch;
        if (age == 1) { previousTurn = turn; previousTilt = tilt; }
    }

    void apply(ViewportEvent.ComputeCameraAngles e) {
        if (!active()) return;
        float dt = (float) e.getPartialTick();
        float weight = release == 0 ? ease((age - 1 + dt) / 9) : ease((10 - release - dt) / 9);
        float target = yaw + Mth.lerp(release == 0 ? dt : 1, previousTurn, turn);
        e.setYaw(e.getYaw() + weight * Mth.wrapDegrees(target - e.getYaw()));
        e.setPitch(Mth.lerp(weight, e.getPitch(), pitch + Mth.lerp(release == 0 ? dt : 1, previousTilt, tilt)));
    }
}
