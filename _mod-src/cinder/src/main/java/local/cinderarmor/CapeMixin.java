package local.cinderarmor;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Every player wears the backpack, a cape would stick through it. The method has to run to its end and must not be
 * cancelled: Touch 'n Motion and others push the pose at its beginning and pop it at its end.
 */
@Mixin(CapeLayer.class)
public class CapeMixin {
    @ModifyExpressionValue(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/AbstractClientPlayer;isInvisible()Z"))
    private boolean cinder$backpack(boolean invisible) {
        return true;
    }
}
