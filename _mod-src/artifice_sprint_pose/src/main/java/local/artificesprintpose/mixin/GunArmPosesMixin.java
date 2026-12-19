package local.artificesprintpose.mixin;

import io.redspace.irons_artifice.client.gun.GunArmPoses;
import local.artificesprintpose.ThirdPersonSprintPose;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * EMF compat (emf-compat-irons-artifice) recomputes the gun arm pose via applyHeldGunPoses and re-applies it
 * after EMF animations, so the lowering must also be baked into that recomputed pose.
 */
@Mixin(value = GunArmPoses.class, remap = false)
public abstract class GunArmPosesMixin {
    @Inject(method = "applyHeldGunPoses", at = @At("TAIL"))
    private static void artifice_sprint_pose$thirdPersonSprint(HumanoidModel<?> model, LivingEntity entity, CallbackInfo ci) {
        ThirdPersonSprintPose.apply(model, entity);
    }
}
