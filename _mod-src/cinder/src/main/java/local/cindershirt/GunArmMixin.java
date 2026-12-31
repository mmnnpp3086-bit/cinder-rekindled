package local.cindershirt;

import com.mojang.blaze3d.vertex.PoseStack;
import io.redspace.irons_artifice.client.gun.FirstPersonArmsModel;
import io.redspace.irons_artifice.client.gun.GunInHandRenderer;
import local.cinder.ShirtClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The sleeves of a shirt on the arms that hold a gun; Iron's Artifice draws its own ones in first person. */
@Mixin(GunInHandRenderer.class)
public class GunArmMixin {
    @Inject(method = "renderFirstPersonHand", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"))
    private void cinder$sleeve(MultiBufferSource buffers, RenderType skin, ModelPart arm, PoseStack pose, int light, CallbackInfo ci) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) ShirtClient.sleeve(arm, arm == FirstPersonArmsModel.forSkin(player.getSkin().model()).leftArm, pose, buffers, light, player);
    }
}
