package local.cinder.mixin.client;

import local.cinder.BellGlowPayload;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Outlines the players a team bell revealed, only on this client (see {@link BellGlowPayload}). */
@Mixin(Entity.class)
public abstract class EntityBellGlowMixin {
    @Inject(method = "isCurrentlyGlowing", at = @At("HEAD"), cancellable = true)
    private void cinder$bellGlow(CallbackInfoReturnable<Boolean> cir) {
        Entity self = (Entity) (Object) this;
        if (self instanceof Player && self.level().isClientSide() && BellGlowPayload.isOutlined(self.getUUID())) {
            cir.setReturnValue(true);
        }
    }
}
