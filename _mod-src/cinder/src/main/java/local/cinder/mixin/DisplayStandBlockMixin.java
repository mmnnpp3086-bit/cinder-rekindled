package local.cinder.mixin;

import local.cinder.DisplayStandTweaks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Display Stand (deads_displays) behaves like a Light block: no model (only the displayed item renders
 * via its block entity renderer), no collision, and only creative players can target it.
 * Runs on client and server so both agree on shapes.
 */
@Pseudo
@Mixin(targets = "xyz.deadstudios.deadsdisplays.display.DisplayStandBlock")
public abstract class DisplayStandBlockMixin extends BaseEntityBlock {
    protected DisplayStandBlockMixin(Properties properties) {
        super(properties);
    }

    @Inject(method = "getShape", at = @At("HEAD"), cancellable = true)
    private void cinder$creativeOnlyShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx,
                                          CallbackInfoReturnable<VoxelShape> cir) {
        if (!DisplayStandTweaks.isCreativeContext(ctx)) {
            cir.setReturnValue(Shapes.empty());
        }
    }

    @Inject(method = "getRenderShape", at = @At("HEAD"), cancellable = true)
    private void cinder$invisible(BlockState state, CallbackInfoReturnable<RenderShape> cir) {
        cir.setReturnValue(RenderShape.INVISIBLE);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return Shapes.empty();
    }
}
