package local.cinder.mixin.weight;

import local.cinder.ContainerWeight;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Adds the contents of containers to the weight of a stack, see {@link ContainerWeight}. */
@Pseudo
@Mixin(targets = "com.github.wolfiewaffle.event.InventoryEvent", remap = false)
public abstract class InventoryWeightMixin {
    @Inject(method = "getWeightStack", at = @At("RETURN"), cancellable = true)
    private static void cinder$addContents(ItemStack stack, CallbackInfoReturnable<Float> cir) {
        float contents = ContainerWeight.contents(stack);
        if (contents > 0) cir.setReturnValue(cir.getReturnValueF() + contents * stack.getCount());
    }
}
