package local.cinderarms.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import io.redspace.irons_artifice.data.FireCycleCueStack;
import io.redspace.irons_artifice.item.FireDelayState;
import io.redspace.irons_artifice.item.GunItem;
import local.cinderarms.GallupItem;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Gallup: die Hebel-Geräusche nur, wenn auch gehebelt wird, nicht zwischen den beiden Läufen und nicht mehr beim Nachladen. */
@Mixin(value = FireDelayState.class, remap = false)
public abstract class FireDelayStateMixin {
    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE",
            target = "Lio/redspace/irons_artifice/gun/GunProfile;fireCycleCues()Lio/redspace/irons_artifice/data/FireCycleCueStack;"))
    private static FireCycleCueStack cinder_arms$leverSounds(FireCycleCueStack cues, @Local(argsOnly = true) LivingEntity living,
                                                             @Local(argsOnly = true) GunItem gun) {
        if (!(gun instanceof GallupItem)) return cues;
        return GallupItem.isLevering(FireDelayState.get(living)) && !GunItem.isReloading(living.getMainHandItem()) ? cues : FireCycleCueStack.EMPTY;
    }
}
