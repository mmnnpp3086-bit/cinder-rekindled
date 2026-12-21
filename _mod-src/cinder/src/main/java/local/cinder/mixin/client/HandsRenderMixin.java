package local.cinder.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import local.cinder.client.GasMaskClient;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While a Gas Mask Filter is being screwed in, our animation replaces the whole first-person hands pass (hides Punchy's hands). */
@Mixin(value = ItemInHandRenderer.class, priority = 500)
public class HandsRenderMixin {
    @Inject(method = "renderHandsWithItems", at = @At("HEAD"), cancellable = true)
    private void cinder$filterAnimation(float partialTick, PoseStack pose, MultiBufferSource.BufferSource buffers,
                                        LocalPlayer player, int light, CallbackInfo ci) {
        if (GasMaskClient.renderInsteadOfHands(pose, buffers, player, light, partialTick)) ci.cancel();
    }
}
