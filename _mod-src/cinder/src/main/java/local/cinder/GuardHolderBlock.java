package local.cinder;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Team candle holder: every candle stands for one Armored Villager guarding this spot (see
 * {@link GuardHolderBlockEntity}). A candle burns while its guard is alive.
 */
public class GuardHolderBlock extends CandleHolderBlock implements EntityBlock {
    private final CinderTeam team;

    public GuardHolderBlock(CinderTeam team, Properties properties) {
        super(properties);
        this.team = team;
    }

    public CinderTeam team() {
        return team;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new GuardHolderBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != CinderRegistry.GUARD_HOLDER_BE.get()) return null;
        return (l, pos, s, be) -> ((GuardHolderBlockEntity) be).serverTick((ServerLevel) l, pos, s);
    }

    /** A Contract Scroll adds a guard just like another holder does. */
    @Override
    protected boolean isSameHolder(BlockPlaceContext context) {
        return super.isSameHolder(context)
                || context.getItemInHand().is(CinderRegistry.CONTRACT_SCROLL.get()) && CinderTeam.of(context.getPlayer()) == team;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof GuardHolderBlockEntity be) {
            be.addSlot(server, state, stack.getOrDefault(CinderRegistry.GUARD_READY_AT.get(), 0L));
        }
    }

    @Override
    protected boolean light(BlockState state, Level level, BlockPos pos, Player player) {
        return level.getBlockEntity(pos) instanceof GuardHolderBlockEntity be && be.callBack((ServerLevel) level, player);
    }

    @Override
    protected List<ItemStack> holderItems(BlockState state, @Nullable BlockEntity be) {
        List<ItemStack> drops = new ArrayList<>();
        long now = be != null && be.getLevel() != null ? be.getLevel().getGameTime() : Long.MAX_VALUE;
        int fresh = state.getValue(CANDLES);
        if (be instanceof GuardHolderBlockEntity holder) {
            // a holder whose guard fell recently keeps its cooldown, so breaking and placing it again is no shortcut
            for (long readyAt : holder.cooldowns(now)) {
                if (fresh == 0) break;
                ItemStack stack = new ItemStack(this);
                stack.set(CinderRegistry.GUARD_READY_AT.get(), readyAt);
                drops.add(stack);
                fresh--;
            }
        }
        if (fresh > 0) drops.add(new ItemStack(this, fresh));
        return drops;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (level instanceof ServerLevel server && !newState.is(this)) {
            if (level.getBlockEntity(pos) instanceof GuardHolderBlockEntity be) be.dismissGuards(server);
            GuardHolders.Data.get(server).remove(pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
