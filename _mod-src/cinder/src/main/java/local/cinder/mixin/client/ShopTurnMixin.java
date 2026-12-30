package local.cinder.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import local.cinder.client.ShopTurnClient;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Spud's Shops: turns the displayed item (always the first item drawn, the second is the price) the way the owner set it. */
@Pseudo
@Mixin(targets = {
        "net.lucab.shops.block.entity.renderer.AngledShopBlockRenderer",
        "net.lucab.shops.block.entity.renderer.CrateShopEntityRenderer",
        "net.lucab.shops.block.entity.renderer.HookShopEntityRenderer",
        "net.lucab.shops.block.entity.renderer.RugShopEntityRenderer",
        "net.lucab.shops.block.entity.renderer.WindowSillShopEntityRenderer"
}, remap = false)
public abstract class ShopTurnMixin {
    @Inject(method = "render", at = @At("HEAD"), remap = false)
    private void cinder$begin(@Coerce BlockEntity shop, float partialTick, PoseStack pose, MultiBufferSource buffers,
                              int light, int overlay, CallbackInfo ci) {
        ShopTurnClient.begin(shop, pose);
    }

    @Inject(method = "render", remap = false, at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/renderer/entity/ItemRenderer;renderStatic(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;IILcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;I)V"))
    private void cinder$turnItem(CallbackInfo ci) {
        ShopTurnClient.turnItem();
    }
}
