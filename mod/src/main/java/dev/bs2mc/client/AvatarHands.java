package dev.bs2mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.bs2mc.item.KnightSwordItem;
import dev.bs2mc.map.MapWorld;
import dev.bs2mc.rpg.HeldGear;
import java.util.function.Consumer;
import net.minecraft.client.entity.ClientAvatarEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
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

/** The normal item layer supplies the wrist transform, arm pose, swing and guard of each avatar. */
final class AvatarHands extends AvatarRenderStateModifier {
    static void register(IEventBus bus) {
        bus.addListener((RegisterRenderStateModifiersEvent event) -> event.registerAvatarEntityModifier(new AvatarHands()));
    }

    @Override public <T extends Avatar & ClientAvatarEntity> void accept(T avatar, AvatarRenderState state) {
        if (!(avatar instanceof Player p) || p.level().dimension()!=MapWorld.WONDERLAND
                || p.isSpectator() || p.isInvisible() || p.isScoping()) return;
        var gear = HeldGear.visible(p);
        if (gear==null) return;
        var main = state.getMainHandItemStack();
        boolean sword = main.getItem() instanceof KnightSwordItem;
        if (!main.isEmpty() && !sword) return;
        boolean right = state.mainArm == HumanoidArm.RIGHT;
        replace(state.getMainHandItemState(), sword ? gear.weapon() : gear.consumable(), sword, false, right);
        if (p.getOffhandItem().isEmpty() && gear.offhand()>0)
            replace(right ? state.leftHandItemState : state.rightHandItemState, gear.offhand(), false, true, !right);
    }

    private static void replace(ItemStackRenderState hand, int id, boolean weapon, boolean shield, boolean right) {
        if (id<0) return;
        if (weapon && id==0) {
            hand.clear();
            return;
        }
        var atlas = BattlerTextures.system("IconSet");
        var icon = HeldIcon.get(atlas,id);
        if (icon==null) return;
        hand.clear();
        hand.newLayer().setupSpecialModel(Model.INSTANCE,new Grip(atlas,icon,weapon,shield,right));
    }

    private record Grip(Identifier atlas, HeldIcon icon, boolean weapon, boolean shield, boolean right) {}

    private enum Model implements SpecialModelRenderer<Grip> {
        INSTANCE;
        @Override public void submit(Grip grip, PoseStack stack, SubmitNodeCollector collector, int light,
                                     int overlay, boolean foil, int outline) {
            if (grip==null) return;
            int side = grip.right ? 1 : -1;
            stack.pushPose();
            // ItemTransform.NO_TRANSFORM centres a unit cube at the wrist. HeldIcon
            // already uses the handle as its origin. Local Y points forward, Z up.
            stack.translate(.5F,.5F,.5F);
            if (grip.weapon) {
                stack.mulPose(Axis.XP.rotationDegrees(49));
                stack.mulPose(Axis.YP.rotationDegrees(56*side));
            } else if (grip.shield) {
                stack.translate(.13F*side,.06F,.08F);
                stack.mulPose(Axis.XP.rotationDegrees(90));
                stack.mulPose(Axis.YP.rotationDegrees(-48*side));
            } else {
                stack.translate(0,.07F,.08F);
                stack.mulPose(Axis.XP.rotationDegrees(90));
                stack.mulPose(Axis.YP.rotationDegrees(-20*side));
            }
            float scale = grip.weapon ? .042F : grip.shield ? .036F : .022F;
            stack.scale(scale,scale,scale);
            grip.icon.submit(grip.atlas,stack,collector,light,grip.weapon);
            stack.popPose();
        }

        // This model is injected into the hand only, never baked for stacks in an inventory.
        @Override public void getExtents(Consumer<Vector3fc> output) {}
        @Override public Grip extractArgument(ItemStack stack) { return null; }
    }
}
