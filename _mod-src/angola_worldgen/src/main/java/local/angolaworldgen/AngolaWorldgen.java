package local.angolaworldgen;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Adds the world type "Angola" (data/angola_worldgen/worldgen/world_preset/angola.json):
 * a nearly flat desert plain on granite. The cracked-mud surface and the plants are made by
 * {@link CrackedSurfaceFeature}; everything else (terrain, layers, biome) is plain JSON.
 */
@Mod(AngolaWorldgen.MOD_ID)
public class AngolaWorldgen {
    public static final String MOD_ID = "angola_worldgen";

    /** The single biome of the Angola world type. */
    public static final ResourceKey<Biome> BIOME =
            ResourceKey.create(Registries.BIOME, ResourceLocation.fromNamespaceAndPath(MOD_ID, "angola"));

    private static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, MOD_ID);

    public static final DeferredHolder<Feature<?>, CrackedSurfaceFeature> CRACKED_SURFACE =
            FEATURES.register("cracked_surface", () -> new CrackedSurfaceFeature(CrackedSurfaceConfig.CODEC));

    public AngolaWorldgen(IEventBus modBus) {
        FEATURES.register(modBus);
    }
}
