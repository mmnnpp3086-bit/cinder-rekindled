package local.regennodes.mixin;

import local.regennodes.RegenOreBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets players in adventure mode mine regenerating ores (without needing CanBreak tools). */
@Mixin(Player.class)
public abstract class PlayerAdventureMixin {
    @Inject(method = "blockActionRestricted", at = @At("HEAD"), cancellable = true)
    private void regen_nodes$allowRegenOresInAdventure(Level level, BlockPos pos, GameType gameType,
                                                       CallbackInfoReturnable<Boolean> cir) {
        if (gameType == GameType.ADVENTURE && level.getBlockState(pos).getBlock() instanceof RegenOreBlock) {
            cir.setReturnValue(false);
        }
    }
}
