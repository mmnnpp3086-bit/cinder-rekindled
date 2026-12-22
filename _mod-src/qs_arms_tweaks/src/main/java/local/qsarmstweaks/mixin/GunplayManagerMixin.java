package local.qsarmstweaks.mixin;

import io.redspace.irons_artifice.data.ReloadResult;
import io.redspace.irons_artifice.gun.ShotProfile;
import io.redspace.irons_artifice.item.GunplayManager;
import local.qsarmstweaks.SlugModifier;
import local.qsarmstweaks.TwoHanded;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Two-handed guns never start a reload while they sit in the off hand (Q's Arms' Mechanical Reloader,
 * showdown instant reload...). Returns a result without feedback sound so nothing beeps every tick.
 * Priority below default so this runs before Q's Arms' own HEAD hook on the same method.
 */
@Mixin(value = GunplayManager.class, remap = false, priority = 500)
public abstract class GunplayManagerMixin {
    @Inject(method = "attemptStartReload", at = @At("HEAD"), cancellable = true)
    private static void qs_arms_tweaks$noOffhandTwoHanderReload(LivingEntity living, ItemStack stack,
                                                                CallbackInfoReturnable<ReloadResult> cir) {
        if (TwoHanded.isOffhandTwoHander(living, stack)) {
            cir.setReturnValue(ReloadResult.STARTING_RELOAD);
        }
    }

    /** Slug Modifier: one projectile, applied after every other modifier, for the shot as well as the gun tooltip. */
    @Inject(method = "compose", at = @At("RETURN"))
    private static void qs_arms_tweaks$slugSingleProjectile(CallbackInfoReturnable<ShotProfile> cir) {
        SlugModifier.collapse(cir.getReturnValue());
    }
}
