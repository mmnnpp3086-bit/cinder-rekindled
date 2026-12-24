package local.cinder.mixin.punchy;

import local.cinder.CinderRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Punchy draws its own hands and so hides No Man's Land's bandage animation. The loose bandages are on the item
 * blacklist in Punchy's config for that reason; this does the same for the Medkit, but only while bandaging, so it is
 * still held Punchy-style the rest of the time and nobody has to change their config.
 */
@Pseudo
@Mixin(targets = "punchy.config.PunchyConfig")
public abstract class PunchyMedkitMixin {
    @Inject(method = {"isItemBlacklisted", "isItemBlacklistDualHanded"}, at = @At("HEAD"), cancellable = true)
    private static void cinder$medkitWhileBandaging(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (CinderRegistry.MEDKIT == null || stack == null || !stack.is(CinderRegistry.MEDKIT.get())) return;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && player.isUsingItem() && player.getUseItem().is(CinderRegistry.MEDKIT.get())) {
            cir.setReturnValue(true);
        }
    }
}
