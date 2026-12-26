package local.cinder.mixin;

import local.cinder.BlackMarketWaystoneBlock;
import local.cinder.MidWaystoneBlock;
import local.cinder.TeamPortstoneBlock;
import local.cinder.TeamWaystoneBlock;
import net.blay09.mods.waystones.block.entity.ModBlockEntities;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets the Waystones "waystone"/"portstone" block entity types accept Cinder's team waystone/portstone blocks. */
@Mixin(BlockEntityType.class)
public abstract class BlockEntityTypeMixin {
    @Inject(method = "isValid", at = @At("HEAD"), cancellable = true)
    private void cinder$acceptTeamWaystones(BlockState state, CallbackInfoReturnable<Boolean> cir) {
        if ((state.getBlock() instanceof TeamWaystoneBlock || state.getBlock() instanceof MidWaystoneBlock
                || state.getBlock() instanceof BlackMarketWaystoneBlock)
                && (Object) this == ModBlockEntities.waystone.get()) {
            cir.setReturnValue(true);
        } else if (state.getBlock() instanceof TeamPortstoneBlock && (Object) this == ModBlockEntities.portstone.get()) {
            cir.setReturnValue(true);
        }
    }
}
