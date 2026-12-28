package local.shiprecorder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** A flight, recorded or calculated by a {@link FlightPlan}: one pose (x, y, z, qx, qy, qz, qw) per server tick. */
public record Route(String dimension, double[] data, List<Stop> stops) {
    public static final int STRIDE = 7;

    /** The ship waits at this pose; with drop until its squad has roped down. */
    public record Stop(int index, double seconds, boolean drop) {
    }

    public int size() {
        return data.length / STRIDE;
    }

    public Vector3d position(int index, Vector3d dest) {
        int i = index * STRIDE;
        return dest.set(data[i], data[i + 1], data[i + 2]);
    }

    public Quaterniond orientation(int index, Quaterniond dest) {
        int i = index * STRIDE;
        return dest.set(data[i + 3], data[i + 4], data[i + 5], data[i + 6]);
    }

    /** Blocks per tick at this time. */
    double speed(double time) {
        int from = (int) Math.max(0.0, Math.min(time, size() - 2));
        return size() < 2 ? 0.0 : position(from, new Vector3d()).distance(position(from + 1, new Vector3d()));
    }

    double topSpeed() {
        double top = 0.0;
        for (int i = 0; i < size() - 1; i++) {
            top = Math.max(top, speed(i));
        }
        return top;
    }

    /** Pose at a fractional tick, clamped to the ends of the route. */
    public void sample(double time, Vector3d position, Quaterniond orientation) {
        double clamped = Math.max(0.0, Math.min(time, size() - 1));
        int from = (int) clamped;
        int to = Math.min(from + 1, size() - 1);
        double frac = clamped - from;
        position(from, position).lerp(position(to, new Vector3d()), frac);
        orientation(from, orientation).slerp(orientation(to, new Quaterniond()), frac).normalize();
    }

    /**
     * Same route plus a stretch that leads from its end back to its start, so that a loop has no jump.
     *
     * @param speed blocks per tick on the way back
     */
    public Route closed(double speed) {
        int last = size() - 1;
        Vector3d end = position(last, new Vector3d());
        Vector3d start = position(0, new Vector3d());
        Quaterniond endRot = orientation(last, new Quaterniond());
        Quaterniond startRot = orientation(0, new Quaterniond());
        double angle = 2.0 * Math.acos(Math.min(1.0, Math.abs(endRot.dot(startRot))));
        int extra = (int) Math.ceil(Math.max(end.distance(start) / speed, angle / Math.toRadians(1.5)));
        if (extra == 0) {
            return this;
        }
        double[] out = Arrays.copyOf(data, data.length + extra * STRIDE);
        for (int i = 1; i <= extra; i++) {
            double t = (double) i / extra;
            double eased = t * t * (3.0 - 2.0 * t);
            write(out, last + i, end.lerp(start, eased, new Vector3d()), endRot.slerp(startRot, eased, new Quaterniond()));
        }
        return new Route(dimension, out, stops);
    }

    /** Moves and turns the whole route so that it starts at the given pose. */
    public Route startingAt(Vector3d position, Quaterniond orientation) {
        Vector3d origin = position(0, new Vector3d());
        Quaterniond turn = new Quaterniond(orientation).mul(orientation(0, new Quaterniond()).conjugate());
        double[] out = new double[data.length];
        Vector3d p = new Vector3d();
        Quaterniond q = new Quaterniond();
        for (int i = 0; i < size(); i++) {
            turn.transform(position(i, p).sub(origin)).add(position);
            write(out, i, p, turn.mul(orientation(i, q), q).normalize());
        }
        return new Route(dimension, out, stops);
    }

    static void write(double[] out, int index, Vector3d p, Quaterniond q) {
        int i = index * STRIDE;
        out[i] = p.x;
        out[i + 1] = p.y;
        out[i + 2] = p.z;
        out[i + 3] = q.x;
        out[i + 4] = q.y;
        out[i + 5] = q.z;
        out[i + 6] = q.w;
    }

    private static Path folder(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("ship_routes");
    }

    private static Path file(MinecraftServer server, String name) {
        return folder(server).resolve(name + ".nbt");
    }

    public static boolean isValidName(String name) {
        return name.matches("[A-Za-z0-9_-]{1,64}");
    }

    public static List<String> list(MinecraftServer server) {
        Path folder = folder(server);
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(folder)) {
            return files.map(p -> p.getFileName().toString())
                .filter(n -> n.endsWith(".nbt"))
                .map(n -> n.substring(0, n.length() - 4))
                .sorted()
                .toList();
        } catch (IOException e) {
            ShipRecorder.LOGGER.error("Could not list ship routes", e);
            return List.of();
        }
    }

    public static boolean exists(MinecraftServer server, String name) {
        return isValidName(name) && Files.isRegularFile(file(server, name));
    }

    public static void delete(MinecraftServer server, String name) throws IOException {
        Files.deleteIfExists(file(server, name));
    }

    public static Route load(MinecraftServer server, String name) throws IOException {
        CompoundTag tag = NbtIo.readCompressed(file(server, name), NbtAccounter.create(64L * 1024 * 1024));
        long[] bits = tag.getLongArray("poses");
        if (bits.length < STRIDE || bits.length % STRIDE != 0) {
            throw new IOException("Broken ship route " + name);
        }
        double[] data = new double[bits.length];
        for (int i = 0; i < bits.length; i++) {
            data[i] = Double.longBitsToDouble(bits[i]);
        }
        return new Route(tag.getString("dimension"), data, List.of());
    }

    public void save(MinecraftServer server, String name) throws IOException {
        long[] bits = new long[data.length];
        for (int i = 0; i < bits.length; i++) {
            bits[i] = Double.doubleToRawLongBits(data[i]);
        }
        CompoundTag tag = new CompoundTag();
        tag.putInt("version", 1);
        tag.putString("dimension", dimension);
        tag.putLongArray("poses", bits);
        Files.createDirectories(folder(server));
        NbtIo.writeCompressed(tag, file(server, name));
    }
}
