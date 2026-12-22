package local.qsarmstweaks.mixin;

import io.redspace.irons_artifice.menu.GunContainer;
import local.qsarmstweaks.SlugModifier;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The Slug Modifier only fits into guns that fire several projectiles per shot. */
@Mixin(value = GunContainer.class, remap = false)
public abstract class GunContainerMixin {
    @Shadow
    @Final
    private ItemStack stack;

    @Inject(method = "canPlaceItem", at = @At("HEAD"), cancellable = true)
    private void qs_arms_tweaks$slugOnlyOnShotguns(int slot, ItemStack modifier, CallbackInfoReturnable<Boolean> cir) {
        if (SlugModifier.isSlug(modifier) && !SlugModifier.canInstallOn(stack)) {
            cir.setReturnValue(false);
        }
    }
}
