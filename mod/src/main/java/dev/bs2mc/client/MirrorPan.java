package dev.bs2mc.client;

import dev.bs2mc.map.MapLayout;
import dev.bs2mc.map.MapWorld;
import dev.bs2mc.story.StoryData;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** 2/e58. Turn the view from the mirror to the caller on the landing, without moving the player. */
final class MirrorPan {
    private final float yaw, pitch, turn, tilt;
    private int elapsed, duration, release;
    private boolean returning;

    private MirrorPan(float yaw, float pitch, float targetYaw, float targetPitch, int ticks) {
        this.yaw = yaw;
        this.pitch = pitch;
        turn = Mth.wrapDegrees(targetYaw - yaw);
        tilt = targetPitch - pitch;
        duration = ticks;
    }

    static MirrorPan begin(int ticks) {
        Minecraft mc = Minecraft.getInstance();
        var player = mc.player;
        MapLayout map = ClientMaps.find(2);
        if (player == null || map == null || !mc.options.getCameraType().isFirstPerson()
                || !map.covers(player.getBlockX(), player.getBlockZ())) return null;
        var caller = StoryData.event(2, 20);
        if (caller == null) return null;
        int top = map.top(caller.x(), caller.y());
        if (top == MapLayout.NO_TOP) return null;
        double dx = map.ox() + (caller.x() + 0.5) * MapLayout.BLOCKS - player.getX();
        double dz = map.oz() + (caller.y() + 0.5) * MapLayout.BLOCKS - player.getZ();
        double dy = player.getEyeY() - (top + 1 + MapLayout.BLOCKS * 0.5);
        return new MirrorPan(player.getYRot(), player.getXRot(), (float) Math.toDegrees(Math.atan2(-dx, dz)),
                (float) Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))), ticks);
    }

    void back(int ticks, int animation) {
        returning = true;
        elapsed = 0;
        duration = ticks;
        // On p1 the player turns north again only after the second mirror animation.
        var anim = animation > 0 ? AnimRenderer.animation(animation) : null;
        release = anim == null ? ticks : Math.max(ticks, anim.i("frame_max") * 4 / 3);
    }

    boolean finished() {
        Minecraft mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null || player.level().dimension() != MapWorld.WONDERLAND || player.isSpectator()
                || !mc.options.getCameraType().isFirstPerson()) return true;
        if (mc.screen == null && (mc.options.keyUp.isDown() || mc.options.keyDown.isDown()
                || mc.options.keyLeft.isDown() || mc.options.keyRight.isDown())) return true;
        var map = ClientMaps.at(player.getBlockX(), player.getBlockZ());
        if (map == null || map.mapId() != 2) return true;
        elapsed++;
        if (returning) return elapsed > release;
        // A closed prompt (e.g. an interrupted scene) must never leave the view locked.
        if (elapsed > duration && !(mc.screen instanceof StoryScreen)) back(duration, 0);
        return false;
    }

    void apply(ViewportEvent.ComputeCameraAngles event) {
        float f = Math.clamp((float) ((elapsed + event.getPartialTick()) / duration), 0F, 1F);
        if (returning) f = 1F - f;
        event.setYaw(yaw + turn * f);
        event.setPitch(pitch + tilt * f);
    }
}
