package dev.bs2mc.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.bs2mc.Bs2Mc;
import dev.bs2mc.combat.PlayerCombat;
import dev.bs2mc.net.EvadePayload;
import dev.bs2mc.net.StaminaPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/**
 * Evade (BS2's dodge) on a key - left Alt unless changed in Controls: a quick dash the way the player walks
 * (back when standing still), 3.2 m in about 0.2 s as in the VR mod, and the server's invincibility frames.
 * The client moves its own player; the server learns of the dodge from an {@link EvadePayload}.
 */
public final class EvadeKey {
    public static final KeyMapping.Category CATEGORY = new KeyMapping.Category(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "combat"));
    public static final KeyMapping KEY = new KeyMapping("key.bs2mc.evade", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, CATEGORY);
    /** VR: 3.2 m (4.3 blocks) in 0.22 s - about a block a tick for 4 ticks. */
    private static final int DASH_TICKS = 4;
    private static final double DASH_SPEED = 0.95;

    private static final Dash dash = new Dash();
    private static Landing landing;

    // A transfer can beat the chunk containing the floor to the client.
    // Only the server can arm this, after checking support at the destination.
    record Landing(Vec3 feet, int start) {
        boolean waiting(Vec3 position, int tick) {
            return tick >= start && tick - start < 180 && position.distanceToSqr(feet) < 0.25;
        }
    }

    static void arrived(java.util.List<Integer> args) {
        arrived();
        var player = Minecraft.getInstance().player;
        if (player != null && args.size() == 3) {
            landing = new Landing(new Vec3(args.get(0), args.get(1), args.get(2)), player.tickCount);
            waitForFloor(player);
        }
    }

    private static void waitForFloor(LocalPlayer p) {
        if (landing == null) return;
        if (p == null || p.isSpectator() || !landing.waiting(p.position(), p.tickCount)
                || p.getDeltaMovement().y > 0
                || p.level().getBlockCollisions(p, p.getBoundingBox().move(0, -0.05, 0)).iterator().hasNext()) {
            landing = null;
            return;
        }
        p.setDeltaMovement(p.getDeltaMovement().multiply(1, 0, 1));
    }

    static final class Dash {
        private int ticks;
        private boolean coast;
        private double x, z;
        private long readyAt = Long.MIN_VALUE;

        boolean ready(long now) { return now >= readyAt; }

        void start(long now, double dx, double dz) {
            double len = Math.hypot(dx, dz);
            x = dx / len * DASH_SPEED;
            z = dz / len * DASH_SPEED;
            coast = false;
            ticks = DASH_TICKS;
            readyAt = now + PlayerCombat.EVADE_COOLDOWN;
        }

        Vec3 step(Vec3 velocity, boolean grounded, boolean hitWall) {
            // A glancing impact has already zeroed the blocked axis. Reapplying the dash
            // would pin the player to the wall, and a vector projection could reverse that axis.
            if (active() && ticks < DASH_TICKS && hitWall) {
                cancel();
                double speed = velocity.horizontalDistance();
                if (speed > 0.22 && speed <= DASH_SPEED + 0.15 && velocity.x * x + velocity.z * z > 0)
                    return velocity.multiply(0.22 / speed, 1, 0.22 / speed);
                return velocity;
            }
            // Once the feet leave a descending stair, let gravity take over.
            if (ticks > 0 && ticks < DASH_TICKS && !grounded && velocity.y < 0) {
                ticks = 0;
                coast = true;
            }
            // Air drag is much weaker than ground friction. A dash off a stair used to keep
            // nearly a full impulse for the next flight. Only trim its own forward component.
            if (coast) {
                coast = false;
                double forward = (velocity.x * x + velocity.z * z) / DASH_SPEED;
                if (forward > 0.22 && forward <= DASH_SPEED + 0.15) {
                    double trim = (forward - 0.22) / DASH_SPEED;
                    return velocity.add(-x * trim, 0, -z * trim);
                }
            }
            if (ticks == 0) return velocity;
            coast = --ticks == 0;
            return new Vec3(x, velocity.y, z);
        }

        boolean active() { return ticks > 0 || coast; }
        void cancel() { ticks = 0; coast = false; }
        void reset() { cancel(); readyAt = Long.MIN_VALUE; }
    }

    static void arrived() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p != null && dash.active()) p.setDeltaMovement(p.getDeltaMovement().multiply(0, 1, 0));
        dash.cancel();
        while (KEY.consumeClick()) { /* queued before arrival */ }
    }

    private static boolean scene;
    static void scene(boolean hold) {
        if (scene == hold) return;
        scene = hold;
        if (hold) enterMirror();
        else releaseMirror();
    }

    private static LocalPlayer mirrorPlayer;
    private static ClientInput original;
    private static final ClientInput STILL = new ClientInput();
    private static int mirrorUntil;

    // Keep physical key states intact. The scripted retreat uses server positions.
    static void enterMirror() {
        releaseMirror();
        arrived();
        var player = Minecraft.getInstance().player;
        if (player == null || player.isSpectator()) return;
        mirrorPlayer = player;
        original = player.input;
        mirrorUntil = player.tickCount + 80; // fail open if the scene is interrupted before command 204
        player.input = STILL;
        player.setDeltaMovement(player.getDeltaMovement().multiply(0, 1, 0));
    }

    static void releaseMirror() {
        if (mirrorPlayer != null && mirrorPlayer.input == STILL) mirrorPlayer.input = original;
        mirrorPlayer = null;
        original = null;
    }

    private EvadeKey() {}

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener((RegisterKeyMappingsEvent event) -> {
            event.registerCategory(CATEGORY);
            event.register(KEY);
        });
        NeoForge.EVENT_BUS.addListener(EvadeKey::tick);
    }

    private static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        waitForFloor(p);
        if (scene && p != null && !p.isSpectator() && p != mirrorPlayer) enterMirror();
        if (mirrorPlayer != null) {
            if (p != mirrorPlayer || !scene && p.tickCount >= mirrorUntil || p.isSpectator() || p.input != STILL) releaseMirror();
            else {
                arrived();
                return;
            }
        }
        if (p == null || mc.level == null) {
            dash.reset();
            return;
        }
        // ScreenFx forces the crawl pose on the fallen player. Natural swimming is unaffected.
        if (mc.screen != null || ScreenFx.viewingTelescope() || p.getForcedPose() == net.minecraft.world.entity.Pose.SWIMMING) {
            arrived();
            return;
        }
        while (KEY.consumeClick()) tryEvade(mc, p);
        Vec3 velocity = p.getDeltaMovement();
        Vec3 next = dash.step(velocity, p.onGround(), p.horizontalCollision);
        if (next != velocity) p.setDeltaMovement(next);
    }

    private static void tryEvade(Minecraft mc, LocalPlayer p) {
        long now = mc.level.getGameTime();
        if (!dash.ready(now) || !PlayerCombat.ready(StaminaPayload.shown.stamina())
                || p.isSpectator() || p.isPassenger() || p.getAbilities().flying) return;
        // which way: the movement keys (forward = y, left = x), or back
        Vec2 move = p.input.getMoveVector();
        double fwd = move.y, left = move.x;
        if (Math.abs(fwd) < 0.01 && Math.abs(left) < 0.01) fwd = -1;
        double yaw = Math.toRadians(p.getYRot());
        double x = -Math.sin(yaw) * fwd + Math.cos(yaw) * left;
        double z = Math.cos(yaw) * fwd + Math.sin(yaw) * left;
        dash.start(now, x, z);
        p.playSound(SoundEvents.PLAYER_ATTACK_NODAMAGE, 0.6F, 1.6F);
        ClientPacketDistributor.sendToServer(new EvadePayload());
    }
}
