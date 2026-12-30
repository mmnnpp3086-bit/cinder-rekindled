package local.cinderbackpack;

import com.mojang.blaze3d.vertex.PoseStack;
import local.cinder.BackpackClient;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The backpack in front of the player, besides the other hand. */
@Mixin(value = ItemInHandRenderer.class, priority = 600)
public class BackpackHandsMixin {
    @Inject(method = "renderHandsWithItems", at = @At("HEAD"))
    private void cinder$backpack(float partialTick, PoseStack pose, MultiBufferSource.BufferSource buffers, LocalPlayer player, int light, CallbackInfo ci) {
        BackpackClient.render(pose, buffers, player, light, partialTick);
    }
}
