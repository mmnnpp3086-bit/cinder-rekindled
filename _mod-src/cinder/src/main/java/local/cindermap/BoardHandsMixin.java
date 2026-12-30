package local.cindermap;

import com.mojang.blaze3d.vertex.PoseStack;
import local.cinder.MapBoardClient;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The map board, while the hands put away what they hold. */
@Mixin(value = ItemInHandRenderer.class, priority = 610)
public class BoardHandsMixin {
    @Inject(method = "renderHandsWithItems", at = @At("HEAD"))
    private void cinder$board(float partialTick, PoseStack pose, MultiBufferSource.BufferSource buffers, LocalPlayer player, int light, CallbackInfo ci) {
        MapBoardClient.render(pose, buffers, player, light, partialTick);
    }
}
