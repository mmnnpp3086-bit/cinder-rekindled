package local.cinderarms.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import local.cinderarms.client.ReflexAim;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gleiche Stelle wie die Sprint-/Senk-Pose in artifice_sprint_pose. */
@Mixin(ItemInHandRenderer.class)
public abstract class ReflexPoseMixin {
    @Inject(method = "renderArmWithItem", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", shift = At.Shift.AFTER, ordinal = 0))
    private void cinder_arms$aimPose(AbstractClientPlayer player, float partialTicks, float pitch, InteractionHand hand, float swing,
            ItemStack stack, float equip, PoseStack poseStack, MultiBufferSource buffer, int light, CallbackInfo ci) {
        if (hand == InteractionHand.MAIN_HAND) ReflexAim.apply(player, stack, partialTicks, poseStack);
    }
}
