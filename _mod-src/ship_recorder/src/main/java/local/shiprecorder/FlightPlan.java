package local.shiprecorder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** A few ship positions from which a smooth flight is calculated. Saved in ship_plans/&lt;name&gt;.nbt of the world. */
final class FlightPlan {
    /** Blocks per tick² with which a ship gains and loses speed (3.2 blocks/s²). */
    private static final double ACCELERATION = 0.008;
    /** How much the ship leans into its acceleration, and the most it may lean (radians). */
    private static final double LEAN = 6.0, MAX_LEAN = Math.toRadians(14.0);
    /** Ticks over which the lean is averaged, so that it swings instead of snapping. */
    private static final int LEAN_WINDOW = 14;
    private static final int SAMPLES_PER_LEG = 64;

    /** @param stop seconds to hover here, 0 to fly through; @param drop hover until everybody has roped down */
    record Point(Vector3d position, Quaterniond orientation, double stop, boolean drop) {
        boolean isStop() {
            return stop > 0.0 || drop;
        }
    }

    final String dimension;
    final List<Point> points = new ArrayList<>();

    FlightPlan(String dimension) {
        this.dimension = dimension;
    }

    /** @param speed cruising speed in blocks per second */
    Route toRoute(double speed) {
        List<Vector3d> positions = new ArrayList<>();
        List<Quaterniond> orientations = new ArrayList<>();
        List<Route.Stop> stops = new ArrayList<>();
        positions.add(new Vector3d(points.getFirst().position));
        orientations.add(new Quaterniond(points.getFirst().orientation));
        addStop(stops, 0, points.getFirst());
        for (int from = 0; from < points.size() - 1;) {
            int to = from + 1;
            while (to < points.size() - 1 && !points.get(to).isStop()) {
                to++;
            }
            fly(from, to, speed / 20.0, positions, orientations);
            addStop(stops, positions.size() - 1, points.get(to));
            from = to;
        }
        lean(positions, orientations);
        double[] data = new double[positions.size() * Route.STRIDE];
        for (int i = 0; i < positions.size(); i++) {
            Route.write(data, i, positions.get(i), orientations.get(i));
        }
        return new Route(dimension, data, stops);
    }

    private static void addStop(List<Route.Stop> stops, int index, Point point) {
        if (point.isStop()) {
            stops.add(new Route.Stop(index, point.stop, point.drop));
        }
    }

    /** One stretch from standstill to standstill, through all points in between without slowing down. */
    private void fly(int first, int last, double speed, List<Vector3d> positions, List<Quaterniond> orientations) {
        int legs = last - first;
        double[] length = new double[legs * SAMPLES_PER_LEG + 1];
        Vector3d previous = curve(first, last, first);
        for (int i = 1; i < length.length; i++) {
            Vector3d next = curve(first, last, first + (double) i / SAMPLES_PER_LEG);
            length[i] = length[i - 1] + next.distance(previous);
            previous = next;
        }
        double total = length[length.length - 1];
        double turning = 0.0;
        for (int i = first; i < last; i++) {
            turning += angle(points.get(i).orientation, points.get(i + 1).orientation);
        }
        double top = Math.min(speed, Math.sqrt(total * ACCELERATION));
        double ramp = top / ACCELERATION;
        // a turn on the spot has no length, so it gets its own time (45 degrees per second)
        int ticks = (int) Math.ceil(Math.max(total < 0.01 ? 0.0 : ramp + total / top, turning / Math.toRadians(2.25)));
        if (ticks == 0) {
            return;
        }
        double planned = total < 0.01 ? ticks : ramp + total / top;
        int sample = 0;
        for (int tick = 1; tick <= ticks; tick++) {
            double progress;
            if (total < 0.01) {
                double t = (double) tick / ticks;
                progress = first + legs * t * t * (3.0 - 2.0 * t);
            } else {
                double distance = Math.min(total, travelled(tick * planned / ticks, planned, top, ramp));
                while (sample < length.length - 2 && length[sample + 1] < distance) {
                    sample++;
                }
                double step = length[sample + 1] - length[sample];
                progress = first + (sample + (step < 1.0E-9 ? 1.0 : Math.min(1.0, (distance - length[sample]) / step))) / SAMPLES_PER_LEG;
            }
            positions.add(curve(first, last, progress));
            int from = Math.min((int) progress, last - 1);
            double t = progress - from;
            orientations.add(points.get(from).orientation.slerp(points.get(from + 1).orientation, t * t * (3.0 - 2.0 * t), new Quaterniond()).normalize());
        }
    }

    /** Distance after a time when speeding up, cruising and slowing down again. */
    private static double travelled(double time, double total, double top, double ramp) {
        if (time < ramp) {
            return ACCELERATION * time * time / 2.0;
        }
        if (time > total - ramp) {
            double left = Math.max(0.0, total - time);
            return top * (total - ramp) - ACCELERATION * left * left / 2.0;
        }
        return top * (time - ramp / 2.0);
    }

