package local.cinderarms.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.redspace.irons_artifice.client.gun.GunArmPoses;
import java.util.function.Supplier;
import local.cinderarms.EmberSight;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Third Person: mit dem Ember Sight dieselbe Zielhaltung wie mit dem Scope. */
@Mixin(GunArmPoses.class)
public abstract class EmberSightArmPoseMixin {
    @WrapOperation(method = "handleUseAnimation", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;has(Ljava/util/function/Supplier;)Z"))
    private static boolean cinder_arms$aimPose(ItemStack stack, Supplier<?> type, Operation<Boolean> original) {
        return original.call(stack, type) || EmberSight.canAim(stack);
    }
}
