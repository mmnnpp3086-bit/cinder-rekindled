package local.cinder;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.Path;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

/** The first player within 26 blocks makes him step under the open sky and fire his only flare. */
final class CommandantFlareGoal extends Goal {
    private static final double PLAYER_RANGE = 26;
    /** Length of the animation, and when the flare leaves the launcher (tools/anim.py: LEN, FIRE). */
    private static final int TICKS = 104, FIRE = 41;
    private static final int SEARCH_RADIUS = 32, SEARCH_HEIGHT = 16, MAX_WALK = 400, RETRY = 60;
    private static final double SPEED = 1.15;

    private final CommandantEntity mob;
    @Nullable
    private Path path;
    /** Ticks since he raised the launcher, 0 while he still walks. */
    private int ticks, walked, nextTry;
    private boolean failed;

    CommandantFlareGoal(CommandantEntity mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (!mob.hasFlare() || mob.tickCount < nextTry || !mob.level().dimensionType().hasSkyLight() || !playerClose()) return false;
        path = null;
        if (openSky(mob.level(), mob.blockPosition())) return mob.onGround();
        path = wayOut();
        if (path == null) nextTry = mob.tickCount + RETRY;
        return path != null;
    }

    private boolean playerClose() {
        for (Player player : mob.level().players()) {
            if (player.isAlive() && !player.isCreative() && !player.isSpectator() && mob.distanceToSqr(player) <= PLAYER_RANGE * PLAYER_RANGE && mob.canAttack(player)) return true;
        }
        return false;
    }

    /** Glass lets the light through, but no flare. */
    private static boolean openSky(Level level, BlockPos feet) {
        return level.canSeeSky(feet.above()) && level.getHeight(Heightmap.Types.MOTION_BLOCKING, feet.getX(), feet.getZ()) <= feet.getY() + 1;
    }

    /** To whichever open spot around him takes the shortest walk. */
    @Nullable
    private Path wayOut() {
        Level level = mob.level();
        Set<BlockPos> spots = new HashSet<>();
        for (int radius = 2; radius <= SEARCH_RADIUS; radius += radius < 12 ? 2 : 4) {
            int steps = Math.min(24, radius * 4);
            for (int i = 0; i < steps; i++) {
                float angle = Mth.TWO_PI * i / steps;
                int x = Mth.floor(mob.getX() + Mth.cos(angle) * radius), z = Mth.floor(mob.getZ() + Mth.sin(angle) * radius);
                if (!level.hasChunk(x >> 4, z >> 4)) continue;
                BlockPos spot = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
                BlockState ground = level.getBlockState(spot.below());
                if (Math.abs(spot.getY() - mob.getBlockY()) <= SEARCH_HEIGHT && ground.getFluidState().isEmpty() && !ground.is(BlockTags.LEAVES) && openSky(level, spot)) spots.add(spot);
            }
        }
        if (spots.isEmpty()) return null;
        doors(true);
        Path way = mob.getNavigation().createPath(spots, 0);
        if (way != null && way.canReach()) return way;
        doors(false);
        return null;
    }

    private void doors(boolean open) {
        if (mob.getNavigation() instanceof GroundPathNavigation navigation) navigation.setCanOpenDoors(open);
    }

    @Override
    public void start() {
        ticks = walked = 0;
        failed = false;
        if (path != null) mob.getNavigation().moveTo(path, SPEED);
        else raise();
    }

    private void raise() {
        ticks = 1;
        mob.getNavigation().stop();
        mob.setAction(CommandantEntity.ACTION_FLARE);
    }

    @Override
    public void tick() {
        if (ticks > 0) {
            if (++ticks == FIRE) mob.fireFlare();
        } else if (mob.onGround() && openSky(mob.level(), mob.blockPosition())) {
            raise();
        } else if (++walked > MAX_WALK || mob.getNavigation().isDone()) {
            failed = true;
        }
    }

    @Override
    public boolean canContinueToUse() {
        return !failed && ticks < TICKS;
    }

    @Override
    public void stop() {
        doors(false);
        mob.getNavigation().stop();
        mob.setAction(CommandantEntity.ACTION_NONE);
        nextTry = mob.tickCount + RETRY;
    }

    @Override
    public boolean isInterruptable() {
        return false;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }
}
