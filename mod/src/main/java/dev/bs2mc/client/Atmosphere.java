package dev.bs2mc.client;

import dev.bs2mc.map.MapWorld;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;

/**
 * The air of Wonderland: a few motes of dust and ash drifting round the player (client only, a handful a second -
 * nothing for the frame rate), so halls and streets are not dead still. Not in the overworld.
 */
public final class Atmosphere {
    private static final RandomSource R = RandomSource.create();

    private Atmosphere() {}

    public static void register() {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> tick());
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused() || mc.level.dimension() != MapWorld.WONDERLAND) return;
        var p = mc.player.position();
        for (int i = 0; i < 2; i++) {
            double x = p.x + (R.nextDouble() - 0.5) * 24, y = p.y + R.nextDouble() * 8 - 1, z = p.z + (R.nextDouble() - 0.5) * 24;
            if (!mc.level.getBlockState(net.minecraft.core.BlockPos.containing(x, y, z)).isAir()) continue;
            if (R.nextInt(4) == 0) mc.level.addParticle(ParticleTypes.ASH, x, y, z, 0.0, 0.0, 0.0);
            else mc.level.addParticle(ParticleTypes.WHITE_ASH, x, y, z, 0.0, 0.0, 0.0);
        }
    }
}
