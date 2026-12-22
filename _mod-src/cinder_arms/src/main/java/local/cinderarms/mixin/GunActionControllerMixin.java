package local.cinderarms.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.redspace.irons_artifice.item.GunItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import software.bernie.geckolib.animation.AnimationController;

/**
 * Nachladen, während die Feuer-Animation noch läuft: Iron's prüft den Sprung zu den fehlenden Patronen zuerst mit der
 * Zeit der alten Animation. Liegt die schon hinter loopStart (Vetterli: 0,8 s von 1,4 s), gilt der Sprung als erledigt
 * und die Nachlade-Animation zeigt das volle Magazin. Die alte Animation wird deshalb vorher beendet.
 * Außerdem gelten die Nachlade-Animationen des Avtomat ("reload_n") überall als "reload", wo Iron's danach fragt.
 */
@Mixin(value = GunItem.OffsetableAnimationController.class, remap = false)
public abstract class GunActionControllerMixin {
    @Unique
    private String cinder_arms$lastTriggered = "";

    @Inject(method = "tryTriggerAnimation", at = @At("HEAD"))
    private void cinder_arms$endPreviousAnimation(String animName, CallbackInfoReturnable<Boolean> cir) {
        cinder_arms$lastTriggered = animName;
        if (animName.equals("reload") || animName.startsWith("reload_")) {
            ((AnimationController<?>) (Object) this).stop();
        }
    }

    @ModifyReturnValue(method = "isTriggeredAnimation", at = @At("RETURN"))
    private boolean cinder_arms$numberedReload(boolean triggered, String animName) {
        return triggered || "reload".equals(animName) && cinder_arms$lastTriggered.startsWith("reload_")
                && ((GunItem.OffsetableAnimationController<?>) (Object) this).isTriggeredAnimation(cinder_arms$lastTriggered);
    }
}
