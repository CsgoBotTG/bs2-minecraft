package dev.bs2mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.bs2mc.item.KnightSwordItem;
import dev.bs2mc.map.MapWorld;
import dev.bs2mc.net.MenuPayload;
import dev.bs2mc.rpg.HeldGear;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.ClientAvatarEntity;
import net.minecraft.client.model.HumanoidModel.ArmPose;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.renderstate.AvatarRenderStateModifier;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;
import org.joml.Vector3fc;

/** The normal item layer supplies the wrist transform, arm pose and swing of each avatar. */
final class AvatarHands extends AvatarRenderStateModifier {
    static void register(IEventBus bus) {
        bus.addListener((RegisterRenderStateModifiersEvent event) -> event.registerAvatarEntityModifier(new AvatarHands()));
    }

    @Override public <T extends Avatar & ClientAvatarEntity> void accept(T avatar, AvatarRenderState state) {
        if (!(avatar instanceof Player p) || p.level().dimension() != MapWorld.WONDERLAND
                || p.isSpectator() || p.isInvisible() || p.isScoping()) return;
        if (ScreenFx.hideHands()) {
            state.rightHandItemState.clear();
            state.leftHandItemState.clear();
            state.rightArmPose = state.leftArmPose = ArmPose.EMPTY;
            return;
        }
        var main = state.getMainHandItemStack();
        boolean sword = main.getItem() instanceof KnightSwordItem;
        if (!main.isEmpty() && !sword) return;

        int primary, secondary;
        // Match first person during local slot changes. Other players only expose their synced icons.
        if (p == Minecraft.getInstance().player && MenuPayload.hotbar.size() == 9) {
            secondary = MenuPayload.offhandIcon;
            primary = HeldItemView.choose(true, sword, main.isEmpty(), MenuPayload.weaponIcon, secondary,
                    HeldItemView.selected(p.getInventory().getSelectedSlot()));
        } else {
            var gear = HeldGear.visible(p);
            if (gear == null) return;
            primary = sword ? gear.weapon() : gear.consumable();
            secondary = gear.offhand();
        }

        boolean right = state.mainArm == HumanoidArm.RIGHT;
        boolean guarding = sword && (right ? state.rightArmPose : state.leftArmPose) == ArmPose.BLOCK;
        boolean shieldRaised = false;
        if (p.getOffhandItem().isEmpty() && secondary > 0) {
            var role = HeldPose.of(secondary, false, false);
            boolean block = guarding && role == HeldPose.SHIELD;
            shieldRaised = replace(state, !right, secondary, role, block) && block;
        }
        if (sword && primary == 0) state.getMainHandItemState().clear();
        else if (primary > 0)
            replace(state, right, primary, HeldPose.of(primary, true, sword), guarding && !shieldRaised);
    }

    private static boolean replace(AvatarRenderState state, boolean right, int id, HeldPose role, boolean raised) {
        var atlas = BattlerTextures.system("IconSet");
        var icon = HeldIcon.get(atlas, id);
        if (icon == null) return false;
        var hand = right ? state.rightHandItemState : state.leftHandItemState;
        hand.clear();
        hand.newLayer().setupSpecialModel(Model.INSTANCE, new Grip(atlas, icon, role, right, raised));
        // Empty vanilla stacks otherwise leave the flask and the shield swinging like bare arms.
        var arm = raised ? ArmPose.BLOCK : ArmPose.ITEM;
        if (right) state.rightArmPose = arm;
        else state.leftArmPose = arm;
        return true;
    }

    private record Grip(Identifier atlas, HeldIcon icon, HeldPose role, boolean right, boolean raised) {}

    private enum Model implements SpecialModelRenderer<Grip> {
        INSTANCE;
        @Override public void submit(Grip grip, PoseStack stack, SubmitNodeCollector collector, int light,
                                     int overlay, boolean foil, int outline) {
            if (grip == null) return;
            stack.pushPose();
            // Cancel ItemTransform.NO_TRANSFORM. ItemInHandLayer puts the pivot at the front
            // bottom corner of the hand. Bring it 2 model pixels up and 1.5 back into the palm.
            stack.translate(.5F, .5F - 1.5F / 16F, .5F + 2F / 16F);
            grip.role.third(stack, grip.right ? 1 : -1, grip.raised, grip.icon);
            grip.icon.submit(grip.atlas, stack, collector, light, grip.role.byHandle());
            stack.popPose();
        }

        // This model is injected into the hand only, never baked for stacks in an inventory.
        @Override public void getExtents(Consumer<Vector3fc> output) {}
        @Override public Grip extractArgument(ItemStack stack) { return null; }
    }
}
