package local.cinder.mixin.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import local.cinder.client.VeilHandFix;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderTarget.class)
public class RenderTargetMixin {
    @Inject(method = "createBuffers", at = @At("TAIL"))
    private void cinder$mainTargetRecreated(int width, int height, boolean clearError, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && (Object) this == mc.getMainRenderTarget()) VeilHandFix.onMainTargetRecreated();
    }
}
