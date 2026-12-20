package local.cinder.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import local.cinder.BellAlarm;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** Create's desk bell: using the block (by hand or with a Deployer) is the only way to ring it. See {@link BellAlarm}. */
@Pseudo
@Mixin(targets = "com.simibubi.create.content.redstone.deskBell.DeskBellBlock")
public abstract class DeskBellBlockMixin {
    @WrapMethod(method = "useWithoutItem")
    private InteractionResult cinder$ring(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit,
                                          Operation<InteractionResult> original) {
        if (!(level instanceof ServerLevel serverLevel)) return original.call(state, level, pos, player, hit);
        // no sound and no redstone pulse during the cooldown
        if (!BellAlarm.canRing(level, pos, player)) return InteractionResult.SUCCESS;
        InteractionResult result = original.call(state, level, pos, player, hit);
        BellAlarm.onRung(serverLevel, pos, player);
        return result;
    }
}
