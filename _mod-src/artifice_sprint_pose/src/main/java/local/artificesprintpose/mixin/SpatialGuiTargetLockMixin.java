package local.artificesprintpose.mixin;

import local.artificesprintpose.SprintPoseConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.tastytrash.spatialGUI.client.SpatialGUIClient;
import org.tastytrash.spatialGUI.render.SpatialGUIRenderer;

/**
 * Spatial GUI keeps the camera locked on the GUI target until the close animation has finished.
 * This releases the lock the moment the screen is closed (key press) instead.
 */
@Pseudo
@Mixin(targets = "org.tastytrash.spatialGUI.util.TargetLock")
public abstract class SpatialGuiTargetLockMixin {
    @Shadow private static boolean active;

    @Shadow
    private static void clear() {
        throw new AssertionError();
    }

    @Inject(method = "doUpdate", at = @At("HEAD"), cancellable = true)
    private static void artifice_sprint_pose$releaseOnClose(float partialTick, CallbackInfo ci) {
        if (!active || !SprintPoseConfig.RELEASE_SPATIAL_GUI_LOCK_ON_CLOSE.get()) return;
        SpatialGUIRenderer renderer = SpatialGUIClient.renderer();
        if (renderer != null && renderer.getHookedScreen() == null) {
            clear();
            ci.cancel();
        }
    }
}
