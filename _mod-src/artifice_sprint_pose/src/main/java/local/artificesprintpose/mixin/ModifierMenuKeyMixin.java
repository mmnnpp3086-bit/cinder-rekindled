package local.artificesprintpose.mixin;

import local.artificesprintpose.WeaponLower;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Iron's opens the modifier (attachment) menu on every click of its key. With the lower key feature on,
 * the click is handed to WeaponLower instead (tap = lower/raise, hold = open the menu).
 */
@Pseudo
@Mixin(targets = "io.redspace.irons_artifice.client.InputHandler")
public abstract class ModifierMenuKeyMixin {
    @Inject(method = "tryOpenModifierMenu", at = @At("HEAD"), cancellable = true)
    private static void artifice_sprint_pose$lowerKey(LocalPlayer player, CallbackInfoReturnable<Boolean> cir) {
        if (WeaponLower.enabled()) {
            WeaponLower.onKeyClick();
            cir.setReturnValue(false);
        }
    }
}
