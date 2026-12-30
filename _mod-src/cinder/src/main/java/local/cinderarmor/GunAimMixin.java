package local.cinderarmor;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Mobs with this goal aim for the eyes, so every shot would be a headshot and never meet a carrier. They aim for the
 * chest instead, like our own gunners.
 */
@Pseudo
@Mixin(targets = "io.redspace.irons_artifice.entity.ai.RangedGunAttackGoal", remap = false)
public class GunAimMixin {
    @Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getEyePosition()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 cinder$aimForTheChest(LivingEntity target) {
        return target.position().add(0, target.getBbHeight() * .65, 0);
    }
}
