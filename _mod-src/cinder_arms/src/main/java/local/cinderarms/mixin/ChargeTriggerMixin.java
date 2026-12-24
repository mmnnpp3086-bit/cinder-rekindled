package local.cinderarms.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.redspace.irons_artifice.client.InputHandler;
import io.redspace.irons_artifice.gun.ShotProfile;
import local.cinderarms.client.ChargeTrigger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gerät 06: Drücken lädt auf statt zu schießen, siehe ChargeTrigger. */
@Mixin(value = InputHandler.class, remap = false)
public abstract class ChargeTriggerMixin {
    @Shadow
    private static boolean attackHeldLastTick;

    @WrapOperation(method = "handleFireInput", at = @At(value = "INVOKE",
            target = "Lio/redspace/irons_artifice/client/InputHandler;tryFire(Lio/redspace/irons_artifice/gun/ShotProfile;Lnet/minecraft/client/player/LocalPlayer;)V"))
    private static void cinder_arms$charge(ShotProfile profile, LocalPlayer player, Operation<Void> original) {
        if (!ChargeTrigger.press(profile, player)) original.call(profile, player);
    }

    /** Hier steht in attackHeldLastTick der aktuelle Stand, auch mit den getauschten Tasten von Q's Arms. */
    @Inject(method = "handleFireInput", at = @At("RETURN"))
    private static void cinder_arms$chargeTick(Minecraft minecraft, LocalPlayer player, CallbackInfo ci) {
        ChargeTrigger.tick(minecraft, player, attackHeldLastTick);
    }
}
