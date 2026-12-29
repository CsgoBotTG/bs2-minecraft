package dev.bs2mc.guide.yard;

import dev.bs2mc.Bs2Mc;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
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

    boolean contains(double px, double py, double pz) {
        return py >= 78 && Math.abs(px - x - .5) <= 12 && Math.abs(pz - .5) <= 12;
    }

    void move(ServerPlayer p, int dx, int z, float yaw) {
        p.teleportTo(level, x + dx + 0.5, 80, z + 0.5, Set.of(), yaw, 12, true);
        p.resetFallDistance();
    }

    void put(int dx, int y, int z, Block block) {
        level.setBlock(at(dx,y,z), block.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    static final Set<BlockPos> LAMP_BASES = Set.of(new BlockPos(-5,0,-8), new BlockPos(5,0,-8),
            new BlockPos(-5,0,5), new BlockPos(5,0,7));

    void build() {
        for (int i = -12; i <= 12; i++) for (int z = -12; z <= 12; z++) {
            put(i,-1,z,paving(i,z));
            if (Math.max(Math.abs(i),Math.abs(z)) == 12) parapet(i,z);
        }
        gatehouse();
        // Clear the old plinth at the shop lesson spawn on existing plots too.
        put(5,1,5,Blocks.AIR);
        put(5,0,5,Blocks.AIR);
        for (var base : LAMP_BASES) {
            put(base.getX(),0,base.getZ(),Blocks.CHISELED_POLISHED_BLACKSTONE);
            put(base.getX(),1,base.getZ(),Blocks.LANTERN);
        }
        for (int side : new int[]{-1,1}) {
            // Local training fires share the campaign model. R handles rest here.
            int z = side == 1 ? 1 : -8;
            level.setBlock(at(2 * side,0,z), Bs2Mc.BONFIRE.get().defaultBlockState()
                    .setValue(BlockStateProperties.LIT,true), Block.UPDATE_CLIENTS);
            // Frame the three changing lights. Keep the route behind them clear.
            for (int h = 0; h < 4; h++) put(side*2,h,-9,Blocks.POLISHED_BASALT);
            put(side*2,4,-9,Blocks.SOUL_LANTERN);
            put(side,3,-9,Blocks.DEEPSLATE_TILES);
        }
        put(0,3,-9,Blocks.CHISELED_DEEPSLATE);
        shrine(false);
        stalls();
    }

    private static Block paving(int x, int z) {
        int a = Math.abs(x), b = Math.abs(z);
        // Flush inlay so neither a dodge nor a retreat snags on the edge of the ring.
        int d = (x+5)*(x+5) + z*z;
        if (d >= 13 && d <= 20) return z == 0 || x == -5 ? Blocks.CUT_COPPER : Blocks.POLISHED_BLACKSTONE;
        if (d < 13) return (x+z)%2 == 0 ? Blocks.POLISHED_TUFF : Blocks.TUFF_BRICKS;
        if (a == 0 && z >= -6 && z <= 7) return Blocks.RED_NETHER_BRICKS;
        if (a == 1 && z >= -6 && z <= 7) return Blocks.DEEPSLATE_TILES;
        if (a <= 1 || b <= 1 || z == 5 || z == -8) return Blocks.POLISHED_ANDESITE;
        return (a*a+b*b)%7 == 1 ? Blocks.MOSSY_STONE_BRICKS : Blocks.STONE_BRICKS;
    }

    private void parapet(int i, int z) {
        boolean pier = i%6 == 0 && z%6 == 0;
        boolean corner = Math.abs(i) == 12 && Math.abs(z) == 12;
        int height = corner ? 6 : pier ? 4 : 2;
        for (int y = 0; y < height; y++) put(i,y,z,
                !pier ? Blocks.DEEPSLATE_BRICKS : y == 2 ? Blocks.CHISELED_DEEPSLATE : Blocks.POLISHED_BASALT);
        put(i,height,z,pier ? Blocks.DEEPSLATE_TILES : Blocks.DEEPSLATE_BRICK_SLAB);
        if (pier) put(i,height+1,z,corner ? Blocks.SOUL_LANTERN : Blocks.LANTERN);
    }

    private void gatehouse() {
        // A stepped gable above the signal bulb, narrow backlit side windows.
        for (int i = -5; i <= 5; i++) {
            int a = Math.abs(i);
            int top = a == 0 ? 5 : a == 1 || a == 5 ? 4 : 3;
            for (int h = a == 0 ? 3 : 0; h <= top; h++) {
                Block material = a == 1 || a == 5 ? Blocks.POLISHED_BASALT : Blocks.DEEPSLATE_BRICKS;
                if (a == 3 && (h == 1 || h == 2)) material = Blocks.RED_STAINED_GLASS;
                if (a == 0 && h == 4 || a == 1 && h == 2) material = Blocks.CHISELED_POLISHED_BLACKSTONE;
                put(i,h,-4,material);
            }
            put(i,top+1,-4,a == 5 ? Blocks.LANTERN : Blocks.DEEPSLATE_TILE_SLAB);
        }
        put(-1,0,-3,Blocks.DARK_OAK_PLANKS);
        put(-2,0,-3,Blocks.DARK_OAK_PLANKS);
        put(-2,1,-3,Blocks.LANTERN);
        for (int s : new int[]{-1,1}) {
            put(3*s,0,-5,Blocks.DEEPSLATE_TILES);
            put(3*s,1,-5,Blocks.LANTERN);
        }
    }

    void shrine(boolean dark) {
        for (int i = -1; i <= 1; i++) {
            put(i,0,-9,dark ? Blocks.CRYING_OBSIDIAN : Blocks.CHISELED_STONE_BRICKS);
            put(i,1,-9,dark ? Blocks.SOUL_LANTERN : Blocks.LANTERN);
        }
    }

    private void stalls() {
        // Western rack beyond the sparring circle. East has a dispensary and a striped stall.
        for (int side : new int[]{-1,1}) {
            for (int h = 0; h < 3; h++) {
                put(-9,h,side*2,Blocks.STRIPPED_DARK_OAK_LOG);
                put(8,h,side*2,Blocks.BOOKSHELF);
                put(8,h,5+side,Blocks.DARK_OAK_FENCE);
            }
            put(-9,0,side,Blocks.DARK_OAK_PLANKS);
            put(-9,1,side,Blocks.LANTERN);
        }
        for (int i = -2; i <= 2; i++) {
            put(-9,3,i,Blocks.DARK_OAK_SLAB);
            put(8,3,i,Blocks.DARK_OAK_SLAB);
            for (int col = 7; col <= 9; col++)
                put(col,3,5+i,i%2 == 0 ? Blocks.RED_WOOL : Blocks.LIGHT_GRAY_WOOL);
        }
        put(-9,0,0,Blocks.POLISHED_BLACKSTONE);
        put(-9,1,0,Blocks.ANVIL);
        put(8,0,-1,Blocks.SMITHING_TABLE);
        put(8,1,-1,Blocks.BREWING_STAND);
        put(8,0,0,Blocks.BOOKSHELF);
        put(8,1,0,Blocks.LANTERN);
        put(8,0,1,Blocks.LECTERN);
        put(8,0,5,Blocks.CARTOGRAPHY_TABLE);
        put(8,1,5,Blocks.LANTERN);
        put(0,0,8,Blocks.AIR);
        put(0,1,8,Blocks.AIR);
        put(-1,0,8,Blocks.BLUE_WOOL);
        put(1,0,8,Blocks.YELLOW_WOOL);
    }

    ArmorStand keeper() {
        // A yard-owned figure. The player cannot take its gear or duplicate it on re-entry.
        ArmorStand keeper = new ArmorStand(level,x+.5,80,8.5) {
            @Override public boolean saveAsPassenger(ValueOutput output) { return false; }
            @Override public InteractionResult interact(Player player, InteractionHand hand, Vec3 hit) {
                return InteractionResult.PASS;
            }
        };
        keeper.setInvulnerable(true);
        keeper.setYRot(180);
        keeper.setShowArms(true);
        keeper.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.SKELETON_SKULL));
        keeper.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Items.CHAINMAIL_CHESTPLATE));
        keeper.setItemSlot(EquipmentSlot.LEGS,new ItemStack(Items.IRON_LEGGINGS));
        keeper.setItemSlot(EquipmentSlot.FEET,new ItemStack(Items.IRON_BOOTS));
        keeper.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Bs2Mc.KNIGHT_SWORD.get()));
        level.addFreshEntity(keeper);
        return keeper;
    }

    // A swung iron door leaves just 0.8125 blocks for a fleeing player. A fully open
    // fence gate has no collision, even when entering slightly left of centre.
    static net.minecraft.world.level.block.state.BlockState escapeGate() {
        return Blocks.DARK_OAK_FENCE_GATE.defaultBlockState().setValue(BlockStateProperties.OPEN, true);
    }

    void escapeExit() {
        put(0, 2, -4, Blocks.SEA_LANTERN);
        replaceDoor(level,at(0,0,-4));
    }

    static void replaceDoor(ServerLevel level, BlockPos lower) {
        // Removing the top normally breaks the bottom and drops a collectible iron door.
        // Replace both halves before letting neighbours see the new shape.
        level.setBlock(lower.above(),Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        level.setBlock(lower,escapeGate(),Block.UPDATE_CLIENTS);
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
