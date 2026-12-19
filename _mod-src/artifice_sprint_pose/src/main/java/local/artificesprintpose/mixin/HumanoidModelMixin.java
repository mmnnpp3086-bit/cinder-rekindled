package local.artificesprintpose.mixin;

import local.artificesprintpose.ThirdPersonSprintPose;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Third-person sprint pose: lowers the gun arm(s) after vanilla/Iron's arm poses (before PlayerModel copies sleeves). */
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void artifice_sprint_pose$thirdPersonSprint(LivingEntity entity, float limbSwing, float limbSwingAmount,
                                                        float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
        ThirdPersonSprintPose.apply((HumanoidModel<?>) (Object) this, entity);
    }
}
