package local.qsarmstweaks.mixin;

import local.qsarmstweaks.TwoHanded;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A hidden off-hand item must not pose the arm either. */
@Mixin(PlayerRenderer.class)
public abstract class PlayerRendererMixin {
    @Inject(method = "getArmPose", at = @At("HEAD"), cancellable = true)
    private static void qs_arms_tweaks$emptyOffhandPose(AbstractClientPlayer player, InteractionHand hand,
                                                       CallbackInfoReturnable<HumanoidModel.ArmPose> cir) {
        if (hand == InteractionHand.OFF_HAND && TwoHanded.hideOffhand(player)) {
            cir.setReturnValue(HumanoidModel.ArmPose.EMPTY);
        }
    }
}
