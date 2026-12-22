package local.qsarmstweaks.mixin;

import io.redspace.irons_artifice.data.ShotComponentMap;
import io.redspace.irons_artifice.gun.GunProfile;
import local.qsarmstweaks.GunDamage;
import local.qsarmstweaks.GunReloadSpeed;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Base reload speed (GunReloadSpeed) and damage (Blunderbuss 22 -> 20) of selected guns. The base map is built anew on every call. */
@Mixin(value = GunProfile.class, remap = false)
public abstract class GunProfileReloadSpeedMixin {
    @Inject(method = "baseProfile", at = @At("RETURN"))
    private void qs_arms_tweaks$reloadSpeed(CallbackInfoReturnable<ShotComponentMap> cir) {
        GunReloadSpeed.apply((GunProfile) (Object) this, cir.getReturnValue());
        GunDamage.apply((GunProfile) (Object) this, cir.getReturnValue());
    }
}
