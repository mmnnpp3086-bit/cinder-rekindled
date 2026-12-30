package local.cinderhands;

import com.mojang.blaze3d.vertex.PoseStack;
import local.cinder.Ai2Client;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** AI-2 animation instead of both hands. Early, so that it also replaces the hands Punchy draws. */
@Mixin(value = ItemInHandRenderer.class, priority = 500)
public class HandsMixin {
    @Inject(method = "renderHandsWithItems", at = @At("HEAD"), cancellable = true)
    private void cinder$ai2(float partialTick, PoseStack pose, MultiBufferSource.BufferSource buffers, LocalPlayer player, int light, CallbackInfo ci) {
        if (Ai2Client.renderInsteadOfHands(pose, buffers, player, light, partialTick)) ci.cancel();
    }
}
