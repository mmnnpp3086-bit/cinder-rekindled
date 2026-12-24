package local.cinderarms.mixin;

import io.redspace.irons_artifice.client.gun.GunGeoModel;
import io.redspace.irons_artifice.item.GunItem;
import local.cinderarms.client.ReflexAim;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import software.bernie.geckolib.animation.AnimationState;

/** Beim Zielen durchs Ember Sight schlägt die Waffe weniger aus. */
@Mixin(GunGeoModel.class)
public abstract class ReflexKickMixin {
    @Inject(method = "setCustomAnimations(Lio/redspace/irons_artifice/item/GunItem;JLsoftware/bernie/geckolib/animation/AnimationState;)V", at = @At("TAIL"))
    private void cinder_arms$steady(GunItem gun, long instanceId, AnimationState<GunItem> state, CallbackInfo ci) {
        ReflexAim.steady((GunGeoModel) (Object) this, state);
    }
}
