package local.artificesprintpose.mixin;

import local.artificesprintpose.JumpPenalty;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Applies the jump penalty multiplier to the local player's jump power. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityJumpMixin {
    @Inject(method = "getJumpPower()F", at = @At("RETURN"), cancellable = true)
    private void artifice_sprint_pose$applyJumpPenalty(CallbackInfoReturnable<Float> cir) {
        if (!((Object) this instanceof LocalPlayer)) return;
        float m = JumpPenalty.multiplier();
        if (m < 1f) cir.setReturnValue(cir.getReturnValueF() * m);
    }
}
