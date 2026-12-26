package local.cinder.mixin;

import local.cinder.Insurance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Enchantments whose supported_items is the placeholder tag #cinder:enchantable/insurance
 * accept every non-stackable item (max stack size 1). Runs on client and server (anvil preview).
 */
@Mixin(Enchantment.class)
public abstract class EnchantmentMixin {
    @Shadow @Final private Enchantment.EnchantmentDefinition definition;

    @Inject(method = "isSupportedItem", at = @At("HEAD"), cancellable = true)
    private void cinder$insuranceSupportsUnstackables(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        var tag = definition.supportedItems().unwrapKey();
        if (tag.isPresent() && tag.get().equals(Insurance.SUPPORTED_TAG)) {
            cir.setReturnValue(stack.getMaxStackSize() == 1 && !local.cinder.TeleportationCurse.isCursed(stack));
        }
    }
}
