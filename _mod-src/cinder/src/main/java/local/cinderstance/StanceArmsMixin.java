package local.cinderstance;

import local.cinder.StanceClient;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Arms of a player with the open backpack or the map, after the poses of guns and their lowering. */
@Mixin(value = HumanoidModel.class, priority = 1500)
public class StanceArmsMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void cinder$stance(LivingEntity entity, float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch, CallbackInfo ci) {
        StanceClient.poseArms(entity, (HumanoidModel<?>) (Object) this, age);
    }
}
