package local.cinderarms.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import local.cinderarms.client.ReflexAim;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Weniger View-Bobbing (Welt und Waffe gleich stark), solange durchs Ember Sight gezielt wird. */
@Mixin(GameRenderer.class)
public abstract class ReflexBobMixin {
    @ModifyExpressionValue(method = "bobView", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;lerp(FFF)F"))
    private float cinder_arms$steadyAim(float bob) {
        return bob * ReflexAim.bobScale();
    }
}
