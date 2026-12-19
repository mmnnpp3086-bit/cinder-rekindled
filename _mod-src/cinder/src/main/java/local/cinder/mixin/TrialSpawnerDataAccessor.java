package local.cinder.mixin;

import java.util.Optional;
import net.minecraft.world.level.SpawnData;
import net.minecraft.world.level.block.entity.trialspawner.TrialSpawnerData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(TrialSpawnerData.class)
public interface TrialSpawnerDataAccessor {
    @Accessor("nextSpawnData")
    Optional<SpawnData> cinder$getNextSpawnData();

    @Accessor("nextSpawnData")
    void cinder$setNextSpawnData(Optional<SpawnData> data);

    @Accessor("cooldownEndsAt")
    long cinder$getCooldownEndsAt();
}
