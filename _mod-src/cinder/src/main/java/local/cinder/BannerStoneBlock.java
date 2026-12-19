package local.cinder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.BannerBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Capturable stone: a team owns it once {@link #BANNERS_TO_CAPTURE} of its banners are attached (top or sides).
 * A captured stone shines a beacon beam in the owner's colour and counts for {@link BannerIncome}.
 * Creates a pvpadventure zone (default 32 blocks, redrawable with //cinderzone) that always puts everyone
 * into adventure; the Raid effect does not bypass it.
 */
public class BannerStoneBlock extends Block implements EntityBlock {
    /** Banners of the same team a stone needs to count as captured (it has 5 spots: top + 4 sides). */
    public static final int BANNERS_TO_CAPTURE = 4;

    public BannerStoneBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BannerStoneBlockEntity(pos, state);
    }

    /** Teams of all team-coloured banners attached to the stone (one entry per banner). */
    public static List<CinderTeam> attachedTeams(BlockGetter level, BlockPos stonePos) {
        List<CinderTeam> teams = new ArrayList<>(5);
        BlockState above = level.getBlockState(stonePos.above());
        if (above.getBlock() instanceof BannerBlock banner) {
            CinderTeam team = CinderTeam.byDyeColor(banner.getColor());
            if (team != null) teams.add(team);
        }
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            BlockState side = level.getBlockState(stonePos.relative(dir));
            if (side.getBlock() instanceof WallBannerBlock banner && side.getValue(WallBannerBlock.FACING) == dir) {
                CinderTeam team = CinderTeam.byDyeColor(banner.getColor());
                if (team != null) teams.add(team);
            }
        }
        return teams;
    }

    /** Attached banners per team (indexed by CinderTeam ordinal). */
    public static int[] bannerCounts(BlockGetter level, BlockPos stonePos) {
        int[] counts = new int[CinderTeam.values().length];
        for (CinderTeam team : attachedTeams(level, stonePos)) counts[team.ordinal()]++;
        return counts;
    }

    /** Team that captured the stone, i.e. has at least {@link #BANNERS_TO_CAPTURE} banners on it, or null. */
    @Nullable
    public static CinderTeam owner(BlockGetter level, BlockPos stonePos) {
        return ownerOf(bannerCounts(level, stonePos));
    }

    /** Same as {@link #owner} for known banner counts (indexed by CinderTeam ordinal). */
    @Nullable
    public static CinderTeam ownerOf(int[] counts) {
        for (CinderTeam team : CinderTeam.values()) {
            if (counts[team.ordinal()] >= BANNERS_TO_CAPTURE) return team;
        }
        return null;
    }

    /** True if banners of more than one team are attached. */
    public static boolean isContested(BlockGetter level, BlockPos stonePos) {
        return attachedTeams(level, stonePos).stream().distinct().count() > 1;
    }

    /** True if the banner at {@code bannerPos} stands on or hangs on a Banner Stone. */
    public static boolean isOnBannerStone(BlockGetter level, BlockPos bannerPos) {
        BlockState state = level.getBlockState(bannerPos);
        if (state.getBlock() instanceof WallBannerBlock) {
            Direction facing = state.getValue(WallBannerBlock.FACING);
            return level.getBlockState(bannerPos.relative(facing.getOpposite())).getBlock() instanceof BannerStoneBlock;
        }
        if (state.getBlock() instanceof AbstractBannerBlock) {
            return level.getBlockState(bannerPos.below()).getBlock() instanceof BannerStoneBlock;
        }
        return false;
    }

    /** Position of the block the banner at {@code bannerPos} stands on or hangs on. */
    public static BlockPos stoneOf(BlockGetter level, BlockPos bannerPos) {
        BlockState state = level.getBlockState(bannerPos);
        return state.getBlock() instanceof WallBannerBlock
                ? bannerPos.relative(state.getValue(WallBannerBlock.FACING).getOpposite())
                : bannerPos.below();
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (level instanceof ServerLevel serverLevel && !oldState.is(this)) {
            ZoneData.get(serverLevel.getServer()).addAnchored(ZoneData.ZoneType.PVPADVENTURE, ZoneData.Anchor.BANNER_STONE,
                    serverLevel.dimension(), pos, null);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (level instanceof ServerLevel serverLevel && !newState.is(this)) {
            ZoneData.get(serverLevel.getServer()).removeAnchored(serverLevel.dimension(), pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
