package local.cinder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.ItemAbilities;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Candle holder with 1-4 candles that can burn independently of each other (Supplementaries' look, floor only).
 * This class alone is the black Enemy Candle Holder, which is just decoration; the team ones are
 * {@link GuardHolderBlock}. Mines like obsidian and drops one holder per candle. It does not need the block below
 * once placed, so it can't be popped off by digging under it.
 */
public class CandleHolderBlock extends Block {
    public static final int MAX_CANDLES = 4;
    public static final IntegerProperty CANDLES = BlockStateProperties.CANDLES;
    /** How many of the candles burn. */
    public static final IntegerProperty LIT_CANDLES = IntegerProperty.create("lit_candles", 0, MAX_CANDLES);
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    private static final VoxelShape ONE = Block.box(5, 0, 5, 11, 10, 11);
    private static final VoxelShape FOUR = Block.box(1, 0, 1, 15, 15, 15);

    /** Flame positions in pixels per candle count, facing north; same order as in the block models. */
    private static final double[][][] FLAMES = {
            {{8, 11, 8}},
            {{11, 14, 8}, {5, 14, 8}},
            {{13, 15, 8}, {3, 15, 8}, {8, 15, 8}},
            {{13, 16, 8}, {3, 16, 8}, {8, 15, 12}, {8, 15, 4}}};

    public CandleHolderBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(CANDLES, 1).setValue(LIT_CANDLES, 0));
    }

    public static int light(BlockState state) {
        return 3 * Math.min(state.getValue(LIT_CANDLES), state.getValue(CANDLES));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, CANDLES, LIT_CANDLES);
    }

    // ---------------------------------------------------------------- placing

    /** Items that add one more candle to this holder. */
    protected boolean isSameHolder(BlockPlaceContext context) {
        return context.getItemInHand().is(asItem());
    }

    @Override
    protected boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        return !context.isSecondaryUseActive() && state.getValue(CANDLES) < MAX_CANDLES && isSameHolder(context);
    }

    /** Water must not wash it away. */
    @Override
    protected boolean canBeReplaced(BlockState state, Fluid fluid) {
        return false;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockPos pos = context.getClickedPos();
        BlockState old = context.getLevel().getBlockState(pos);
        if (old.is(this)) return old.setValue(CANDLES, Math.min(MAX_CANDLES, old.getValue(CANDLES) + 1));
        if (!canSupportCenter(context.getLevel(), pos.below(), Direction.UP)) return null;
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    // ---------------------------------------------------------------- lighting

    static boolean isLighter(ItemStack stack) {
        return stack.is(Items.FIRE_CHARGE) || stack.canPerformAction(ItemAbilities.FIRESTARTER_LIGHT);
    }

    static void useLighter(ItemStack stack, Level level, BlockPos pos, Player player, InteractionHand hand) {
        level.playSound(null, pos, stack.is(Items.FIRE_CHARGE) ? SoundEvents.FIRECHARGE_USE : SoundEvents.FLINTANDSTEEL_USE,
                SoundSource.BLOCKS, 1f, 0.8f + level.random.nextFloat() * 0.4f);
        if (stack.isDamageableItem()) stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
        else stack.consume(1, player);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        if (!isLighter(stack) || state.getValue(LIT_CANDLES) >= state.getValue(CANDLES)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide && light(state, level, pos, player)) useLighter(stack, level, pos, player, hand);
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Server: tries to light a candle. False = nothing happened, the lighter is not used up. */
    protected boolean light(BlockState state, Level level, BlockPos pos, Player player) {
        level.setBlockAndUpdate(pos, state.setValue(LIT_CANDLES, state.getValue(CANDLES)));
        return true;
    }

    /** Empty hand puts a decorative holder out again. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (this instanceof GuardHolderBlock || !player.getMainHandItem().isEmpty() || state.getValue(LIT_CANDLES) == 0) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            level.setBlockAndUpdate(pos, state.setValue(LIT_CANDLES, 0));
            level.playSound(null, pos, SoundEvents.CANDLE_EXTINGUISH, SoundSource.BLOCKS, 1f, 1f);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    // ---------------------------------------------------------------- drops

    /** One holder per candle; fixed here instead of a loot table (block tag cinder:keeps_drops lets it through). */
    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return holderItems(state, params.getOptionalParameter(LootContextParams.BLOCK_ENTITY));
    }

    protected List<ItemStack> holderItems(BlockState state, @Nullable BlockEntity be) {
        List<ItemStack> drops = new ArrayList<>();
        drops.add(new ItemStack(this, state.getValue(CANDLES)));
        return drops;
    }

    // ---------------------------------------------------------------- shape + looks

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        boolean alongX = state.getValue(FACING).getAxis() == Direction.Axis.Z;
        return switch (state.getValue(CANDLES)) {
            case 1 -> ONE;
            case 2 -> alongX ? TWO_X : TWO_Z;
            case 3 -> alongX ? THREE_X : THREE_Z;
            default -> FOUR;
        };
    }

    private static final VoxelShape TWO_X = Block.box(3, 0, 5, 13, 13, 11), TWO_Z = Block.box(5, 0, 3, 11, 13, 13);
    private static final VoxelShape THREE_X = Block.box(1, 0, 5, 15, 14, 11), THREE_Z = Block.box(5, 0, 1, 11, 14, 15);

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        double[][] flames = FLAMES[state.getValue(CANDLES) - 1];
        int lit = Math.min(state.getValue(LIT_CANDLES), flames.length);
        for (int i = 0; i < lit; i++) {
            double x = flames[i][0] - 8, z = flames[i][2] - 8;
            double rx, rz;
            switch (state.getValue(FACING)) {
                case EAST -> { rx = -z; rz = x; }
                case SOUTH -> { rx = -x; rz = -z; }
                case WEST -> { rx = z; rz = -x; }
                default -> { rx = x; rz = z; }
            }
            double px = pos.getX() + 0.5 + rx / 16, py = pos.getY() + flames[i][1] / 16, pz = pos.getZ() + 0.5 + rz / 16;
            float roll = random.nextFloat();
            if (roll < 0.3f) level.addParticle(ParticleTypes.SMOKE, px, py, pz, 0, 0, 0);
            if (roll < 0.1f) {
                level.playLocalSound(px, py, pz, SoundEvents.CANDLE_AMBIENT, SoundSource.BLOCKS,
                        1f + random.nextFloat(), random.nextFloat() * 0.7f + 0.3f, false);
            }
            level.addParticle(ParticleTypes.SMALL_FLAME, px, py, pz, 0, 0, 0);
        }
    }
}
