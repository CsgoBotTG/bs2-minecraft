package dev.bs2mc.dev;

import com.mojang.logging.LogUtils;
import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.TelegraphData;
import dev.bs2mc.entity.Bs2Enemy;
import dev.bs2mc.net.StaminaPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.EntityHitResult;
import org.slf4j.Logger;

/** One opponent in a local shotPlay test. Exercise the crosshair, attack cooldown and shield via ordinary inputs. */
final class DevShotDuel {
    private static final Logger LOGGER = LogUtils.getLogger();
    private final int expected;
    private Bs2Enemy target;
    private boolean guarding;
    private int clicks, form, ticks, formStart;
    private String sample;

    DevShotDuel(int expected) {
        if (expected <= 0) throw new IllegalArgumentException("Expected a database enemy ID");
        this.expected = expected;
    }

    boolean tick(Minecraft mc) {
        if (!DevShot.ON || mc.getSingleplayerServer() == null || mc.getSingleplayerServer().isPublished())
            throw new IllegalStateException("devShot duel requires a private singleplayer world");
        var player = mc.player;
        if (player == null || mc.level == null) return false;
        if (target != null && !target.isAlive()) {
            release(mc);
            LOGGER.info("devShot: duel ended after {} clicks in {} ticks", clicks, ticks);
            if (clicks == 0) throw new IllegalStateException("devShot: opponent disappeared before the first attack");
            return true;
        }
        if (mc.screen != null || !player.isAlive() || player.isSpectator()) {
            release(mc);
            return false;
        }
        if (target == null) {
            for (var e : mc.level.getEntitiesOfClass(Bs2Enemy.class, player.getBoundingBox().inflate(12))) {
                if (e.enemyId() == expected && e.isAlive() && player.hasLineOfSight(e)
                        && (target == null || player.distanceToSqr(e) < player.distanceToSqr(target))) target = e;
            }
            if (target == null) return false;
        }
        var offset = target.getBoundingBox().getCenter().subtract(player.getEyePosition());
        double distance = offset.horizontalDistance();
        player.setYRot((float) Math.toDegrees(Math.atan2(-offset.x, offset.z)));
        player.setXRot((float) -Math.toDegrees(Math.atan2(offset.y, distance)));
        ticks++;
        if (form != target.enemyId()) formStart = ticks;
        if (form != target.enemyId() || ticks % 100 == 0) {
            form = target.enemyId();
            LOGGER.info("devShot: duel enemy {} hp {} range {} player health {} clicks {}", form, target.hp(),
                    distance, player.getHealth(), clicks);
        }
        // Let the camera catch up after the first aim and sample long fights without capturing every frame.
        if (ticks - formStart == 7 || ticks % 600 == 0) sample = "duel_" + form + "_" + ticks;
        long now = mc.level.getGameTime();
        boolean block = imminent(target.telegraph(), now, player.getX(), player.getZ(), player.getBbWidth() / 2);
        for (var area : target.parts()) block |= imminent(area, now, player.getX(), player.getZ(), player.getBbWidth() / 2);
        mc.options.keyUp.setDown(!block && distance > 2.5);
        // Match a mouse press plus hold. A held key alone can wait behind the client's use cooldown.
        if (block && !guarding) KeyMapping.click(mc.options.keyUse.getKey());
        mc.options.keyUse.setDown(block);
        boolean releasing = guarding && !block;
        guarding = block;
        if (!block && !releasing && !player.isUsingItem() && StaminaPayload.shown.stamina() >= 0.32F
                && player.getAttackStrengthScale(0.5F) >= 0.99F
                && mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == target) {
            KeyMapping.click(mc.options.keyAttack.getKey());
            clicks++;
        }
        return false;
    }

    String sample() {
        String frame = sample;
        sample = null;
        return frame;
    }

    private void release(Minecraft mc) {
        mc.options.keyUp.setDown(false);
        mc.options.keyUse.setDown(false);
        guarding = false;
    }

    static boolean imminent(TelegraphData area, long now, double x, double z, double radius) {
        if (area.none() || now < area.end() - 4 || now > area.end()) return false;
        return new AttackZone(AttackZone.Shape.values()[area.shape() - 1], area.x(), area.z(), area.aim(),
                area.radius(), area.half(), area.width()).contains(x, z, radius);
    }
}
