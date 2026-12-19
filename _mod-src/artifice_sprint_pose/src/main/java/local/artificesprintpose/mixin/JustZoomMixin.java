package local.artificesprintpose.mixin;

import local.artificesprintpose.SprintPoseConfig;
import local.artificesprintpose.SprintPoseState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Disables the Just Zoom keybind zoom while an Iron's Arms and Artifice gun is held. */
@Pseudo
@Mixin(targets = "de.keksuccino.justzoom.ZoomHandler")
public abstract class JustZoomMixin {
    @Inject(method = "isZoomKeyActive", at = @At("HEAD"), cancellable = true)
    private static void artifice_sprint_pose$noZoomWithGuns(CallbackInfoReturnable<Boolean> cir) {
        if (!SprintPoseConfig.BLOCK_JUST_ZOOM_WITH_GUNS.get()) return;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && (SprintPoseState.isGun(player.getMainHandItem()) || SprintPoseState.isGun(player.getOffhandItem()))) {
            cir.setReturnValue(false);
        }
    }
}
