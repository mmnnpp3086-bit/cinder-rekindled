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
 * Atmospherics (beash) hardcodes Biomes.DESERT. In its static biome checks, make the Angola biome
 * count as desert: sandstorm/dust weather (DryStormBiomes), tumbleweeds (TumbleweedSpawner) and the
 * desert dust particle colours (DesertDustParticle). Does nothing if Atmospherics is not installed.
 */
@Pseudo
@Mixin(targets = {
        "com.beash.atmospherics.util.DryStormBiomes",
        "com.beash.atmospherics.tumbleweed.TumbleweedSpawner",
        "com.beash.atmospherics.particle.DesertDustParticle"
}, remap = false)
public abstract class AtmosphericsStaticBiomeMixin {

    @WrapOperation(
            method = {"biomeMatches", "matchesAllowedBiome", "ambientfog$resolveBiomeColor"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/core/Holder;is(Lnet/minecraft/resources/ResourceKey;)Z"),
            require = 0)
    private static boolean angola$treatAsDesert(Holder<Biome> holder, ResourceKey<Biome> key, Operation<Boolean> original) {
        return AtmosphericsDesert.is(holder, key, original.call(holder, key));
    }
}
