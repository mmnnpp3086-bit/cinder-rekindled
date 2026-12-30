package local.cinderbackpack;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import local.cinder.BackpackClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Spatial GUI: the inventory comes out of the backpack and goes back into it. */
@Pseudo
@Mixin(targets = "org.tastytrash.spatialGUI.util.RenderUtil", remap = false)
public class SpatialScreenMixin {
    @Inject(method = "applyScreenTransform", at = @At("TAIL"), remap = false)
    private static void cinder$backpack(CallbackInfo ci, @Local(argsOnly = true) PoseStack matrices, @Local(argsOnly = true) boolean firstPerson) {
        if (firstPerson) BackpackClient.screen(matrices);
    }
}
