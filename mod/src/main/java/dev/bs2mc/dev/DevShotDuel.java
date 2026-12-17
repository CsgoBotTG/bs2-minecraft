package dev.bs2mc.dev;

import com.mojang.logging.LogUtils;
import dev.bs2mc.client.FlaskKey;
import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.TelegraphData;
import dev.bs2mc.entity.Bs2Enemy;
import dev.bs2mc.net.HeroPayload;
import dev.bs2mc.net.StaminaPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.EntityHitResult;
import org.slf4j.Logger;

/** One opponent in a local shotPlay test. Exercise the crosshair, attack cooldown and shield via ordinary inputs. */
final class DevShotDuel {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final boolean DODGE_BOSS = Boolean.getBoolean("bs2mc.devShotDodgeBoss");
    private final int expected;
    private Bs2Enemy target;
    private boolean guarding, sidestepLeft;
    private TelegraphData charge = TelegraphData.NONE;
    private long nextSip;
    private int restore = -1, sipSlot = -1;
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
        double radius = player.getBbWidth() / 2 + 0.3;
        // The second form has a committed line attack. Move perpendicular to it before the impact.
        if (DODGE_BOSS && form == 184 && (charge.none() || now >= charge.end())) {
            charge = TelegraphData.NONE;
            for (var area : target.parts()) {
                if (area.shape() != AttackZone.Shape.LINE.ordinal() + 1 || now >= area.end()
                        || !area.covers(player.getX(), player.getZ(), radius)) continue;
                charge = area;
                double nx = -Math.sin(area.aim()), nz = Math.cos(area.aim());
                double side = nx * (player.getX() - area.x()) + nz * (player.getZ() - area.z());
                double yaw = Math.toRadians(player.getYRot());
                double left = nx * Math.cos(yaw) + nz * Math.sin(yaw);
                sidestepLeft = (side >= 0) == (left >= 0);
                LOGGER.info("devShot: sidestep line at tick {} until {}, width {}", now, area.end(), area.width());
                break;
            }
        }
        boolean avoiding = !charge.none() && now <= charge.end();
        boolean step = avoiding && charge.covers(player.getX(), player.getZ(), radius);
        mc.options.keyLeft.setDown(step && sidestepLeft);
        mc.options.keyRight.setDown(step && !sidestepLeft);
        mc.options.keyUp.setDown(!avoiding && !block && distance > 2.5);
        if (DODGE_BOSS && form == 184 && !avoiding && !block && now >= nextSip && player.getHealth() <= player.getMaxHealth() / 2
                && HeroPayload.shown != null && HeroPayload.shown.flasks() > 0) {
            var bar = dev.bs2mc.net.MenuPayload.hotbar;
            for (int i = 0; i < bar.size(); i++) {
                if (bar.get(i).binding() != dev.bs2mc.rpg.Shortcuts.FLASK) continue;
                sipSlot = i;
                restore = player.getInventory().getSelectedSlot();
                KeyMapping.click(mc.options.keyHotbarSlots[i].getKey());
                break;
            }
            nextSip = now + 30;
        } else if (sipSlot >= 0) {
            if (player.getInventory().getSelectedSlot() == sipSlot && !block && !player.isUsingItem()) {
                KeyMapping.click(FlaskKey.KEY.getKey());
                LOGGER.info("devShot: flask at tick {} health {}", now, player.getHealth());
            }
            sipSlot = -1;
        } else if (restore >= 0) {
            KeyMapping.click(mc.options.keyHotbarSlots[restore].getKey());
            restore = -1;
        }
        // Match a mouse press plus hold. A held key alone can wait behind the client's use cooldown.
        if (block && !guarding) KeyMapping.click(mc.options.keyUse.getKey());
        mc.options.keyUse.setDown(block);
        boolean releasing = guarding && !block;
        guarding = block;
        if (restore < 0 && !avoiding && !block && !releasing && !player.isUsingItem() && StaminaPayload.shown.stamina() >= 0.32F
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
        if (restore >= 0) KeyMapping.click(mc.options.keyHotbarSlots[restore].getKey());
        restore = sipSlot = -1;
        mc.options.keyUp.setDown(false);
        mc.options.keyUse.setDown(false);
        mc.options.keyLeft.setDown(false);
        mc.options.keyRight.setDown(false);
        guarding = false;
    }

    static boolean imminent(TelegraphData area, long now, double x, double z, double radius) {
        if (area.none() || now < area.end() - 4 || now > area.end()) return false;
        return new AttackZone(AttackZone.Shape.values()[area.shape() - 1], area.x(), area.z(), area.aim(),
                area.radius(), area.half(), area.width()).contains(x, z, radius);
    }
}
