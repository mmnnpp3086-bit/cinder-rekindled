package local.qsarmstweaks.mixin;

import io.redspace.irons_artifice.item.GunItem;
import local.qsarmstweaks.GunDurability;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Guns with durability: the vanilla (bottom) item bar shows durability like a tool; ammo moves to the top. */
@Mixin(value = GunItem.class, remap = false)
public abstract class GunItemBarMixin {
    @Inject(method = "isBarVisible", at = @At("HEAD"), cancellable = true)
    private void qs_arms_tweaks$durabilityVisible(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (GunDurability.hasDurability(stack)) {
            cir.setReturnValue(stack.isDamaged());
        }
    }

    @Inject(method = "getBarWidth", at = @At("HEAD"), cancellable = true)
    private void qs_arms_tweaks$durabilityWidth(ItemStack stack, CallbackInfoReturnable<Integer> cir) {
        if (GunDurability.hasDurability(stack)) {
            cir.setReturnValue(GunDurability.durabilityBarWidth(stack));
        }
    }

    @Inject(method = "getBarColor", at = @At("HEAD"), cancellable = true)
    private void qs_arms_tweaks$durabilityColor(ItemStack stack, CallbackInfoReturnable<Integer> cir) {
        if (GunDurability.hasDurability(stack)) {
            cir.setReturnValue(GunDurability.durabilityBarColor(stack));
        }
    }
}
