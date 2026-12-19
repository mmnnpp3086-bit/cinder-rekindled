package local.cinder;

import com.mojang.serialization.MapCodec;
import net.blay09.mods.waystones.api.MutableWaystone;
import net.blay09.mods.waystones.api.Waystone;
import net.blay09.mods.waystones.block.WaystoneBlock;
import net.blay09.mods.waystones.block.entity.WaystoneBlockEntityBase;
import net.blay09.mods.waystones.core.WaystoneManagerImpl;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * A regular Waystones waystone that belongs to one team. All waystone behaviour (menu, block entity,
 * renderer) comes from the Waystones mod; Cinder names it after the team, restricts teleports *to* it
 * and registers a pvpraid zone around it (default 32 blocks, redrawable with //cinderzone) for enemy players.
 */
public class TeamWaystoneBlock extends WaystoneBlock {
    private final CinderTeam team;

    public TeamWaystoneBlock(CinderTeam team, Properties properties) {
        super(properties);
        this.team = team;
    }

    public CinderTeam getTeam() {
        return team;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return simpleCodec(p -> new TeamWaystoneBlock(team, p));
    }

    /** The name is fixed to the team name, so don't pop up the rename screen. */
    @Override
    protected boolean shouldOpenMenuWhenPlaced() {
        return false;
    }

    /** Team waystones may only be placed with their lower half between these Y levels (inclusive). */
    public static final int MIN_PLACE_Y = 65;
    public static final int MAX_PLACE_Y = 150;

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        int y = context.getClickedPos().getY();
        if (y < MIN_PLACE_Y || y > MAX_PLACE_Y) {
            Player player = context.getPlayer();
            if (player != null && !context.getLevel().isClientSide) {
                player.displayClientMessage(Component.literal("Team waystones can only be placed between Y " + MIN_PLACE_Y
                        + " and " + MAX_PLACE_Y + " (here: Y " + y + ")").withStyle(ChatFormatting.RED), true);
            }
            return null;
        }
        return super.getStateForPlacement(context);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level instanceof ServerLevel serverLevel && level.getBlockEntity(pos) instanceof WaystoneBlockEntityBase be) {
            Waystone waystone = be.getWaystone();
            if (waystone instanceof MutableWaystone mutable) {
                mutable.setName(Component.literal(team.teamName));
                WaystoneManagerImpl.get(serverLevel.getServer()).updateWaystone(waystone);
            }
        }
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (level instanceof ServerLevel serverLevel && state.getValue(HALF) == DoubleBlockHalf.LOWER) {
            ZoneData.get(serverLevel.getServer()).addAnchored(ZoneData.ZoneType.PVPRAID, ZoneData.Anchor.TEAM_WAYSTONE,
                    serverLevel.dimension(), pos, team);
        }
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (level instanceof ServerLevel serverLevel && state.getValue(HALF) == DoubleBlockHalf.LOWER
                && !newState.is(state.getBlock())) {
            ZoneData.get(serverLevel.getServer()).removeAnchored(serverLevel.dimension(), pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
