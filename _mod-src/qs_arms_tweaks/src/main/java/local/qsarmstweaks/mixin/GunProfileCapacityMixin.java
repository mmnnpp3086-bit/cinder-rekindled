package local.qsarmstweaks.mixin;

import io.redspace.irons_artifice.gun.GunProfile;
import local.qsarmstweaks.GunCapacity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Overrides the (hardcoded) magazine capacity of selected guns, e.g. Arquebus 4 -> 6. */
@Mixin(value = GunProfile.class, remap = false)
public abstract class GunProfileCapacityMixin {
    @Inject(method = "magazineCapacity", at = @At("HEAD"), cancellable = true)
    private void qs_arms_tweaks$capacity(CallbackInfoReturnable<Integer> cir) {
        Integer override = GunCapacity.overrideFor((GunProfile) (Object) this);
        if (override != null) {
            cir.setReturnValue(override);
        }
    }
}
