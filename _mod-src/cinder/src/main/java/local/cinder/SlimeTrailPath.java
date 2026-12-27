package local.cinder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Way of a {@link SlitheringTraderEntity} along a slime trail. The head runs exactly on the line, corners are quarter circles.
 * The body is the average of the last {@link #LENGTH} head positions, so a zigzag line becomes a smooth way.
 */
final class SlimeTrailPath {
    enum Result { MOVED, END, WAIT }

    /** Ticks between the head and the end of the tail. */
    static final int LENGTH = 100;
    private static final double CORNER = Math.PI / 4;

    /** A place in one cell: coming in from a side (null = from the middle), leaving to a side (null = ends in the middle). */
    private record Point(BlockPos cell, @Nullable Direction in, @Nullable Direction out, double t) {
        double length() {
            if (in == null && out == null) return 0;
            return in == null || out == null ? 0.5 : in == out.getOpposite() ? 1 : CORNER;
        }

        Point reversed() {
            return new Point(cell, out, in, Math.max(0, length() - t));
        }

        Vec3 position() {
            double x = cell.getX() + 0.5, z = cell.getZ() + 0.5;
            if (in == null || out == null || in == out.getOpposite()) {
                double fromIn = in == null ? 0 : Math.max(0, 0.5 - t), toOut = out == null ? 0 : in == null ? t : Math.max(0, t - 0.5);
                if (in != null) { x += in.getStepX() * fromIn; z += in.getStepZ() * fromIn; }
                if (out != null) { x += out.getStepX() * toOut; z += out.getStepZ() * toOut; }
            } else {                                          // around the corner between the two sides
                double angle = t / CORNER * Math.PI / 2, a = 0.5 - 0.5 * Math.sin(angle), b = 0.5 - 0.5 * Math.cos(angle);
                x += in.getStepX() * a + out.getStepX() * b;
                z += in.getStepZ() * a + out.getStepZ() * b;
            }
            return new Vec3(x, cell.getY(), z);
        }
    }

    private final Level level;
    /** Oldest first, the last one is the head. */
    private final ArrayDeque<Point> points = new ArrayDeque<>();

    private SlimeTrailPath(Level level) {
        this.level = level;
    }

    static boolean isTrail(Level level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockState(pos).is(CinderRegistry.SLIME_TRAIL.get());
    }

    /** Starts in the middle of a cell, along the side that is closest to the given direction; null where there is no way. */
    @Nullable
    static SlimeTrailPath start(Level level, BlockPos cell, float yRot, double speed) {
        if (!isTrail(level, cell) || !neighborsLoaded(level, cell)) return null;
        Direction out = Direction.fromYRot(yRot);
        if (!isTrail(level, cell.relative(out))) {
            out = null;
            for (Direction side : Direction.Plane.HORIZONTAL) {
                if (isTrail(level, cell.relative(side)) && (out == null || turn(side, yRot) < turn(out, yRot))) out = side;
            }
        }
        if (out == null) return null;
        // half of the body lies behind the start, the other half before it: this way it doesn't jump
        Point start = new Point(cell, straightOrAny(level, cell, out), out, 0);
        start = new Point(cell, start.in, out, start.in == null ? 0 : start.length() / 2);
        SlimeTrailPath path = new SlimeTrailPath(level), back = new SlimeTrailPath(level);
        back.points.add(start.reversed());
        for (int i = 0; i < LENGTH / 2 && back.advance(speed) == Result.MOVED; i++) ;
        List<Point> behind = new ArrayList<>(back.points);
        Collections.reverse(behind);
        behind.forEach(p -> path.points.add(p.reversed()));
        for (int i = 0; i < LENGTH / 2 && path.advance(speed) == Result.MOVED; i++) ;
        return path;
    }

    private static float turn(Direction side, float yRot) {
        return Math.abs(Mth.wrapDegrees(side.toYRot() - yRot));
    }

    private static boolean neighborsLoaded(Level level, BlockPos cell) {
        return level.isLoaded(cell.offset(-1, 0, -1)) && level.isLoaded(cell.offset(1, 0, 1))
                && level.isLoaded(cell.offset(-1, 0, 1)) && level.isLoaded(cell.offset(1, 0, -1));
    }

    /** Straight on where possible, otherwise to the right, then to the left; null at the end of the trail. */
    @Nullable
    private static Direction straightOrAny(Level level, BlockPos cell, Direction in) {
        for (Direction side : new Direction[]{in.getOpposite(), in.getCounterClockWise(), in.getClockWise()}) {
            if (isTrail(level, cell.relative(side))) return side;
        }
        return null;
    }

    /** Moves the head on. END: end of the trail or a gap ahead; WAIT: the next chunk isn't loaded. */
    Result advance(double distance) {
        Point head = points.getLast();
        BlockPos cell = head.cell;
        Direction in = head.in, out = head.out;
        double t = head.t + distance, length = head.length();
        if (t >= length) {
            if (out == null) return Result.END;
            BlockPos next = cell.relative(out);
            if (!level.isLoaded(next) || !neighborsLoaded(level, next)) return Result.WAIT;
            if (!isTrail(level, next)) return Result.END;
            t -= length;
            cell = next;
            in = out.getOpposite();
            out = straightOrAny(level, cell, in);
        }
        points.addLast(new Point(cell, in, out, t));
        while (points.size() > LENGTH) points.removeFirst();
        return Result.MOVED;
    }

    /** False once the trail under the head is gone. */
    boolean isOnTrail() {
        BlockPos cell = points.getLast().cell;
        return !level.isLoaded(cell) || isTrail(level, cell);
    }

    /** Turns head and tail around, the middle stays where it is. */
    void reverse() {
        List<Point> old = new ArrayList<>(points);
        Collections.reverse(old);
        points.clear();
        old.forEach(p -> points.add(p.reversed()));
    }

    Vec3 position() {
        double x = 0, z = 0;
        for (Point p : points) {
            Vec3 at = p.position();
            x += at.x;
            z += at.z;
        }
        return new Vec3(x / points.size(), points.getLast().cell.getY(), z / points.size());
    }

    /** From the back half to the front half. */
    float yRot(float fallback) {
        double x = 0, z = 0;
        int i = 0, half = points.size() / 2, rest = points.size() - half;
        for (Point p : points) {
            Vec3 at = p.position();
            double weight = i++ < half ? -1.0 / Math.max(1, half) : 1.0 / rest;
            x += at.x * weight;
            z += at.z * weight;
        }
        return x * x + z * z < 1e-4 || half == 0 ? fallback : (float) (Mth.atan2(z, x) * Mth.RAD_TO_DEG) - 90;
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putLongArray("cells", points.stream().mapToLong(p -> p.cell.asLong()).toArray());
        tag.putIntArray("sides", points.stream().mapToInt(p -> side(p.in) * 5 + side(p.out)).toArray());
        tag.putIntArray("at", points.stream().mapToInt(p -> Float.floatToIntBits((float) p.t)).toArray());
        return tag;
    }

    @Nullable
    static SlimeTrailPath load(Level level, CompoundTag tag) {
        long[] cells = tag.getLongArray("cells");
        int[] sides = tag.getIntArray("sides"), at = tag.getIntArray("at");
        if (cells.length == 0 || sides.length != cells.length || at.length != cells.length) return null;
        SlimeTrailPath path = new SlimeTrailPath(level);
        for (int i = 0; i < cells.length; i++) {
            path.points.add(new Point(BlockPos.of(cells[i]), side(sides[i] / 5), side(sides[i] % 5), Float.intBitsToFloat(at[i])));
        }
        return path;
    }

    private static int side(@Nullable Direction side) {
        return side == null ? 4 : side.get2DDataValue();
    }

    @Nullable
    private static Direction side(int value) {
        return value < 0 || value > 3 ? null : Direction.from2DDataValue(value);
    }
}
