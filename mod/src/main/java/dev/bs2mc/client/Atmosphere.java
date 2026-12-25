package dev.bs2mc.client;

import dev.bs2mc.map.MapWorld;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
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

    static SimpleParticleType mote(Region region, int n) {
        return switch (region) {
            case CASTLETOWN, GARDEN, SNOW, RIDGES -> ParticleTypes.SNOWFLAKE;
            case SPORES -> n%3 == 0 ? ParticleTypes.CRIMSON_SPORE : ParticleTypes.SPORE_BLOSSOM_AIR;
            case NAMELESS -> n%8 == 0 ? ParticleTypes.FIREFLY : ParticleTypes.WARPED_SPORE;
            case TEA -> n%6 == 0 ? ParticleTypes.FIREFLY : ParticleTypes.WHITE_ASH;
            case KILN, SMOKE -> n%4 == 0 ? ParticleTypes.WHITE_ASH : ParticleTypes.ASH;
            case ROSES -> n%4 == 0 ? ParticleTypes.CHERRY_LEAVES : ParticleTypes.WHITE_ASH;
            case TEARS -> ParticleTypes.CRIMSON_SPORE;
            case OYSTERS, ABYSS -> ParticleTypes.UNDERWATER;
            case null, default -> n%4 == 0 ? ParticleTypes.ASH : ParticleTypes.WHITE_ASH;
        };
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused() || mc.level.dimension() != MapWorld.WONDERLAND) return;
        if (!Bs2ClientConfig.AIR.get()) return;
        var pos = mc.player.blockPosition();
        var map = ClientMaps.at(pos.getX(),pos.getZ());
        Region region = map == null ? null : Region.at(map.mapId());
        var p = mc.player.position();
        for (int i = 0; i < (region == Region.SNOW ? 5 : 2); i++) {
            double x = p.x + (R.nextDouble() - 0.5) * 24, y = p.y + R.nextDouble() * 8 - 1, z = p.z + (R.nextDouble() - 0.5) * 24;
            if (!mc.level.getBlockState(net.minecraft.core.BlockPos.containing(x, y, z)).isAir()) continue;
            var type = mote(region,R.nextInt(24));
            mc.level.addParticle(type, x, y, z, 0.0, type == ParticleTypes.SNOWFLAKE ? -.04 : 0, 0.0);
        }
    }
}
