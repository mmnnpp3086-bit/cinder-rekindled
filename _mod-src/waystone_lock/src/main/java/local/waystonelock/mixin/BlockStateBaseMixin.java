package local.waystonelock.mixin;

import local.waystonelock.WaystoneLock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Reports a hardness of -1 (like bedrock) for locked blocks, so survival players,
 * Create drills/deployers and similar machines treat them as unbreakable.
 * Creative mode ignores hardness and can still break them.
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseMixin {
    @Inject(method = "getDestroySpeed", at = @At("HEAD"), cancellable = true)
    private void waystoneLock$unbreakable(BlockGetter level, BlockPos pos, CallbackInfoReturnable<Float> cir) {
        if (WaystoneLock.isLocked((BlockState) (Object) this)) {
            cir.setReturnValue(-1.0F);
        }
    }
}
