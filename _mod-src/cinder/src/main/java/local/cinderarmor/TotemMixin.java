package local.cinderarmor;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import local.cinder.Attachments;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Without a totem in his hands the one on his belt or rig is next. */
@Mixin(LivingEntity.class)
abstract class TotemMixin {
    @ModifyReturnValue(method = "checkTotemDeathProtection", at = @At("RETURN"))
    private boolean cinder$attachedTotem(boolean saved, DamageSource source) {
        return saved || Attachments.useTotem((LivingEntity) (Object) this, source);
    }
}
