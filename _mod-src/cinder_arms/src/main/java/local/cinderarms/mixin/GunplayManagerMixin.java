package local.cinderarms.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import io.redspace.irons_artifice.item.GunplayManager;
import io.redspace.irons_artifice.item.ReloadState;
import local.cinderarms.AvtomatBurst;
import local.cinderarms.AvtomatReload;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Avtomat: Dreier-Salve und eine Nachlade-Animation pro Patronenzahl. */
@Mixin(value = GunplayManager.class, remap = false)
public abstract class GunplayManagerMixin {
    /** Die Folgeschüsse fallen in die Feuerpause, die der erste Schuss gestartet hat. */
    @ModifyExpressionValue(method = "tryFire", at = @At(value = "INVOKE",
            target = "Lio/redspace/irons_artifice/item/FireDelayState;isActive(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;)Z"))
    private static boolean cinder_arms$burstIgnoresDelay(boolean active, @Local(argsOnly = true) LivingEntity shooter) {
        return active && !AvtomatBurst.isFollowUp(shooter);
    }

    @WrapOperation(method = "tryFire", at = @At(value = "INVOKE",
            target = "Lio/redspace/irons_artifice/item/GunplayManager;beginFireDelay(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;IF)V"))
    private static void cinder_arms$burst(LivingEntity shooter, ItemStack stack, int ticks, float pitch, Operation<Void> original,
                                          @Local(argsOnly = true) Vec3 direction) {
        if (!AvtomatReload.isAvtomat(stack)) {
            original.call(shooter, stack, ticks, pitch);
            return;
        }
        if (AvtomatBurst.isFollowUp(shooter)) return;
        original.call(shooter, stack, Math.max(ticks, AvtomatBurst.MIN_DELAY), pitch);
        if (!shooter.level().isClientSide()) AvtomatBurst.begin(shooter, stack, direction);
    }

    @ModifyExpressionValue(method = "playReloadAnimation", at = @At(value = "CONSTANT", args = "stringValue=reload"))
    private static String cinder_arms$reloadAnimation(String name, @Local(argsOnly = true) ItemStack stack) {
        ReloadState state = ReloadState.get(stack);
        return state != null && AvtomatReload.isAvtomat(stack) ? AvtomatReload.animation(state.roundsToLoad()) : name;
    }
}
