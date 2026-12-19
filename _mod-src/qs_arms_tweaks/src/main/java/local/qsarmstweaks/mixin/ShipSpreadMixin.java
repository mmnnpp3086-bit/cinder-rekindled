package local.qsarmstweaks.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import io.redspace.irons_artifice.item.GunplayManager;
import local.qsarmstweaks.ShipCompat;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Iron's movement spread uses position minus old position. On a flying ship that is the
 * ship's speed, so guns got the full movement penalty while standing still on deck.
 * Only count movement relative to the ship.
 */
@Mixin(value = GunplayManager.class, remap = false)
public abstract class ShipSpreadMixin {
    @ModifyExpressionValue(method = "getSpreadForEntity", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/phys/Vec3;subtract(DDD)Lnet/minecraft/world/phys/Vec3;"))
    private static Vec3 qs_arms_tweaks$relativeToShip(Vec3 delta, @Local(argsOnly = true) Entity entity) {
        return ShipCompat.relativeMotion(entity, delta);
    }
}
