package local.artificesprintpose.mixin;

import local.artificesprintpose.SprintPoseState;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Prevents sprinting while a gun is being reloaded. */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
    @Inject(method = "canStartSprinting", at = @At("HEAD"), cancellable = true)
    private void artifice_sprint_pose$noSprintStartWhileReloading(CallbackInfoReturnable<Boolean> cir) {
        if (SprintPoseState.shouldBlockSprint((LocalPlayer) (Object) this)) cir.setReturnValue(false);
    }

    @Inject(method = "aiStep", at = @At("TAIL"))
    private void artifice_sprint_pose$stopSprintWhileReloading(CallbackInfo ci) {
        LocalPlayer self = (LocalPlayer) (Object) this;
        if (self.isSprinting() && SprintPoseState.shouldBlockSprint(self)) self.setSprinting(false);
    }
}
