package local.qsarmstweaks;

import com.qs.armsaddon.entity.AdmiralDrownedHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Admiral Drowned is a vanilla Drowned built by Q's Arms' AdmiralDrownedHelper (60 HP, 12 armor, tricorne,
 * modded musket, pirate loot, badge drop), so it can't use a normal SpawnEggItem (that would re-map the
 * vanilla drowned egg). This item spawns it the same way the pirate event does.
 */
public class AdmiralDrownedSpawnEggItem extends Item {
    public AdmiralDrownedSpawnEggItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.SUCCESS;
        }
        BlockPos pos = context.getClickedPos();
        Direction face = context.getClickedFace();
        BlockState state = level.getBlockState(pos);
        BlockPos spawnPos = state.getCollisionShape(level, pos).isEmpty() ? pos : pos.relative(face);
        spawn(serverLevel, spawnPos, context.getItemInHand(), context.getPlayer());
        return InteractionResult.CONSUME;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
        if (hit.getType() != HitResult.Type.BLOCK) {
            return InteractionResultHolder.pass(stack);
        }
        BlockPos pos = hit.getBlockPos();
        if (!(level.getBlockState(pos).getBlock() instanceof LiquidBlock)) {
            return InteractionResultHolder.pass(stack);
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResultHolder.success(stack);
        }
        if (!level.mayInteract(player, pos) || !player.mayUseItemAt(pos, hit.getDirection(), stack)) {
            return InteractionResultHolder.fail(stack);
        }
        spawn(serverLevel, pos, stack, player);
        return InteractionResultHolder.consume(stack);
    }

    private static void spawn(ServerLevel level, BlockPos pos, ItemStack stack, Player player) {
        Drowned admiral = AdmiralDrownedHelper.createAdmiralDrowned(level);
        admiral.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, level.random.nextFloat() * 360.0F, 0.0F);
        admiral.yHeadRot = admiral.getYRot();
        admiral.yBodyRot = admiral.getYRot();
        Component name = stack.get(DataComponents.CUSTOM_NAME);
        if (name != null) {
            admiral.setCustomName(name);
        }
        level.addFreshEntity(admiral);
        level.gameEvent(player, GameEvent.ENTITY_PLACE, pos);
        if (player == null || !player.getAbilities().instabuild) {
            stack.shrink(1);
        }
    }
}
