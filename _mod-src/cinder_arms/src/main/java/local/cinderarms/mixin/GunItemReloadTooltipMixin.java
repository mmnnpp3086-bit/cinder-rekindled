package local.cinderarms.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.redspace.irons_artifice.item.GunItem;
import local.cinderarms.CinderArms;
import local.cinderarms.MosinReload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Tooltip der Mosin-Nagant: Zeit mit Ladestreifen statt der ganzen Zeitleiste (Ladestreifen + einzelne Patronen). */
@Mixin(GunItem.class)
public abstract class GunItemReloadTooltipMixin {
    @ModifyExpressionValue(method = "appendHoverText", at = @At(value = "INVOKE",
            target = "Lio/redspace/irons_artifice/gun/GunProfile;reloadTimeTicks()I"))
    private int cinder_arms$clipReloadTime(int ticks) {
        return (Object) this == CinderArms.MOSIN_NAGANT.get() ? MosinReload.CLIP_TICKS : ticks;
    }
}
