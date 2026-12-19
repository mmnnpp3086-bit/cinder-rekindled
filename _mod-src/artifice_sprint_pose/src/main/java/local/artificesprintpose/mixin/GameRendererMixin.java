package local.artificesprintpose.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import local.artificesprintpose.SprintPoseConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Disables view bobbing while any GUI screen is open (useful with InvMove). */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
    private void artifice_sprint_pose$noBobbingInScreens(PoseStack poseStack, float partialTicks, CallbackInfo ci) {
        if (SprintPoseConfig.NO_BOBBING_IN_SCREENS.get() && Minecraft.getInstance().screen != null) ci.cancel();
    }
}
