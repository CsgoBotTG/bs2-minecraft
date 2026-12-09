package dev.bs2mc.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.bs2mc.Bs2Mc;
import dev.bs2mc.combat.PlayerCombat;
import dev.bs2mc.net.EvadePayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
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

    private static int dashTicks;
    private static double dashX, dashZ;
    private static long readyAt = Long.MIN_VALUE;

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
        if (p == null || mc.level == null) {
            dashTicks = 0;
            return;
        }
        while (KEY.consumeClick()) tryEvade(mc, p);
        if (dashTicks > 0) {
            dashTicks--;
            Vec3 v = p.getDeltaMovement();
            p.setDeltaMovement(dashX, v.y, dashZ);
        }
    }

    private static void tryEvade(Minecraft mc, LocalPlayer p) {
        long now = mc.level.getGameTime();
        if (now < readyAt || p.isSpectator() || p.isPassenger() || p.getAbilities().flying) return;
        readyAt = now + PlayerCombat.EVADE_COOLDOWN;
        // which way: the movement keys (forward = y, left = x), or back
        Vec2 move = p.input.getMoveVector();
        double fwd = move.y, left = move.x;
        if (Math.abs(fwd) < 0.01 && Math.abs(left) < 0.01) fwd = -1;
        double yaw = Math.toRadians(p.getYRot());
        double x = -Math.sin(yaw) * fwd + Math.cos(yaw) * left;
        double z = Math.cos(yaw) * fwd + Math.sin(yaw) * left;
        double len = Math.hypot(x, z);
        dashX = x / len * DASH_SPEED;
        dashZ = z / len * DASH_SPEED;
        dashTicks = DASH_TICKS;
        p.playSound(SoundEvents.PLAYER_ATTACK_NODAMAGE, 0.6F, 1.6F);
        ClientPacketDistributor.sendToServer(new EvadePayload());
    }
}
