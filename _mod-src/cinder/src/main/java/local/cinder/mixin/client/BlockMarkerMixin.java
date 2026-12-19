package local.cinder.mixin.client;

import local.cinder.DisplayStandTweaks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.BlockMarker;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Marker particle of a Display Stand uses a dedicated 2D icon instead of the model's particle texture. */
@Mixin(BlockMarker.class)
public abstract class BlockMarkerMixin extends TextureSheetParticle {
    protected BlockMarkerMixin(ClientLevel level, double x, double y, double z) {
        super(level, x, y, z);
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void cinder$displayStandSprite(ClientLevel level, double x, double y, double z, BlockState state, CallbackInfo ci) {
        if (DisplayStandTweaks.isDisplayStand(state.getBlock())) {
            this.setSprite(Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(DisplayStandTweaks.MARKER_SPRITE));
        }
    }
}
