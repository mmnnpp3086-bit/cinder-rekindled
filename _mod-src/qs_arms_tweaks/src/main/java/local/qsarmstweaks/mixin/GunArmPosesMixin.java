package local.qsarmstweaks.mixin;

import io.redspace.irons_artifice.client.gun.GunArmPoses;
import local.qsarmstweaks.TwoHanded;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Iron's (and EMF compat) gun arm poses: treat a hidden off-hand gun as not held. */
@Mixin(value = GunArmPoses.class, remap = false)
public abstract class GunArmPosesMixin {
    @Inject(method = "itemHeldByArm", at = @At("HEAD"), cancellable = true)
    private static void qs_arms_tweaks$hiddenOffhand(LivingEntity entity, HumanoidArm arm, CallbackInfoReturnable<ItemStack> cir) {
        if (entity.getMainArm() != arm && TwoHanded.hideOffhand(entity)) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }
}
