package local.cinderhands;

import com.mojang.blaze3d.vertex.PoseStack;
import local.cinder.Ai2Client;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The AI-2 animation draws the box itself. */
@Mixin(ItemInHandLayer.class)
public class HeldItemMixin {
    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void cinder$ai2(LivingEntity entity, ItemStack stack, ItemDisplayContext context, HumanoidArm arm, PoseStack pose,
                            MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (Ai2Client.hidesHeldItem(entity, arm)) ci.cancel();
    }
}
