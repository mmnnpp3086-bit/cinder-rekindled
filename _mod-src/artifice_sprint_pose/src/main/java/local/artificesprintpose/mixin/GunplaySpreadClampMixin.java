package local.artificesprintpose.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.redspace.irons_artifice.item.GunplayManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Iron's does not clamp bullet spread; a negative value (e.g. -1 from Spiral Tip on an accurate gun)
 * would mirror back into spread. Clamp the base spread at 0.
 */
@Mixin(value = GunplayManager.class, remap = false)
public abstract class GunplaySpreadClampMixin {
    @ModifyExpressionValue(
            method = "getSpreadForEntity",
            at = @At(value = "INVOKE",
                    target = "Lio/redspace/irons_artifice/gun/ShotProfile;value(Lio/redspace/irons_artifice/data/ComponentType;)D",
                    ordinal = 0)
    )
    private static double artifice_sprint_pose$clampSpread(double spread) {
        return Math.max(0.0, spread);
    }
}
