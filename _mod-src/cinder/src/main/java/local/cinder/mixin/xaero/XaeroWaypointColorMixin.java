package local.cinder.mixin.xaero;

import local.cinder.client.WaystoneIcons;
import net.minecraft.world.item.DyeColor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.waypoint.WaypointColor;

/** Team waystone waypoints (named "Blue", "Red", "Lime", "Orange") always use their team colour, even over a colour set by hand. */
@Mixin(value = Waypoint.class, remap = false)
public abstract class XaeroWaypointColorMixin {
    @Inject(method = "getWaypointColor", at = @At("RETURN"), cancellable = true)
    private void cinder$teamColor(CallbackInfoReturnable<WaypointColor> cir) {
        Waypoint self = (Waypoint) (Object) this;
        if (local.cinder.client.xaero.XaeroBannerWaypoints.ORIGIN.equals(self.getThirdPartyOrigin())) {
            // Banner Stones: colour of the team holding it right now, even over a colour set by hand
            cir.setReturnValue(local.cinder.client.xaero.XaeroBannerWaypoints.color(
                    WaystoneIcons.bannerStoneOwner(self.getX(), self.getY(), self.getZ())));
            return;
        }
        String name = self.getName();
        DyeColor dye = name == null ? null : WaystoneIcons.teamDye(name);
        if (dye == null) {
            // every other waystone waypoint is always black (user request 2026-12-15)
            var origin = self.getThirdPartyOrigin();
            if (origin != null && "waystones".equals(origin.getNamespace())) cir.setReturnValue(WaypointColor.BLACK);
            return;
        }
        if (!WaystoneIcons.isWaystone(self.getX(), self.getY(), self.getZ(), self.getThirdPartyOrigin())) return;
        cir.setReturnValue(WaypointColor.fromDye(dye));
    }
}
