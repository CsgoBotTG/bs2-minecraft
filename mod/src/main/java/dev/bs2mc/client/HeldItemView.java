package dev.bs2mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.bs2mc.item.KnightSwordItem;
import dev.bs2mc.net.MenuPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.neoforged.neoforge.client.event.RenderHandEvent;

/** First-person presentation only. The real stacks still own attacks, guard and item use. */
final class HeldItemView {
    private HeldItemView() {}

    static int choose(boolean main, boolean sword, boolean empty, int weapon, int offhand, MenuPayload.Entry slot) {
        if (!main) return empty && offhand > 0 ? offhand : -1;
        if (sword) return weapon;
        if (!empty || slot == null || !slot.enabled() || slot.binding() < 4 || slot.binding() % 4 != 0
                || !slot.about().equals("consumable") || slot.icon() <= 0) return -1;
        return slot.icon();
    }

    static void render(RenderHandEvent event) {
        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (!StatesHud.customBar(mc) || player == null || player.isInvisible() || player.isScoping()
                || mc.getCameraEntity() != player || !mc.options.getCameraType().isFirstPerson()) return;
        boolean main = event.getHand() == InteractionHand.MAIN_HAND;
        var stack = event.getItemStack();
        boolean sword = stack.getItem() instanceof KnightSwordItem;
        if (!main && (!player.getOffhandItem().isEmpty() || !player.getMainHandItem().isEmpty()
                && !(player.getMainHandItem().getItem() instanceof KnightSwordItem))) return;
        var bar = MenuPayload.hotbar;
        var slot = bar.size() == 9 ? bar.get(player.getInventory().getSelectedSlot()) : null;
        int index = choose(main, sword, stack.isEmpty(), MenuPayload.weaponIcon, MenuPayload.offhandIcon, slot);
        if (index < 0) return;
        var atlas = index == 0 ? null : BattlerTextures.system("IconSet");
        var icon = index == 0 ? null : HeldIcon.get(atlas, index);
        if (index > 0 && icon == null) return;

        // Only replace the vanilla hand after checking the source, including blank atlas cells.
        event.setCanceled(true);
        var pose = event.getPoseStack();
        boolean right = (player.getMainArm() == HumanoidArm.RIGHT) == main;
        int sign = right ? 1 : -1;
        boolean guard = player.isUsingItem() && player.getUseItem().getItem() instanceof KnightSwordItem;
        pose.pushPose();
        grip(pose, sign, event.getSwingProgress(), event.getEquipProgress(), guard);
        var renderer = mc.getEntityRenderDispatcher().getPlayerRenderer(player);
        var skin = player.getSkin().body().texturePath();
        var collector = event.getSubmitNodeCollector();
        int light = event.getPackedLight();
        // The wrist is ten model pixels below the shoulder. Keep it at the item pivot as the arm swings.
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(sign * 23));
        pose.mulPose(Axis.XP.rotationDegrees(-65));
        pose.scale(.78F, .78F, .78F);
        pose.translate(sign * 6.8F / 16F, -10F / 16F, 0);
        if (right) renderer.renderRightHand(pose, collector, light, skin, player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE), player);
        else renderer.renderLeftHand(pose, collector, light, skin, player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE), player);
        pose.popPose();
        if (icon != null) {
            if (sword) {
                pose.mulPose(Axis.ZP.rotationDegrees(sign * (guard ? 58 : 12)));
                pose.mulPose(Axis.XP.rotationDegrees(-14));
            } else {
                pose.translate(0, main ? .135F : .055F, main ? .03F : .105F);
            }
            pose.mulPose(Axis.YP.rotationDegrees(sign * (main ? -16 : 24)));
            float scale = sword ? .020F : main ? .013F : .018F;
            pose.scale(scale, scale, scale);
            icon.submit(atlas, pose, collector, light, sword);
        }
        pose.popPose();
    }

    private static void grip(PoseStack pose, int sign, float attack, float equip, boolean guard) {
        float swing = (float) Math.sin(Math.sqrt(attack) * Math.PI);
        float lift = (float) Math.sin(Math.sqrt(attack) * 2 * Math.PI);
        pose.translate(sign * (.425F - .21F * swing - (guard ? .11F : 0)),
                -.335F + .13F * lift - .55F * equip + (guard ? .14F : 0), -.74F - .16F * swing);
        pose.mulPose(Axis.ZP.rotationDegrees(sign * 40 * swing));
        pose.mulPose(Axis.XP.rotationDegrees(-52 * swing));
    }
}
