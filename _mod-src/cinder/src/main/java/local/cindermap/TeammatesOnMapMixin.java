package local.cindermap;

import local.cinder.TeammatesOnMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Players that the world map shows from afar: teammates and nobody else. The minimap has its own list, so there is nothing in the world. */
@Pseudo
@Mixin(targets = "xaero.map.radar.tracker.system.PlayerTrackerSystemManager", remap = false)
public class TeammatesOnMapMixin {
    @Inject(method = "getSystems", at = @At("HEAD"), cancellable = true, remap = false)
    private void cinder$teammates(CallbackInfoReturnable<Iterable<?>> cir) {
        cir.setReturnValue(TeammatesOnMap.SYSTEMS);
    }
}
