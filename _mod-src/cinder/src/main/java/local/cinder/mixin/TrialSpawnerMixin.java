package local.cinder.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Position;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.trialspawner.TrialSpawner;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Cinder tweaks for all trial spawners:
 * <ul>
 *   <li>vertical spawn offset -5..+1 instead of vanilla -1..+1</li>
 *   <li>every reward ejection (one per detected player) always contains the matching key
 *       (trial key, or ominous trial key for ominous spawners)</li>
 *   <li>cooldown until the spawner can be activated again: 15 minutes instead of 30</li>
 *   <li>reward items drop out below the spawner instead of on top</li>
 * </ul>
 */
@Mixin(TrialSpawner.class)
public abstract class TrialSpawnerMixin {
    private static final int BLOCKS_BELOW = 5;
    private static final int BLOCKS_ABOVE = 1;
    private static final int COOLDOWN_TICKS = 15 * 60 * 20;

    @Shadow
    public abstract boolean isOminous();

    /** Vanilla: {@code y = pos.getY() + random.nextInt(3) - 1}. Only used when spawn data has no fixed "Pos". */
    @WrapOperation(method = "spawnMob",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/RandomSource;nextInt(I)I"))
    private int cinder$widenVerticalOffset(RandomSource random, int bound, Operation<Integer> original) {
        if (bound != 3) {
            return original.call(random, bound);
        }
        // result + (-1) must cover -BLOCKS_BELOW..+BLOCKS_ABOVE
        return original.call(random, BLOCKS_BELOW + BLOCKS_ABOVE + 1) - (BLOCKS_BELOW - 1);
    }

    @WrapOperation(method = "ejectReward",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/storage/loot/LootTable;getRandomItems(Lnet/minecraft/world/level/storage/loot/LootParams;)Lit/unimi/dsi/fastutil/objects/ObjectArrayList;"))
    private ObjectArrayList<ItemStack> cinder$alwaysDropKey(LootTable table, LootParams params, Operation<ObjectArrayList<ItemStack>> original) {
        ObjectArrayList<ItemStack> items = original.call(table, params);
        boolean hasKey = false;
        for (ItemStack stack : items) {
            if (stack.is(Items.TRIAL_KEY) || stack.is(Items.OMINOUS_TRIAL_KEY)) {
                hasKey = true;
                break;
            }
        }
        if (!hasKey) {
            items.add(new ItemStack(this.isOminous() ? Items.OMINOUS_TRIAL_KEY : Items.TRIAL_KEY));
        }
        return items;
    }

    /** Rewards drop out of the bottom of the spawner instead of popping out of the top. */
    @WrapOperation(method = "ejectReward",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/core/dispenser/DefaultDispenseItemBehavior;spawnItem(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;ILnet/minecraft/core/Direction;Lnet/minecraft/core/Position;)V"))
    private void cinder$ejectBelow(Level level, ItemStack stack, int speed, Direction direction, Position position,
                                   Operation<Void> original, ServerLevel serverLevel, BlockPos pos) {
        ItemEntity item = new ItemEntity(level, pos.getX() + 0.5, pos.getY() - 0.3, pos.getZ() + 0.5, stack);
        item.setDeltaMovement(
                level.random.triangle(0.0, 0.03),
                -0.05,
                level.random.triangle(0.0, 0.03));
        level.addFreshEntity(item);
    }

    @Inject(method = "getTargetCooldownLength", at = @At("HEAD"), cancellable = true)
    private void cinder$shorterCooldown(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(COOLDOWN_TICKS);
    }
}
