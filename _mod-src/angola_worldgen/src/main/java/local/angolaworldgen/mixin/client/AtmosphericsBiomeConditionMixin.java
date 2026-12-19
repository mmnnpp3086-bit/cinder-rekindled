package local.angolaworldgen.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import local.angolaworldgen.compat.AtmosphericsDesert;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Atmospherics' BiomeIsCondition (used by all desert dust / sandstorm emitters and the dry weather
 * spawner) lists Biomes.DESERT; let the Angola biome pass that check too.
 */
@Pseudo
@Mixin(targets = "com.beash.atmospherics.particle.BiomeIsCondition", remap = false)
public abstract class AtmosphericsBiomeConditionMixin {

    @WrapOperation(
            method = "test",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/core/Holder;is(Lnet/minecraft/resources/ResourceKey;)Z"),
            require = 0)
    private boolean angola$treatAsDesert(Holder<Biome> holder, ResourceKey<Biome> key, Operation<Boolean> original) {
        return AtmosphericsDesert.is(holder, key, original.call(holder, key));
    }
}
