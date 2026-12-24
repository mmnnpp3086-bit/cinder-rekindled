package local.cinderarms.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.qs.armsaddon.gun.OffhandGunManager;
import io.redspace.irons_artifice.gun.ShotProfile;
import io.redspace.irons_artifice.item.GunItem;
import local.cinderarms.client.ReloadAbort;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Zweite Pistole in der Nebenhand (Q's Arms): auch dort bricht der Abzug das Nachladen ab, siehe StagedReload. */
@Pseudo
@Mixin(targets = "com.qs.armsaddon.client.OffhandGunClientHandler", remap = false)
public abstract class OffhandFireMixin {
    @Shadow
    private static boolean fireHeldLastTick;

    /** Q's lässt nachladende Waffen gar nicht erst schießen. Nur ein neuer Druck zählt, nicht der noch gehaltene. */
    @WrapOperation(method = "handleOffhandFireInput", at = @At(value = "INVOKE",
            target = "Lcom/qs/armsaddon/gun/OffhandGunManager;isEligibleOffhandPistol(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;)Z"))
    private static boolean cinder_arms$triggerWhileReloading(LivingEntity shooter, ItemStack stack, Operation<Boolean> original) {
        if (original.call(shooter, stack)) return true;
        return !fireHeldLastTick && shooter instanceof LocalPlayer player && OffhandGunManager.isOffhandPistol(shooter, stack)
                && ReloadAbort.possible(player, InteractionHand.OFF_HAND);
    }

    /** Gerade abgebrochen: auch kein Klicken wie bei leerem Magazin. */
    @Inject(method = "tryFireOffhand", at = @At("HEAD"), cancellable = true)
    private static void cinder_arms$lockAfterAbort(ShotProfile profile, LocalPlayer player, CallbackInfo ci) {
        if (ReloadAbort.blocksFire(player, InteractionHand.OFF_HAND)) ci.cancel();
    }

    @Inject(method = "tryFireOffhand", cancellable = true, at = @At(value = "INVOKE",
            target = "Lcom/qs/armsaddon/gun/OffhandGunManager;tryFireOffhand(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/phys/Vec3;)Lio/redspace/irons_artifice/item/FireOutcome;"))
    private static void cinder_arms$abortReload(ShotProfile profile, LocalPlayer player, CallbackInfo ci) {
        if (GunItem.isReloading(player.getOffhandItem())) {
            ReloadAbort.abort(player, InteractionHand.OFF_HAND);
            ci.cancel();
        }
    }
}
