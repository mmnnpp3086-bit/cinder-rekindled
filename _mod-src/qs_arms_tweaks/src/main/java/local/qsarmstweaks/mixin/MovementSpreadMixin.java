package local.qsarmstweaks.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.redspace.irons_artifice.item.GunplayManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Makes the movement spread penalty 30% harsher. Iron's computes
 * {@code clamp(7.5 * speed - 0.05, 0, 20)} degrees; we scale that result by 1.3
 * (so the cap effectively becomes 26). Chains with Artifice's Assortie gyroscope
 * (0 stays 0) and Q's monocle (scales whatever penalty remains).
 */
@Mixin(value = GunplayManager.class, remap = false)
public abstract class MovementSpreadMixin {
    private static final float MOVEMENT_PENALTY_MULTIPLIER = 1.3F;

    @ModifyExpressionValue(
            method = "getSpreadForEntity",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;clamp(FFF)F"))
    private static float qs_arms_tweaks$harsherMovementPenalty(float penalty) {
        return penalty * MOVEMENT_PENALTY_MULTIPLIER;
    }
}
