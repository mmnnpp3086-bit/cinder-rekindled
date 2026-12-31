package local.cinderarmor;

import com.mojang.blaze3d.vertex.PoseStack;
import local.cinder.ShirtClient;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The sleeve of a shirt on his own arm. */
@Mixin(PlayerRenderer.class)
public abstract class ShirtHandMixin extends LivingEntityRenderer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private ShirtHandMixin(EntityRendererProvider.Context context) {
        super(context, null, 0);
    }

    @Inject(method = "renderHand", at = @At("TAIL"))
    private void cinder$sleeve(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, ModelPart arm, ModelPart sleeve, CallbackInfo ci) {
        ShirtClient.sleeve(arm, arm == getModel().leftArm, pose, buffers, light, player);
    }
}
