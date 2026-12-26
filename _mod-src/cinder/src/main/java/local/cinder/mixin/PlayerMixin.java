package local.cinder.mixin;

import local.cinder.BannerStoneBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Adventure-mode players may break banners that stand on a Banner Stone and candle holders of guards, in every zone (runs on client and server). */
@Mixin(Player.class)
public abstract class PlayerMixin {
    @Inject(method = "blockActionRestricted", at = @At("HEAD"), cancellable = true)
    private void cinder$allowBannerBreaking(Level level, BlockPos pos, GameType gameMode, CallbackInfoReturnable<Boolean> cir) {
        if (gameMode == GameType.ADVENTURE
                && (BannerStoneBlock.isOnBannerStone(level, pos)
                || level.getBlockState(pos).getBlock() instanceof local.cinder.GuardHolderBlock)) {
            cir.setReturnValue(false);
        }
    }
}
