package local.cinder.mixin.client;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Spudacious Shops draws the currency (payment) item right next to / across the price number
 * (on the angled shop the item and the text even lie in differently tilted planes), so the item
 * covers the number. This pulls every shop text towards the camera: the text matrix is scaled
 * about the camera (block entity poses are camera-relative), so on screen the text keeps exactly
 * its size and position, it is only drawn in front of the item.
 */
@Pseudo
@Mixin(targets = {
        "net.lucab.shops.block.entity.renderer.AngledShopBlockRenderer",
        "net.lucab.shops.block.entity.renderer.CrateShopEntityRenderer",
        "net.lucab.shops.block.entity.renderer.HookShopEntityRenderer",
        "net.lucab.shops.block.entity.renderer.RugShopEntityRenderer",
        "net.lucab.shops.block.entity.renderer.ShelfShopEntityRenderer",
        "net.lucab.shops.block.entity.renderer.WindowSillShopEntityRenderer"
}, remap = false)
public abstract class ShopPaymentItemDepthMixin {
    /** How far (in blocks) the text is pulled towards the camera; more than the item can stick out. */
    @Unique
    private static final float CINDER_PULL = 0.15F;

    @ModifyArg(method = {"render", "renderShelf"}, remap = false, index = 5, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Font;drawInBatch(Ljava/lang/String;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;II)I"))
    private Matrix4f cinder$pullTextForward(Matrix4f pose) {
        Vector3f pos = pose.getTranslation(new Vector3f());
        float dist = pos.length();
        if (dist < 0.05F) {
            return pose;
        }
        float pull = Math.min(CINDER_PULL, dist * 0.5F);
        return new Matrix4f(pose).scaleLocal((dist - pull) / dist);
    }
}
