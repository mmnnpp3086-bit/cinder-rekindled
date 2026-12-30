package local.cinderarms.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import io.redspace.irons_artifice.data.ShotComponents;
import io.redspace.irons_artifice.gun.ShotProfile;
import io.redspace.irons_artifice.item.GunItem;
import local.cinderarms.BerthierReload;
import local.cinderarms.CinderArms;
import local.cinderarms.DolchReload;
import local.cinderarms.MosinReload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Tooltip von Mosin-Nagant und Berthier: Zeit mit Ladestreifen statt der ganzen Zeitleiste (Ladestreifen + einzelne Patronen). */
@Mixin(GunItem.class)
public abstract class GunItemReloadTooltipMixin {
    @ModifyExpressionValue(method = "appendHoverText", at = @At(value = "INVOKE",
            target = "Lio/redspace/irons_artifice/gun/GunProfile;reloadTimeTicks()I"))
    private int cinder_arms$clipReloadTime(int ticks) {
        if ((Object) this == CinderArms.DOLCH_96.get()) return DolchReload.CLIP_TICKS;
        if ((Object) this == CinderArms.BERTHIER.get()) return BerthierReload.CLIP_TICKS;
        return (Object) this == CinderArms.MOSIN_NAGANT.get() ? MosinReload.CLIP_TICKS : ticks;
    }

    /** Falli: Schüsse pro Sekunde mit der genauen Feuerpause statt der auf ganze Ticks gerundeten (sonst 6,67 statt 5,83). */
    @ModifyExpressionValue(method = "appendHoverText", at = @At(value = "CONSTANT", args = "doubleValue=20.0"))
    private double cinder_arms$exactFireRate(double twenty, @Local ShotProfile profile) {
        if ((Object) this != CinderArms.FALLI.get()) return twenty;
        return twenty * profile.fireDelayTicks() * profile.value(ShotComponents.FIRE_RATE) / profile.value(ShotComponents.FIRE_DELAY);
    }
}
