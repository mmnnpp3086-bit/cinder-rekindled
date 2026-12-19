package local.cinder.mixin.xaero;

import net.blay09.mods.waystones.api.Waystone;
import net.blay09.mods.waystones.api.WaystoneTypes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xaero.hud.compat.mods.SupportWaystones;
import xaero.hud.minimap.world.container.MinimapWorldRootContainer;

/** Xaero's built-in Waystones support: warp plates get no waypoint. */
@Mixin(value = SupportWaystones.class, remap = false)
public abstract class XaeroWaystoneSupportMixin {
    @Inject(method = "addWaypoint", at = @At("HEAD"), cancellable = true)
    private void cinder$noWarpPlates(Waystone waystone, MinimapWorldRootContainer rootContainer, CallbackInfo ci) {
        if (WaystoneTypes.WARP_PLATE.equals(waystone.getWaystoneType())) {
            ci.cancel();
        }
    }
}
