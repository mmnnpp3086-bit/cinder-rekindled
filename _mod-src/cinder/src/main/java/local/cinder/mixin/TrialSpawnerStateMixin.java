package local.cinder.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.SpawnData;
import net.minecraft.world.level.block.entity.trialspawner.TrialSpawner;
import net.minecraft.world.level.block.entity.trialspawner.TrialSpawnerData;
import net.minecraft.world.level.block.entity.trialspawner.TrialSpawnerState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Fix: trial spawners whose mob was set with a spawn egg (spawn_data only, no spawn_potentials)
 * forget their mob when {@code TrialSpawnerData.reset()} runs at the end of the cooldown.
 * Vanilla then flips between INACTIVE and WAITING_FOR_PLAYERS every tick (the cached display
 * entity says "has a mob", hasMobToSpawn says "no mob"). We keep the mob in that case.
 */
@Mixin(TrialSpawnerState.class)
public abstract class TrialSpawnerStateMixin {
    @WrapOperation(method = "tickAndGetNext",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/entity/trialspawner/TrialSpawnerData;reset()V"))
    private void cinder$keepEggMobOnReset(TrialSpawnerData data, Operation<Void> original,
                                          BlockPos pos, TrialSpawner spawner, ServerLevel level) {
        TrialSpawnerDataAccessor accessor = (TrialSpawnerDataAccessor) data;
        Optional<SpawnData> before = accessor.cinder$getNextSpawnData();
        original.call(data);
        if (spawner.getConfig().spawnPotentialsDefinition().isEmpty()
                && before.isPresent()
                && before.get().getEntityToSpawn().contains("id", 8)) {
            accessor.cinder$setNextSpawnData(before);
            spawner.markUpdated();
        }
    }
}
