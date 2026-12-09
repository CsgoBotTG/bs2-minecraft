package dev.bs2mc.item;

import dev.bs2mc.combat.PlayerCombat;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.level.Level;

/**
 * The knight's sword: strikes like a sword (left button) and guards (hold right button) - BS2's Guard.
 * While held up, a blow from in front does half; raised just before the blow (a perfect guard) it does nothing
 * ({@link PlayerCombat#takeBlow}).
 */
public class KnightSwordItem extends Item {
    public KnightSwordItem(Item.Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        if (!level.isClientSide()) PlayerCombat.startGuard(player, level.getGameTime());
        return InteractionResult.CONSUME;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.BLOCK;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 72000;                                   // held as long as the button is (an hour)
    }
}
