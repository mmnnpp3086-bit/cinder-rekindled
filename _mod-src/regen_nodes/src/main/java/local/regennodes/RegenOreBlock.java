package local.regennodes;

import java.util.function.Supplier;

import net.minecraft.core.BlockPos;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;

/**
 * An ore that is not removed when mined in survival/adventure. Each mine drops the normal loot and
 * counts up {@link #MINED}; after the configured number of mines it turns into its depleted block,
 * which regenerates back into this ore after a cooldown. In creative it is broken like a normal block.
 */
public class RegenOreBlock extends DropExperienceBlock {
    public static final int MAX_MINES = 16;
    public static final IntegerProperty MINED = IntegerProperty.create("mined", 0, MAX_MINES - 1);

    private final Supplier<? extends Block> depleted;

    public RegenOreBlock(IntProvider xpRange, Properties properties, Supplier<? extends Block> depleted) {
        super(xpRange, properties);
        this.depleted = depleted;
        registerDefaultState(stateDefinition.any().setValue(MINED, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(MINED);
    }

    @Override
    public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player,
                                       boolean willHarvest, FluidState fluid) {
        if (player.isCreative()) {
            return super.onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid);
        }
        // Server decides; the client just waits for the block update.
        if (level.isClientSide()) return false;
        // Wrong tool: nothing happens and no charge is used up.
        if (!willHarvest) return false;

        int mined = state.getValue(MINED) + 1;
        BlockState next = mined >= RegenConfig.oreMinesBeforeDepleted()
                ? depleted.get().defaultBlockState()
                : state.setValue(MINED, Math.min(mined, MAX_MINES - 1));
        level.setBlock(pos, next, Block.UPDATE_ALL);
        // true -> the game drops the loot/xp of the original state as if the block was broken
        return true;
    }
}
