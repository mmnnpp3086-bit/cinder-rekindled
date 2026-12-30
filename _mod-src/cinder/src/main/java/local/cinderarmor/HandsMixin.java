package local.cinderarmor;

import com.mojang.blaze3d.vertex.PoseStack;
import local.cinder.ArmorClient;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Putting in an armor plate in first person, instead of the hands. */
@Mixin(value = ItemInHandRenderer.class, priority = 500)
public class HandsMixin {
    @Inject(method = "renderHandsWithItems", at = @At("HEAD"), cancellable = true)
    private void cinder$armor(float partialTick, PoseStack pose, MultiBufferSource.BufferSource buffers, LocalPlayer player, int light, CallbackInfo ci) {
        if (ArmorClient.renderInsteadOfHands(pose, buffers, player, light, partialTick)) ci.cancel();
    }
}
