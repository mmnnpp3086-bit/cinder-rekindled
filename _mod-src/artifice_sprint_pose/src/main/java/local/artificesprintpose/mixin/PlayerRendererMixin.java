package local.artificesprintpose.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import local.artificesprintpose.ThirdPersonSprintPose;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Marks first-person hand rendering so the third-person sprint pose never touches the first-person arm. */
@Mixin(PlayerRenderer.class)
public abstract class PlayerRendererMixin {
    @Inject(method = "renderHand", at = @At("HEAD"))
    private void artifice_sprint_pose$beginHand(PoseStack poseStack, MultiBufferSource buffer, int light,
                                                AbstractClientPlayer player, ModelPart arm, ModelPart sleeve, CallbackInfo ci) {
        ThirdPersonSprintPose.beginFirstPersonHand();
    }

    @Inject(method = "renderHand", at = @At("RETURN"))
    private void artifice_sprint_pose$endHand(PoseStack poseStack, MultiBufferSource buffer, int light,
                                              AbstractClientPlayer player, ModelPart arm, ModelPart sleeve, CallbackInfo ci) {
        ThirdPersonSprintPose.endFirstPersonHand();
    }
}
