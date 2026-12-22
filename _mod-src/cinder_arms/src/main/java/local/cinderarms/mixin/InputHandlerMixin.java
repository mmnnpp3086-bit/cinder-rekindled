package local.cinderarms.mixin;

import io.redspace.irons_artifice.client.InputHandler;
import io.redspace.irons_artifice.gun.ShotProfile;
import local.cinderarms.AvtomatReload;
import local.cinderarms.client.AvtomatRecoil;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Avtomat: nach dem ersten Schuss folgt der Rückstoß der übrigen Salve. */
@Mixin(value = InputHandler.class, remap = false)
public abstract class InputHandlerMixin {
    @Inject(method = "tryFire", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lio/redspace/irons_artifice/client/RecoilManager;applyRecoil(Lio/redspace/irons_artifice/gun/ShotProfile;)V"))
    private static void cinder_arms$burstRecoil(ShotProfile profile, LocalPlayer player, CallbackInfo ci) {
        if (AvtomatReload.isAvtomat(profile.itemStack())) AvtomatRecoil.begin(profile, player);
    }
}
