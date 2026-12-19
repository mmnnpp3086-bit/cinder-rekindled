package local.angolaworldgen.compat;

import local.angolaworldgen.AngolaWorldgen;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;

/** Shared check for the Atmospherics mixins: "is this biome the desert?" also answers yes for Angola. */
public final class AtmosphericsDesert {
    private AtmosphericsDesert() {}

    public static boolean is(Holder<Biome> holder, ResourceKey<Biome> key, boolean original) {
        return original || (Biomes.DESERT.equals(key) && holder.is(AngolaWorldgen.BIOME));
    }
}
