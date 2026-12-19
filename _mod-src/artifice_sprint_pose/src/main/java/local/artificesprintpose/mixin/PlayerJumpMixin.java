package local.artificesprintpose.mixin;

import local.artificesprintpose.JumpPenalty;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Counts consecutive jumps of the local player. */
@Mixin(Player.class)
public abstract class PlayerJumpMixin {
    @Inject(method = "jumpFromGround", at = @At("HEAD"))
    private void artifice_sprint_pose$beginJump(CallbackInfo ci) {
        if ((Object) this instanceof LocalPlayer local) JumpPenalty.beginJump(local);
    }

    @Inject(method = "jumpFromGround", at = @At("TAIL"))
    private void artifice_sprint_pose$endJump(CallbackInfo ci) {
        if ((Object) this instanceof LocalPlayer local) JumpPenalty.endJump(local);
    }
}
