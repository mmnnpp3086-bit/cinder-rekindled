package local.artificesprintpose.mixin;

import local.artificesprintpose.SprintPoseState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Q's Arms Addon fires off-hand guns through its own client handler, not Iron's InputHandler, so the
 * sprint / manual-lower fire block has to be applied there too.
 */
@Pseudo
@Mixin(targets = "com.qs.armsaddon.client.OffhandGunClientHandler", remap = false)
public abstract class OffhandFireMixin {
    @Inject(method = "tryFireOffhand", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void artifice_sprint_pose$blockOffhandFire(CallbackInfo ci) {
        if (SprintPoseState.shouldBlockOffhandFire()) ci.cancel();
    }
}
