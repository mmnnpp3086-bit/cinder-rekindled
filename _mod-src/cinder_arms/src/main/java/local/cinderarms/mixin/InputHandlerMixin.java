package local.cinderarms.mixin;

import io.redspace.irons_artifice.client.InputHandler;
import io.redspace.irons_artifice.gun.ShotProfile;
import local.cinderarms.AvtomatReload;
import local.cinderarms.client.AvtomatRecoil;
import local.cinderarms.client.ReloadAbort;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = InputHandler.class, remap = false)
public abstract class InputHandlerMixin {
    @Shadow
    private static boolean attackHeldLastTick;

    @Unique
    private static boolean cinder_arms$heldBefore;

    /** Iron's überschreibt attackHeldLastTick, bevor geschossen wird. */
    @Inject(method = "handleFireInput", at = @At("HEAD"))
    private static void cinder_arms$rememberTrigger(Minecraft minecraft, LocalPlayer player, CallbackInfo ci) {
        cinder_arms$heldBefore = attackHeldLastTick;
    }

    /**
     * Abzug beim Nachladen: mit geladenen Patronen abbrechen (StagedReload), schießen erst mit dem nächsten Druck nach der
     * Sperre (ReloadAbort). Nur ein neuer Druck zählt, sonst würde eine automatische Waffe mit gehaltenem Abzug nach jeder Patrone abbrechen.
     */
    @Inject(method = "tryFire", cancellable = true, at = @At(value = "INVOKE",
            target = "Lio/redspace/irons_artifice/item/GunplayManager;tryFire(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/phys/Vec3;)Lio/redspace/irons_artifice/item/FireOutcome;"))
    private static void cinder_arms$abortReload(ShotProfile profile, LocalPlayer player, CallbackInfo ci) {
        if (ReloadAbort.blocksFire(player, InteractionHand.MAIN_HAND)) {
            ci.cancel();
        } else if (!cinder_arms$heldBefore && !player.isSpectator() && ReloadAbort.possible(player, InteractionHand.MAIN_HAND)) {
            ReloadAbort.abort(player, InteractionHand.MAIN_HAND);
            ci.cancel();
        }
    }

    /** Avtomat: nach dem ersten Schuss folgt der Rückstoß der übrigen Salve. */
    @Inject(method = "tryFire", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lio/redspace/irons_artifice/client/RecoilManager;applyRecoil(Lio/redspace/irons_artifice/gun/ShotProfile;)V"))
    private static void cinder_arms$burstRecoil(ShotProfile profile, LocalPlayer player, CallbackInfo ci) {
        if (AvtomatReload.isAvtomat(profile.itemStack())) AvtomatRecoil.begin(profile, player);
    }
}
