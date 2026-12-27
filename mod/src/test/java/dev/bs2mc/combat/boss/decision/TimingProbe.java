package dev.bs2mc.combat.boss.decision;

import com.mojang.logging.LogUtils;
import dev.bs2mc.entity.Bs2Enemy;
import dev.bs2mc.net.StaminaPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Local DevShot driver only. No attributes, inventory, enemy state or server logic are written. */
@EventBusSubscriber(modid="bs2mc", value=Dist.CLIENT)
public final class TimingProbe {
    private static int time, keys;
    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        var p = mc.player;
        if (p == null || mc.level == null || !Boolean.getBoolean("bs2mc.devShot")) return;
        int interval = Integer.getInteger("probePeriod", -1);
        if (interval < 0 || p.isCreative() || p.isSpectator() || mc.screen != null || !p.isAlive()) {
            if (time > 0) mc.options.keyUp.setDown(false);
            return;
        }
        time++;
        var targets = mc.level.getEntitiesOfClass(Bs2Enemy.class, p.getBoundingBox().inflate(26),
                t -> t.isAlive() && p.hasLineOfSight(t) && (t.enemyId() == 185 || t.enemyId() == 184));
        if (targets.isEmpty() || time > 700) {
            mc.options.keyUp.setDown(false);
            return;
        }
        var target = targets.getFirst();
        var delta = target.getBoundingBox().getCenter().subtract(p.getEyePosition());
        p.setYRot((float) Math.toDegrees(Math.atan2(-delta.x, delta.z)));
        p.setXRot((float) -Math.toDegrees(Math.atan2(delta.y, delta.horizontalDistance())));
        mc.options.keyUp.setDown(delta.horizontalDistance() > 2.5);
        if (interval > 0 && time % interval == 0 && mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == target) {
            KeyMapping.click(mc.options.keyAttack.getKey());
            keys++;
        }
        if (time % 50 == 0 || time == 1) LogUtils.getLogger().info("probe: tick={} period={} keys={} enemy={} remaining={} hp={} stamina={}",
                time, interval, keys, target.enemyId(), target.hp(), p.getHealth(), StaminaPayload.shown.stamina());
    }
}