    /** Centripetal Catmull-Rom spline through the points first..last: no loops or overshoot between uneven points. */
    private Vector3d curve(int first, int last, double at) {
        int i = Math.min((int) at, last - 1);
        double t = at - i;
        Vector3d p1 = points.get(i).position;
        Vector3d p2 = points.get(i + 1).position;
        Vector3d p0 = i > first ? points.get(i - 1).position : new Vector3d(p1).mul(2.0).sub(p2);
        Vector3d p3 = i + 1 < last ? points.get(i + 2).position : new Vector3d(p2).mul(2.0).sub(p1);
        double d1 = Math.sqrt(p0.distance(p1));
        double d2 = Math.sqrt(p1.distance(p2));
        double d3 = Math.sqrt(p2.distance(p3));
        if (d2 < 1.0E-6) {
            return new Vector3d(p1);
        }
        d1 = d1 < 1.0E-6 ? d2 : d1;
        d3 = d3 < 1.0E-6 ? d2 : d3;
        Vector3d m1 = new Vector3d(p1).sub(p0).div(d1).sub(new Vector3d(p2).sub(p0).div(d1 + d2)).mul(d2).add(p2).sub(p1);
        Vector3d m2 = new Vector3d(p3).sub(p2).div(d3).sub(new Vector3d(p3).sub(p1).div(d2 + d3)).mul(d2).add(p2).sub(p1);
        double t2 = t * t;
        double t3 = t2 * t;
        return new Vector3d(p1).mul(2 * t3 - 3 * t2 + 1).add(m1.mul(t3 - 2 * t2 + t)).add(new Vector3d(p2).mul(-2 * t3 + 3 * t2)).add(m2.mul(t3 - t2));
    }

    /** Tips the ship towards where it accelerates, like something that is held up by its own thrust. */
    private static void lean(List<Vector3d> positions, List<Quaterniond> orientations) {
        int size = positions.size();
        double[] x = new double[size + 1];
        double[] z = new double[size + 1];
        for (int i = 0; i < size; i++) {
            Vector3d before = positions.get(Math.max(0, i - 1));
            Vector3d here = positions.get(i);
            Vector3d after = positions.get(Math.min(size - 1, i + 1));
            x[i + 1] = x[i] + before.x + after.x - 2.0 * here.x;
            z[i + 1] = z[i] + before.z + after.z - 2.0 * here.z;
        }
        for (int i = 0; i < size; i++) {
            // the window shrinks towards both ends, so that the ship starts and arrives level
            int half = Math.min(LEAN_WINDOW, Math.min(i, size - 1 - i));
            double width = 2 * LEAN_WINDOW + 1;
            double ax = (x[i + half + 1] - x[i - half]) / width * LEAN * 4.0;
            double az = (z[i + half + 1] - z[i - half]) / width * LEAN * 4.0;
            double size2 = Math.sqrt(ax * ax + az * az);
            if (size2 > 1.0E-6) {
                double angle = MAX_LEAN * Math.tanh(size2 / MAX_LEAN);
                orientations.get(i).premul(new Quaterniond().rotationAxis(angle, az / size2, 0.0, -ax / size2)).normalize();
            }
        }
    }

    private static double angle(Quaterniond a, Quaterniond b) {
        return 2.0 * Math.acos(Math.min(1.0, Math.abs(a.dot(b))));
    }

    // ---------------------------------------------------------------- files

    private static Path folder(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("ship_plans");
    }

    static List<String> list(MinecraftServer server) {
        if (!Files.isDirectory(folder(server))) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(folder(server))) {
            return files.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".nbt"))
                .map(n -> n.substring(0, n.length() - 4)).sorted().toList();
        } catch (IOException e) {
            ShipRecorder.LOGGER.error("Could not list flight plans", e);
            return List.of();
        }
    }

    static boolean exists(MinecraftServer server, String name) {
        return Route.isValidName(name) && Files.isRegularFile(folder(server).resolve(name + ".nbt"));
    }

    static void delete(MinecraftServer server, String name) throws IOException {
        Files.deleteIfExists(folder(server).resolve(name + ".nbt"));
    }

    static FlightPlan load(MinecraftServer server, String name) throws IOException {
        CompoundTag tag = NbtIo.readCompressed(folder(server).resolve(name + ".nbt"), NbtAccounter.create(16L * 1024 * 1024));
        FlightPlan plan = new FlightPlan(tag.getString("dimension"));
        for (Tag entry : tag.getList("points", Tag.TAG_COMPOUND)) {
            CompoundTag p = (CompoundTag) entry;
            plan.points.add(new Point(new Vector3d(p.getDouble("x"), p.getDouble("y"), p.getDouble("z")),
                new Quaterniond(p.getDouble("qx"), p.getDouble("qy"), p.getDouble("qz"), p.getDouble("qw")).normalize(),
                p.getDouble("stop"), p.getBoolean("drop")));
        }
        return plan;
    }

    void save(MinecraftServer server, String name) throws IOException {
        ListTag list = new ListTag();
        for (Point point : points) {
            CompoundTag p = new CompoundTag();
            p.putDouble("x", point.position.x);
            p.putDouble("y", point.position.y);
            p.putDouble("z", point.position.z);
            p.putDouble("qx", point.orientation.x);
            p.putDouble("qy", point.orientation.y);
            p.putDouble("qz", point.orientation.z);
            p.putDouble("qw", point.orientation.w);
            p.putDouble("stop", point.stop);
            p.putBoolean("drop", point.drop);
            list.add(p);
        }
        CompoundTag tag = new CompoundTag();
        tag.putInt("version", 1);
        tag.putString("dimension", dimension);
        tag.put("points", list);
        Files.createDirectories(folder(server));
        NbtIo.writeCompressed(tag, folder(server).resolve(name + ".nbt"));
    }
}
