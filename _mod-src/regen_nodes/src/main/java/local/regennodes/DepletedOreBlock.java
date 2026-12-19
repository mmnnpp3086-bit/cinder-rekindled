package local.regennodes;

import java.util.function.Supplier;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Placeholder (stone/deepslate/netherrack look) left behind by a depleted {@link RegenOreBlock}.
 * Uses a vanilla scheduled tick for the cooldown: no block entity, no per-tick work.
 */
public class DepletedOreBlock extends Block {
    private final Supplier<? extends Block> ore;

    public DepletedOreBlock(Properties properties, Supplier<? extends Block> ore) {
        super(properties);
        this.ore = ore;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (level instanceof ServerLevel server && !server.getBlockTicks().hasScheduledTick(pos, this)) {
            server.scheduleTick(pos, this, RegenConfig.oreCooldownTicks());
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        level.setBlock(pos, ore.get().defaultBlockState(), Block.UPDATE_ALL);
        level.playSound(null, pos, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 0.6f, 0.8f + random.nextFloat() * 0.2f);
    }
}
