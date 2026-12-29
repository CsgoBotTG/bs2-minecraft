package dev.bs2mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.bs2mc.item.KnightSwordItem;
import dev.bs2mc.net.MenuPayload;
import dev.bs2mc.rpg.HeldGear;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.player.PlayerModelType;
import net.neoforged.neoforge.client.event.RenderHandEvent;

/** First-person presentation only. The real stacks still own attacks, guard and item use. */
final class HeldItemView {
    private static final Motion MAIN = new Motion(), OFF = new Motion();

    private HeldItemView() {}

    static int choose(boolean main, boolean sword, boolean empty, int weapon, int offhand, MenuPayload.Entry slot) {
        if (!main) return empty && offhand > 0 ? offhand : -1;
        if (sword) return weapon;
        return empty ? HeldGear.consumable(slot) : -1;
    }

    static MenuPayload.Entry selected(int slot) {
        var bar = MenuPayload.hotbar;
        return bar.size() == 9 ? bar.get(slot) : null;
    }

    static void render(RenderHandEvent event) {
        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (player != null && mc.getCameraEntity() == player && ScreenFx.hideHands()) {
            event.setCanceled(true);
            return;
        }
        if (!StatesHud.customBar(mc) || player == null || player.isInvisible() || player.isScoping()
                || mc.getCameraEntity() != player || !mc.options.getCameraType().isFirstPerson()) return;
        boolean main = event.getHand() == InteractionHand.MAIN_HAND;
        var stack = event.getItemStack();
        boolean sword = stack.getItem() instanceof KnightSwordItem;
        if (!main && (!player.getOffhandItem().isEmpty() || !player.getMainHandItem().isEmpty()
                && !(player.getMainHandItem().getItem() instanceof KnightSwordItem))) return;
        int offhand = MenuPayload.offhandIcon;
        int index = choose(main, sword, stack.isEmpty(), MenuPayload.weaponIcon, offhand,
                selected(player.getInventory().getSelectedSlot()));
        if (index < 0) return;
        var atlas = index == 0 ? null : BattlerTextures.system("IconSet");
        var icon = index == 0 ? null : HeldIcon.get(atlas, index);
        if (index > 0 && icon == null) return;

        // Only replace the vanilla hand after checking the source, including blank atlas cells.
        event.setCanceled(true);
        var pose = event.getPoseStack();
        boolean right = (player.getMainArm() == HumanoidArm.RIGHT) == main;
        int side = right ? 1 : -1;
        var role = HeldPose.of(index, main, sword);
        boolean shield = offhand > 0 && player.getOffhandItem().isEmpty()
                && HeldPose.of(offhand, false, false) == HeldPose.SHIELD;
        boolean guarding = player.isUsingItem() && player.getUseItem().getItem() instanceof KnightSwordItem;
        var motion = main ? MAIN : OFF;
        motion.update(player.getId(), player.tickCount + event.getPartialTick(), index, guarding && (main || shield));
        float attack = (float) Math.sqrt(event.getSwingProgress());
        float swing = (float) Math.sin(attack * Math.PI);
        float lift = (float) Math.sin(attack * 2 * Math.PI);
        float equip = Math.max(event.getEquipProgress(), motion.equip);
        pose.pushPose();
        grip(pose, side, swing, lift, equip, motion.guard, role, shield);
        var renderer = mc.getEntityRenderDispatcher().getPlayerRenderer(player);
        var skin = player.getSkin();
        var texture = skin.body().texturePath();
        var collector = event.getSubmitNodeCollector();
        int light = event.getPackedLight();
        pose.pushPose();
        arm(pose, side, skin.model() == PlayerModelType.SLIM);
        if (right) renderer.renderRightHand(pose, collector, light, texture, player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE), player);
        else renderer.renderLeftHand(pose, collector, light, texture, player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE), player);
        pose.popPose();
        if (icon != null) {
            role.first(pose, side, swing, motion.guard, shield, icon);
            icon.submit(atlas, pose, collector, light, role.byHandle());
        }
        pose.popPose();
    }

    static void arm(PoseStack pose, int side, boolean slim) {
        pose.mulPose(Axis.YP.rotationDegrees(side * 23));
        pose.mulPose(Axis.XP.rotationDegrees(-65));
        pose.scale(.78F, .78F, .78F);
        // Undo AvatarRenderer's shoulder offset and 0.1 radian roll around that shoulder.
        // Centre the fist eight pixels down the arm, half a pixel narrower on slim skins.
        pose.translate(side * (slim ? .5F : 1F) / 16F, -8F / 16F, 0);
        pose.mulPose(Axis.ZP.rotation(-side * .1F));
        pose.translate(side * 5F / 16F, -2F / 16F, 0);
    }

    static void grip(PoseStack pose, int side, float swing, float lift, float equip, float guard,
                     HeldPose role, boolean hasShield) {
        boolean offShield = role == HeldPose.SHIELD;
        float rest = switch (role) {
            case GUN -> -.19F;
            case FIST -> -.24F;
            case SHIELD -> -.275F;
            default -> -.33F;
        };
        // A shield leads the guard. Without one, bring the blade across below the reticle.
        float reach = offShield ? .22F : hasShield ? .04F : .11F;
        float raise = offShield ? .135F : hasShield ? .045F : .11F;
        pose.translate(side * (.425F - .21F * swing - reach * guard),
                rest + .13F * lift - .55F * equip * (1 - swing) + raise * guard,
                -.74F - .16F * swing - (offShield ? .075F * guard : 0));
        pose.mulPose(Axis.ZP.rotationDegrees(side * 11 * swing));
    }

    /** Vanilla has no equip animation when the icon changes on an unchanged stack. */
    static final class Motion {
        private int player, icon;
        private float tick = -1;
        float guard, equip;

        void update(int player, float now, int icon, boolean guarding) {
            float elapsed = now - tick;
            float target = guarding ? 1 : 0;
            if (tick < 0 || this.player != player || elapsed < 0 || elapsed > 5) {
                guard = target;
                equip = 0;
            } else {
                guard += Math.clamp(target - guard, -elapsed / 3, elapsed / 3);
                equip = icon != this.icon ? .5F : Math.max(0, equip - elapsed / 6);
            }
            this.icon = icon;
            this.player = player;
            tick = now;
        }
    }
}
