package local.cinderarms.mixin;

import io.redspace.irons_artifice.client.gui.CrosshairRenderer;
import local.cinderarms.client.ReflexAim;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Beim Zielen durchs Ember Sight ersetzt der Leuchtpunkt das Fadenkreuz. */
@Mixin(CrosshairRenderer.class)
public abstract class ReflexCrosshairMixin {
    @Inject(method = "renderGunCrosshair", at = @At("HEAD"), cancellable = true)
    private static void cinder_arms$hideWhileAiming(GuiGraphics graphics, DeltaTracker deltaTracker, CallbackInfoReturnable<Boolean> cir) {
        if (ReflexAim.hidesCrosshair()) cir.setReturnValue(true);
    }
}
