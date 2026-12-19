package local.artificesprintpose.mixin;

import local.artificesprintpose.SprintPoseState;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Blocks Iron's Arms and Artifice from firing while the player is sprinting. */
@Pseudo
@Mixin(targets = "io.redspace.irons_artifice.client.InputHandler")
public abstract class InputHandlerMixin {
    @Inject(method = "tryFire", at = @At("HEAD"), cancellable = true)
    private static void artifice_sprint_pose$blockFireWhileSprinting(CallbackInfo ci) {
        if (SprintPoseState.shouldBlockFire()) ci.cancel();
    }
}
