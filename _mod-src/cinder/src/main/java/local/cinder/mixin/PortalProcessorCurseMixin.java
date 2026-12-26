package local.cinder.mixin;

import local.cinder.TeleportationCurse;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PortalProcessor;
import net.minecraft.world.level.portal.DimensionTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** No destination means the portal does nothing, and the usual portal cooldown keeps it from trying again every tick. */
@Mixin(PortalProcessor.class)
public abstract class PortalProcessorCurseMixin {
    @Inject(method = "getPortalDestination", at = @At("HEAD"), cancellable = true)
    private void cinder$noCursedItems(ServerLevel level, Entity entity, CallbackInfoReturnable<DimensionTransition> cir) {
        if (TeleportationCurse.blocksPortal(entity)) cir.setReturnValue(null);
    }
}
