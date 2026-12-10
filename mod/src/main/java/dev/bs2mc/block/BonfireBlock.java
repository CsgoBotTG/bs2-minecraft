package dev.bs2mc.block;

import com.mojang.serialization.MapCodec;
import dev.bs2mc.entity.EnemyRoster;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Bonfire (костёр). Right-click (use) it to rest:
 *  - health back to full, burning put out;
 *  - the respawn point moves here (where the player stands), so death brings you back to this bonfire;
 *  - "BONFIRE LIT" on screen, as in the VR mod.
 * Later (CLAUDE.md section 9): resting respawns the enemies for the whole party, bonfires become travel points,
 * and the bonfires of the game's maps are placed by the map builder.
 */
public class BonfireBlock extends Block {
    public static final MapCodec<BonfireBlock> CODEC = simpleCodec(BonfireBlock::new);
    private static final VoxelShape SHAPE = Block.column(16.0, 0.0, 7.0);     // as low as a campfire

    /** Lit: the game's bonfire has been lit (its event's burning page); unlit, cold logs with a faint glow. */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty LIT =
            net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT;

    public BonfireBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LIT, false));
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIT);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel serverLevel && player instanceof ServerPlayer sp) {
            if (dev.bs2mc.combat.PlayerCombat.hunted(sp)) return InteractionResult.SUCCESS;   // not in a fight
            // the game's own bonfire event there (lights it for the travel list; "travel / leave"); it says its own words
            boolean game = dev.bs2mc.story.StoryRunner.bonfire(sp, pos);
            rest(serverLevel, pos, sp, !game);
        }
        return InteractionResult.SUCCESS;
    }

    /** Resting at a bonfire (server side). */
    public static void rest(ServerLevel level, BlockPos bonfire, ServerPlayer player) {
        rest(level, bonfire, player, true);
    }

    /** Resting; {@code title}: the mod's "BONFIRE LIT" (not where the game's bonfire event shows its own message). */
    public static void rest(ServerLevel level, BlockPos bonfire, ServerPlayer player, boolean title) {
        BlockState here = level.getBlockState(bonfire);
        if (here.getBlock() instanceof BonfireBlock && !here.getValue(LIT) && title)
            level.setBlock(bonfire, here.setValue(LIT, true), Block.UPDATE_CLIENTS);
        player.setHealth(player.getMaxHealth());
        player.clearFire();
        dev.bs2mc.combat.PlayerStates.clear(player);
        dev.bs2mc.combat.PlayerCombat.refill(player);           // poison, bleeding... all gone (VX Ace: recover all)
        // respawn where the player stands now (a free spot beside the bonfire); forced: no bed needed there
        var spot = LevelData.RespawnData.of(level.dimension(), player.blockPosition(), player.getYRot(), 0.0F);
        player.setRespawnPosition(new ServerPlayer.RespawnConfig(spot, true), false);
        dev.bs2mc.story.PartyDeath.rested(player);
        dev.bs2mc.rpg.Hero.refill(player);                       // the herbal flasks full again (the game's bonfire)               // the party's bonfire now; the ghosts stand up here
        if (title) {
            player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 50, 20));
            player.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("message.bs2mc.bonfire_lit")));
            player.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("message.bs2mc.bonfire_rest")));
        }
        level.playSound(null, bonfire, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 1.0F, 0.8F);
        level.sendParticles(ParticleTypes.FLAME, bonfire.getX() + 0.5, bonfire.getY() + 0.6, bonfire.getZ() + 0.5, 30, 0.3, 0.4, 0.3, 0.02);
        // the party's enemies come back (CLAUDE.md 9.11): every placed enemy of this level, for everyone
        int back = EnemyRoster.get(level).rest(level)
                + dev.bs2mc.story.Symbols.comeBack(dev.bs2mc.story.StoryState.get(level.getServer()));
        if (back > 0) {
            for (ServerPlayer p : level.players())
                p.sendSystemMessage(Component.translatable("message.bs2mc.enemies_back", player.getDisplayName(), back), true);
        }
    }

    /** Client side, every few ticks: the fire's crackle and sparks (as a campfire). */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(LIT)) {
            if (random.nextInt(8) == 0)       // (embers: a cold bonfire still shows where it is)
                level.addParticle(ParticleTypes.SMALL_FLAME, pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, 0.0, 0.005, 0.0);
            return;
        }
        if (random.nextInt(10) == 0) {
            level.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, SoundEvents.CAMPFIRE_CRACKLE,
                    SoundSource.BLOCKS, 0.5F + random.nextFloat(), random.nextFloat() * 0.7F + 0.6F, false);
        }
        if (random.nextInt(3) == 0) {
            level.addParticle(ParticleTypes.FLAME, pos.getX() + 0.3 + random.nextDouble() * 0.4, pos.getY() + 0.5,
                    pos.getZ() + 0.3 + random.nextDouble() * 0.4, 0.0, 0.02, 0.0);
        }
        if (random.nextInt(4) == 0) {
            level.addParticle(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5, 0.0, 0.05, 0.0);
        }
    }
}
