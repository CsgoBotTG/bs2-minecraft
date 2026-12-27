package dev.bs2mc.guide.yard;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import java.util.Set;

record Court(ServerLevel level, int x) {
    BlockPos at(int dx, int dy, int z) { return new BlockPos(x + dx, 80 + dy, z); }

    void move(ServerPlayer p, int dx, int z, float yaw) {
        p.teleportTo(level, x + dx + 0.5, 80, z + 0.5, Set.of(), yaw, 12, true);
        p.resetFallDistance();
    }

    void put(int dx, int y, int z, Block block) {
        level.setBlock(at(dx,y,z), block.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    void build() {
        for (int i = -12; i <= 12; i++) for (int z = -12; z <= 12; z++) {
            boolean wall = Math.max(Math.abs(i), Math.abs(z)) == 12;
            boolean pier = wall && i % 6 == 0 && z % 6 == 0;
            boolean path = Math.abs(i) <= 1 || Math.abs(z) <= 1 || Math.abs(z + 8) <= 1;
            put(i, -1, z, path ? Blocks.POLISHED_ANDESITE :
                    (i * i + z * z) % 7 == 1 ? Blocks.MOSSY_STONE_BRICKS : Blocks.STONE_BRICKS);
            if (wall) {
                for (int y = 0; y < 3; y++) put(i, y, z, pier ? Blocks.DEEPSLATE_TILES :
                        y == 2 ? Blocks.DEEPSLATE_BRICK_SLAB : Blocks.DEEPSLATE_BRICKS);
                if (pier) put(i,3,z,Blocks.LANTERN);
            }
        }
        for (int side : new int[]{-1,1}) {
            for (int i = 1; i <= 5; i++) {
                for (int y = 0; y < 3; y++) put(i * side, y,-4,
                        i == 1 || i == 5 ? Blocks.POLISHED_BASALT : Blocks.DEEPSLATE_BRICKS);
                put(i * side,3,-4,i == 5 ? Blocks.LANTERN : Blocks.DEEPSLATE_BRICK_SLAB);
            }
            for (int z : new int[]{-8, 5}) {
                put(side * 5,0,z,Blocks.CHISELED_STONE_BRICKS);
                put(side * 5,1,z,Blocks.LANTERN);
            }
            // A grate keeps feet off the coals. Neither fire invokes a campaign checkpoint.
            int z = side == 1 ? 1 : -8;
            put(2 * side,-1,z,Blocks.CAMPFIRE);
            put(2 * side,0,z,Blocks.IRON_TRAPDOOR);
        }
        put(0,3,-4,Blocks.DEEPSLATE_BRICK_SLAB);
        put(-1,0,-3,Blocks.SPRUCE_PLANKS);
        put(-2,0,-3,Blocks.SPRUCE_PLANKS);
        put(-2,1,-3,Blocks.LANTERN);
        put(8,0,-1,Blocks.SMITHING_TABLE);
        put(8,0,0,Blocks.BOOKSHELF);
        put(8,0,1,Blocks.LECTERN);
        put(8,0,5,Blocks.CRAFTING_TABLE);
        put(-9,0,0,Blocks.OAK_LOG);
        put(-9,1,0,Blocks.TARGET);
        put(0,0,8,Blocks.HAY_BLOCK);
        put(0,1,8,Blocks.CARVED_PUMPKIN);
        put(-1,0,8,Blocks.BLUE_WOOL);
        put(1,0,8,Blocks.YELLOW_WOOL);
    }

    // A swung iron door leaves just 0.8125 blocks for a fleeing player. A fully open
    // fence gate has no collision, even when entering slightly left of centre.
    static net.minecraft.world.level.block.state.BlockState escapeGate() {
        return Blocks.DARK_OAK_FENCE_GATE.defaultBlockState().setValue(BlockStateProperties.OPEN, true);
    }

    void escapeExit() {
        put(0, 2, -4, Blocks.SEA_LANTERN);
        put(0, 1, -4, Blocks.AIR);
        level.setBlock(at(0, 0, -4), escapeGate(), Block.UPDATE_CLIENTS);
    }

    void door(boolean lit, boolean open) {
        level.setBlock(at(0,2,-4), Blocks.COPPER_BULB.defaultBlockState()
                .setValue(BlockStateProperties.LIT, lit), Block.UPDATE_CLIENTS);
        for (var half : DoubleBlockHalf.values()) {
            var state = Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.HALF, half)
                    .setValue(DoorBlock.OPEN, open);
            level.setBlock(at(0,half == DoubleBlockHalf.UPPER ? 1 : 0,-4), state, Block.UPDATE_CLIENTS);
        }
    }

    ItemEntity key() {
        ItemEntity key = new ItemEntity(level,x - 0.5,81.08,-2.5,new ItemStack(Items.TRIAL_KEY)) {
            @Override public boolean saveAsPassenger(ValueOutput output) { return false; }
        };
        key.setNeverPickUp();
        key.setUnlimitedLifetime();
        key.setInvulnerable(true);
        key.setDeltaMovement(Vec3.ZERO);
        key.setGlowingTag(true);
        level.addFreshEntity(key);
        return key;
    }
}
