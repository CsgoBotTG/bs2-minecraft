package dev.bs2mc.map;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The light the VR mod carries at the player's head (main.js: a warm PointLight, 13 m): in Minecraft an invisible
 * light block in the air at the player's head in Wonderland, moved as they walk (only into air, never over a block of
 * the map) and taken away when they leave. Halls with no lamps are not pitch dark round the player.
 */
public final class PlayerTorch {
    private static final int LEVEL = 13;
    private static final Map<UUID, BlockPos> AT = new HashMap<>();

    private PlayerTorch() {}

    public static void tick(ServerPlayer p) {
        ServerLevel level = p.level();
        BlockPos was = AT.get(p.getUUID());
        boolean here = level.dimension() == MapWorld.WONDERLAND && !p.isSpectator() && p.isAlive();
        BlockPos now = null;
        if (here) {
            BlockPos head = BlockPos.containing(p.getEyePosition());
            for (BlockPos c : new BlockPos[] {head, head.above(), head.below()})
                if (c.equals(was) || level.getBlockState(c).isAir()) { now = c; break; }
        }
        if (now != null && now.equals(was)) return;
        if (was != null) leave(p);
        if (now != null) {
            level.setBlock(now, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, LEVEL), 2);
            AT.put(p.getUUID(), now);
        }
    }

    /** A player leaving (logging out, changing level): their light goes. */
    public static void leave(ServerPlayer p) {
        BlockPos was = AT.remove(p.getUUID());
        if (was == null) return;
        var server = p.level().getServer();
        ServerLevel w = server == null ? null : server.getLevel(MapWorld.WONDERLAND);
        if (w != null) clear(w, was);
    }

    private static void clear(ServerLevel level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        if (s.is(Blocks.LIGHT)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
    }
}
