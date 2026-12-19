package local.angolaworldgen;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

/**
 * Dried-mud cracks: the plain is split into Voronoi plates (jittered grid, borders bent by noise).
 * Border columns become the crack block, and on one side of every border a ridge block (slab) is
 * put on top. Plate columns get a random mix of surface/secondary block and plants.
 * Everything is derived from the world seed and the block position, so it is seamless across chunks.
 * Runs once per chunk (placed feature without placement modifiers) and only writes that chunk.
 */
public class CrackedSurfaceFeature extends Feature<CrackedSurfaceConfig> {

    private static final int SEARCH = 2; // neighbour cells checked around the column's own cell

    // the warp noise depends only on the seed; cache the last one
    private static volatile long noiseSeed;
    private static volatile SimplexNoise noise;

    public CrackedSurfaceFeature(Codec<CrackedSurfaceConfig> codec) {
        super(codec);
    }

    private static SimplexNoise noise(long seed) {
        SimplexNoise n = noise;
        if (n == null || noiseSeed != seed) {
            n = new SimplexNoise(new XoroshiroRandomSource(seed ^ 0x5DEECE66DL));
            noiseSeed = seed;
            noise = n;
        }
        return n;
    }

    private record ResolvedPlant(BlockState state, int weight, List<Block> on) {}

    @Override
    public boolean place(FeaturePlaceContext<CrackedSurfaceConfig> ctx) {
        CrackedSurfaceConfig cfg = ctx.config();
        WorldGenLevel level = ctx.level();
        long seed = level.getSeed();
        SimplexNoise warp = noise(seed);

        Optional<Block> surfaceOpt = BuiltInRegistries.BLOCK.getOptional(cfg.surfaceBlock());
        if (surfaceOpt.isEmpty()) return false;
        Block surface = surfaceOpt.get();
        BlockState secondary = BuiltInRegistries.BLOCK.getOptional(cfg.secondaryBlock())
                .map(Block::defaultBlockState).orElse(null);

        List<ResolvedPlant> plants = new ArrayList<>();
        int totalWeight = 0;
        for (CrackedSurfaceConfig.Plant p : cfg.plants()) {
            Optional<Block> b = BuiltInRegistries.BLOCK.getOptional(p.block());
            if (b.isEmpty()) continue; // mod not installed
            List<Block> on = new ArrayList<>();
            for (ResourceLocation id : p.on()) BuiltInRegistries.BLOCK.getOptional(id).ifPresent(on::add);
            plants.add(new ResolvedPlant(b.get().defaultBlockState(), p.weight(), on));
            totalWeight += p.weight();
        }

        int x0 = ctx.origin().getX() & ~15, z0 = ctx.origin().getZ() & ~15;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        boolean changed = false;

        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int x = x0 + dx, z = z0 + dz;
                int y = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
                pos.set(x, y, z);
                if (!level.getBlockState(pos).is(surface)) continue;

                // --- crack test ---
                double wx = x + cfg.warpStrength() * warp.getValue(x * cfg.warpScale(), z * cfg.warpScale());
                double wz = z + cfg.warpStrength() * warp.getValue(x * cfg.warpScale() + 517.3, z * cfg.warpScale() - 911.7);
                Edge edge = nearestEdge(seed, wx, wz, cfg.cellSize(), cfg.jitter());

                float halfWidth = edge.ridgeSide && cfg.ridgeHalfWidth() >= 0 ? cfg.ridgeHalfWidth() : cfg.crackHalfWidth();
                if (edge.distance < halfWidth) {
                    level.setBlock(pos, cfg.crackBlock(), 2);
                    if (edge.ridgeSide && level.isEmptyBlock(pos.above())) {
                        level.setBlock(pos.above(), cfg.ridgeBlock(), 2);
                    }
                    changed = true;
                    continue;
                }

                // --- plate ---
                long h = hash(seed, x, z);
                if (secondary != null && unit(h) < cfg.secondaryChance()) {
                    level.setBlock(pos, secondary, 2);
                    changed = true;
                }
                if (totalWeight > 0 && unit(h >>> 21 ^ h * 0x9E3779B97F4A7C15L) < cfg.plantChance()) {
                    int pick = (int) Math.floorMod(hash(seed ^ 0x1234567L, x, z), (long) totalWeight);
                    ResolvedPlant chosen = null;
                    for (ResolvedPlant p : plants) {
                        pick -= p.weight();
                        if (pick < 0) { chosen = p; break; }
                    }
                    if (chosen != null && placePlant(level, pos, chosen)) changed = true;
                }
            }
        }
        return changed;
    }

    private static boolean placePlant(WorldGenLevel level, BlockPos ground, ResolvedPlant plant) {
        BlockState groundState = level.getBlockState(ground);
        if (!plant.on().isEmpty() && plant.on().stream().noneMatch(groundState::is)) return false;
        BlockPos above = ground.above();
        if (!level.isEmptyBlock(above)) return false;
        BlockState state = plant.state();
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            if (!level.isEmptyBlock(above.above())) return false;
            BlockState lower = state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER);
            if (!lower.canSurvive(level, above)) return false;
            level.setBlock(above, lower, 2);
            level.setBlock(above.above(), state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), 2);
        } else {
            if (!state.canSurvive(level, above)) return false;
            level.setBlock(above, state, 2);
        }
        return true;
    }

    // ---------------- Voronoi ----------------

    private record Edge(double distance, boolean ridgeSide) {}

    /** Distance from (px,pz) to the nearest plate border, and whether this side carries the ridge. */
    private static Edge nearestEdge(long seed, double px, double pz, int size, float jitter) {
        int cx = Math.floorDiv((int) Math.floor(px), size), cz = Math.floorDiv((int) Math.floor(pz), size);
        int n = (2 * SEARCH + 1) * (2 * SEARCH + 1);
        double[] sx = new double[n], sz = new double[n];
        long[] id = new long[n];
        int k = 0, best = 0;
        double bestD = Double.MAX_VALUE;
        for (int i = -SEARCH; i <= SEARCH; i++) {
            for (int j = -SEARCH; j <= SEARCH; j++) {
                int gx = cx + i, gz = cz + j;
                long h = hash(seed ^ 0x7F4A7C15L, gx, gz);
                sx[k] = (gx + 0.5 + (unit(h) - 0.5) * jitter) * size;
                sz[k] = (gz + 0.5 + (unit(h >>> 24 ^ h * 0xBF58476D1CE4E5B9L) - 0.5) * jitter) * size;
                id[k] = h;
                double d = sq(px - sx[k]) + sq(pz - sz[k]);
                if (d < bestD) { bestD = d; best = k; }
                k++;
            }
        }
        double edge = Double.MAX_VALUE;
        long other = 0;
        for (int q = 0; q < n; q++) {
            if (q == best) continue;
            double sep = Math.sqrt(sq(sx[q] - sx[best]) + sq(sz[q] - sz[best]));
            if (sep < 1e-6) continue;
            double dq = sq(px - sx[q]) + sq(pz - sz[q]);
            double e = (dq - bestD) / (2 * sep); // exact distance to the bisector of the two centres
            if (e < edge) { edge = e; other = id[q]; }
        }
        return new Edge(edge, Long.compareUnsigned(id[best], other) > 0);
    }

    private static double sq(double v) { return v * v; }

    private static long hash(long seed, int x, int z) {
        long h = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (z * 0xC2B2AE3D27D4EB4FL);
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return h ^ (h >>> 31);
    }

    /** 0..1 from the top 24 bits. */
    private static double unit(long h) {
        return ((h >>> 40) & 0xFFFFFF) / (double) 0x1000000;
    }
}
