package local.cinderarms.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import io.redspace.irons_artifice.item.FireDelayState;
import io.redspace.irons_artifice.item.GunplayManager;
import io.redspace.irons_artifice.item.MagazineContents;
import io.redspace.irons_artifice.item.ReloadState;
import io.redspace.irons_artifice.network.packets.ClientboundGunAnimationPacket;
import local.cinderarms.AvtomatBurst;
import local.cinderarms.AvtomatReload;
import local.cinderarms.FalliFire;
import local.cinderarms.GallupItem;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Avtomat: Dreier-Salve und eine Nachlade-Animation pro Patronenzahl. Gallup: Hebel-Pause und drei Schuss-Animationen. Falli: 350 Schuss pro Minute mit Pause nach jedem fünften. */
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
                                          @Local(argsOnly = true) Vec3 direction, @Local MagazineContents magazine, @Local(name = "ammoToConsume") int used) {
        if (GallupItem.isGallup(stack)) {
            // pitch = (Feuerrate + 2) / 3
            original.call(shooter, stack, GallupItem.fireDelay(shooter, stack, magazine.count(), used, ticks, pitch * 3 - 2), pitch);
            return;
        }
        if (FalliFire.isFalli(stack)) {
            original.call(shooter, stack, FalliFire.fireDelay(shooter, stack, magazine.count(), used, pitch * 3 - 2), pitch);
            return;
        }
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

    /** Rechter Lauf, linker Lauf oder linker Lauf mit Hebel; der Hebel läuft so schnell wie die Feuerpause. */
    @WrapOperation(method = "playFireAnimation", at = @At(value = "NEW",
            target = "(IJLnet/minecraft/world/InteractionHand;Ljava/lang/String;DD)Lio/redspace/irons_artifice/network/packets/ClientboundGunAnimationPacket;"))
    private static ClientboundGunAnimationPacket cinder_arms$gallupFire(int entity, long gun, InteractionHand hand, String name, double speed, double offset,
                                                                        Operation<ClientboundGunAnimationPacket> original,
                                                                        @Local(argsOnly = true) LivingEntity shooter, @Local(argsOnly = true) ItemStack stack) {
        if (GallupItem.isGallup(stack)) {
            name = GallupItem.fireAnimation(shooter, stack);
            FireDelayState delay = FireDelayState.get(shooter);
            if (GallupItem.isLevering(delay)) speed = (double) GallupItem.LEVER_TICKS / delay.duration();
        }
        return original.call(entity, gun, hand, name, speed, offset);
    }
}
