package local.angolaworldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * Settings of the cracked surface, see configured_feature/cracked_surface.json.
 * Block ids that may come from other mods (plants) are plain ids and are skipped when missing,
 * so the world type still loads without Regions Unexplored.
 *
 * @param surfaceBlock    only columns whose top block is this (sand from the surface rule) are changed
 * @param cellSize        mean plate diameter in blocks (Voronoi grid size)
 * @param jitter          0..1, how far plate centres move away from the regular grid
 * @param warpStrength    blocks the crack lines are bent by noise (makes them wavy instead of straight)
 * @param warpScale       noise frequency of that bending
 * @param crackHalfWidth  a column is a crack when it is closer than this to a plate border (flush granite side)
 * @param ridgeHalfWidth  same for the side that gets the ridge slab on top; negative = crackHalfWidth
 * @param crackBlock      flush crack block (granite)
 * @param ridgeBlock      block set one higher on one side of every crack (granite bottom slab)
 * @param secondaryBlock  block mixed into the plates (smooth sandstone)
 * @param secondaryChance share of plate blocks that become secondaryBlock
 * @param plantChance     chance per plate column to try placing a plant
 * @param plants          weighted plant list
 */
public record CrackedSurfaceConfig(
        ResourceLocation surfaceBlock,
        int cellSize,
        float jitter,
        float warpStrength,
        float warpScale,
        float crackHalfWidth,
        float ridgeHalfWidth,
        BlockState crackBlock,
        BlockState ridgeBlock,
        ResourceLocation secondaryBlock,
        float secondaryChance,
        float plantChance,
        List<Plant> plants) implements FeatureConfiguration {

    /**
     * @param block  plant block id; two-block plants (half=lower/upper) are placed as both halves
     * @param weight relative weight
     * @param on     ground block ids the plant may stand on; empty = any
     */
    public record Plant(ResourceLocation block, int weight, List<ResourceLocation> on) {
        public static final Codec<Plant> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("block").forGetter(Plant::block),
                Codec.intRange(1, 100000).fieldOf("weight").forGetter(Plant::weight),
                ResourceLocation.CODEC.listOf().optionalFieldOf("on", List.of()).forGetter(Plant::on)
        ).apply(i, Plant::new));
    }

    public static final Codec<CrackedSurfaceConfig> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("surface_block").forGetter(CrackedSurfaceConfig::surfaceBlock),
            Codec.intRange(4, 256).fieldOf("cell_size").forGetter(CrackedSurfaceConfig::cellSize),
            Codec.floatRange(0, 1).fieldOf("jitter").forGetter(CrackedSurfaceConfig::jitter),
            Codec.floatRange(0, 32).fieldOf("warp_strength").forGetter(CrackedSurfaceConfig::warpStrength),
            Codec.floatRange(0, 1).fieldOf("warp_scale").forGetter(CrackedSurfaceConfig::warpScale),
            Codec.floatRange(0, 8).fieldOf("crack_half_width").forGetter(CrackedSurfaceConfig::crackHalfWidth),
            Codec.floatRange(-1, 8).optionalFieldOf("ridge_half_width", -1f).forGetter(CrackedSurfaceConfig::ridgeHalfWidth),
            BlockState.CODEC.fieldOf("crack_block").forGetter(CrackedSurfaceConfig::crackBlock),
            BlockState.CODEC.fieldOf("ridge_block").forGetter(CrackedSurfaceConfig::ridgeBlock),
            ResourceLocation.CODEC.fieldOf("secondary_block").forGetter(CrackedSurfaceConfig::secondaryBlock),
            Codec.floatRange(0, 1).fieldOf("secondary_chance").forGetter(CrackedSurfaceConfig::secondaryChance),
            Codec.floatRange(0, 1).fieldOf("plant_chance").forGetter(CrackedSurfaceConfig::plantChance),
            Plant.CODEC.listOf().fieldOf("plants").forGetter(CrackedSurfaceConfig::plants)
    ).apply(i, CrackedSurfaceConfig::new));
}
