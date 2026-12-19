package local.artificesprintpose.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import local.artificesprintpose.NoGunSwing;
import local.artificesprintpose.SprintPoseState;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
    @Inject(
            method = "renderArmWithItem",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", shift = At.Shift.AFTER, ordinal = 0)
    )
    private void artifice_sprint_pose$applySprintPose(AbstractClientPlayer player, float partialTicks, float pitch,
                                                      InteractionHand hand, float swingProgress, ItemStack stack,
                                                      float equippedProgress, PoseStack poseStack,
                                                      MultiBufferSource buffer, int combinedLight, CallbackInfo ci) {
        SprintPoseState.apply(player, hand, stack, partialTicks, poseStack);
    }

    /** First person: no hand swing for guns, whatever triggered it (see NoGunSwing). */
    @ModifyVariable(method = "renderArmWithItem", at = @At("HEAD"), argsOnly = true, index = 5)
    private float artifice_sprint_pose$noGunSwing(float swingProgress, AbstractClientPlayer player, float partialTicks,
                                                  float pitch, InteractionHand hand, float swing, ItemStack stack) {
        return NoGunSwing.enabled() && NoGunSwing.isGun(stack) ? 0.0F : swingProgress;
    }
}
