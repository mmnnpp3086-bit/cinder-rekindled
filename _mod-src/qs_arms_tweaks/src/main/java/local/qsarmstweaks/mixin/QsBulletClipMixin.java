package local.qsarmstweaks.mixin;

import com.qs.armsaddon.gun.BulletBlockInteractionHelper;
import io.redspace.irons_artifice.entity.Bullet;
import local.qsarmstweaks.ShipCompat;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Q's Arms Addon's bullet clip walks only the main world's blocks, so bullets flew
 * through Create Aeronautics ships (Sable sub-levels). Add the ship hits back.
 */
@Mixin(value = BulletBlockInteractionHelper.class, remap = false)
public abstract class QsBulletClipMixin {
    @Inject(method = "clipBullet", at = @At("RETURN"), cancellable = true)
    private static void qs_arms_tweaks$hitShips(Level level, ClipContext context, Bullet bullet,
                                                CallbackInfoReturnable<BlockHitResult> cir) {
        BlockHitResult ship = ShipCompat.clipShips(level, context, cir.getReturnValue());
        if (ship != null) cir.setReturnValue(ship);
    }
}
