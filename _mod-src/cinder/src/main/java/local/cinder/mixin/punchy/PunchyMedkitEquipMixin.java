package local.cinder.mixin.punchy;

import local.cinder.CinderRegistry;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Punchy takes a Medkit with other contents for a new item and puts the bag away and out again after every bandage.
 * Switching hotbar slots is checked separately in Punchy, so changing between two Medkits still plays the animation.
 */
@Pseudo
@Mixin(targets = "punchy.client.state.HandEquipStateMachine")
public abstract class PunchyMedkitEquipMixin {
    @Inject(method = "hasItemChanged", at = @At("HEAD"), cancellable = true)
    private void cinder$sameMedkit(ItemStack before, ItemStack now, CallbackInfoReturnable<Boolean> cir) {
        if (CinderRegistry.MEDKIT == null || before == null || now == null) return;
        if (before.is(CinderRegistry.MEDKIT.get()) && now.is(CinderRegistry.MEDKIT.get())) cir.setReturnValue(false);
    }
}
