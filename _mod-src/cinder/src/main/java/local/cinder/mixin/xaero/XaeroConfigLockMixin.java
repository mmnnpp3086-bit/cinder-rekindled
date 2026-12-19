package local.cinder.mixin.xaero;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xaero.lib.client.config.ClientConfigManager;
import xaero.lib.common.config.option.ConfigOption;
import xaero.lib.common.config.profile.ConfigProfile;

/**
 * Locks a few Xaero's Minimap / World Map options for every player, whatever their profile or keybinds say:
 * no minimap, no entities (radar, tracked players) on minimap and world map, and Xaero's "hide waypoints when
 * closer than" option off (in-world waypoints are only shown close by instead, see XaeroWorldWaypointIconMixin).
 */
@Mixin(value = ClientConfigManager.class, remap = false)
public class XaeroConfigLockMixin {
    @SuppressWarnings("unchecked")
    @Inject(method = "getEffective(Lxaero/lib/common/config/profile/ConfigProfile;Lxaero/lib/common/config/option/ConfigOption;)Ljava/lang/Object;",
            at = @At("RETURN"), cancellable = true)
    private <T> void cinder$lockOptions(ConfigProfile config, ConfigOption<T> option, CallbackInfoReturnable<T> cir) {
        String id = option.getId();
        if (id == null) return;
        switch (id) {
            // minimap
            case "display_minimap", "display_radar", "tracked_players_on_minimap",
                 // world map
                 "display_minimap_radar", "display_tracked_players" -> cir.setReturnValue((T) Boolean.FALSE);
            // waypoints show up only close by (see XaeroWorldWaypointIconMixin), so no "hide when close" either
            case "waypoint_min_distance_in_world" -> cir.setReturnValue((T) Double.valueOf(0.0));
            default -> {
            }
        }
    }
}
