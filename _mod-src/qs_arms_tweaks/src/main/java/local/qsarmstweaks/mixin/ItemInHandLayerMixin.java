package local.qsarmstweaks.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import local.qsarmstweaks.TwoHanded;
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

/** Third person: don't draw the off-hand item when it (or the main-hand item) is a two-handed gun. */
@Mixin(ItemInHandLayer.class)
public abstract class ItemInHandLayerMixin {
    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void qs_arms_tweaks$hideOffhand(LivingEntity entity, ItemStack stack, ItemDisplayContext context, HumanoidArm arm,
                                            PoseStack poseStack, MultiBufferSource buffer, int light, CallbackInfo ci) {
        if (arm != entity.getMainArm() && TwoHanded.hideOffhand(entity)) {
            ci.cancel();
        }
    }
}
