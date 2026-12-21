package local.cinder.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import local.cinder.SuccessionPayload;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Ecological Succession's hidden hunger: give the food bar the Hunger effect's green sprites while it drains. */
@Mixin(Gui.class)
public class HungerBarMixin {
    @ModifyExpressionValue(method = "renderFood", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;hasEffect(Lnet/minecraft/core/Holder;)Z"))
    private boolean cinder$successionHunger(boolean hasHunger) {
        return hasHunger || SuccessionPayload.clientEffect;
    }
}
