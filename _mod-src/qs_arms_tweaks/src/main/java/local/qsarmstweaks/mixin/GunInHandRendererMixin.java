package local.qsarmstweaks.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import io.redspace.irons_artifice.client.gun.GunInHandRenderer;
import local.qsarmstweaks.TwoHanded;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import software.bernie.geckolib.cache.object.GeoBone;

/**
 * First person: Q's Arms hides the musket's supporting left arm whenever the off hand holds something.
 * Since that off-hand item is now hidden next to a two-hander, render the supporting arm again by
 * presenting an empty off hand while the arm bone is drawn.
 */
@Mixin(value = GunInHandRenderer.class, remap = false)
public abstract class GunInHandRendererMixin {
    @WrapOperation(
            method = "renderRecursively",
            at = @At(value = "INVOKE", target = "Lio/redspace/irons_artifice/client/gun/GunInHandRenderer;handleFirstPersonHandRendering(Lcom/mojang/blaze3d/vertex/PoseStack;Lsoftware/bernie/geckolib/cache/object/GeoBone;Lnet/minecraft/client/renderer/MultiBufferSource;FI)V")
    )
    private void qs_arms_tweaks$showSupportArm(GunInHandRenderer instance, PoseStack poseStack, GeoBone bone,
                                               MultiBufferSource bufferSource, float partialTick, int packedLight,
                                               Operation<Void> original) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && "left_arm".equals(bone.getName())) {
            ItemStack main = player.getMainHandItem();
            ItemStack off = player.getOffhandItem();
            if (!off.isEmpty() && instance.getCurrentItemStack() == main && TwoHanded.isTwoHanded(main)) {
                int slot = 0;
                player.getInventory().offhand.set(slot, ItemStack.EMPTY);
                try {
                    original.call(instance, poseStack, bone, bufferSource, partialTick, packedLight);
                } finally {
                    player.getInventory().offhand.set(slot, off);
                }
                return;
            }
        }
        original.call(instance, poseStack, bone, bufferSource, partialTick, packedLight);
    }
}
