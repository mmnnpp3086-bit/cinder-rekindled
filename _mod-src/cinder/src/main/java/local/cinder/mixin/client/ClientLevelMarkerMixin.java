package local.cinder.mixin.client;

import local.cinder.DisplayStandTweaks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Holding a Display Stand in creative shows marker particles on placed stands, like Barrier/Light. */
@Mixin(ClientLevel.class)
public abstract class ClientLevelMarkerMixin {
    @Inject(method = "getMarkerParticleTarget", at = @At("RETURN"), cancellable = true)
    private void cinder$displayStandMarker(CallbackInfoReturnable<Block> cir) {
        if (cir.getReturnValue() != null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gameMode == null || mc.gameMode.getPlayerMode() != GameType.CREATIVE) return;
        if (mc.player.getMainHandItem().getItem() instanceof BlockItem blockItem
                && DisplayStandTweaks.isDisplayStand(blockItem.getBlock())) {
            cir.setReturnValue(blockItem.getBlock());
        }
    }
}
