package local.cindermap;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The option for tracked players is locked off, but on the world map they are only teammates (see TeammatesOnMapMixin). */
@Pseudo
@Mixin(targets = "xaero.map.radar.tracker.PlayerTrackerMapElementRenderer", remap = false)
public class ShowTeammatesMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true, remap = false)
    private void cinder$teammates(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(true);
    }
}
