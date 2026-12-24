package local.cinderarms.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.redspace.irons_artifice.client.gun.GunInHandRenderer;
import local.cinderarms.client.VentAir;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import software.bernie.geckolib.cache.object.GeoBone;

/** Gerät 06: Luft und Glimmen an den Lüftungsschlitzen beim Aufladen. */
@Mixin(value = GunInHandRenderer.class, remap = false)
public abstract class VentAirMixin {
    @Inject(method = "handleAttachmentRendering", at = @At("HEAD"))
    private void cinder_arms$ventAir(PoseStack pose, GeoBone bone, MultiBufferSource buffers, float partialTick, int light, CallbackInfo ci) {
        VentAir.render(((GunInHandRenderer) (Object) this).getCurrentItemStack(), bone, pose, buffers, light);
    }
}
