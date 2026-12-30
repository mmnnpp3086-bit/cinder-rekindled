package local.shiprecorder;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/**
 * A whole visit of a ship: it appears, flies through points without stopping, does something at some of them and goes
 * home after the last one. Read from data/&lt;namespace&gt;/ship_missions/&lt;name&gt;.json, so a datapack can change it.
 *
 * @param ship the ship that flies it
 * @param shakeSpeed blocks per second from which on the vibration is full, 0 to take it from the top speed
 * @param scroll whether the Special Order Scroll may call it
 * @param squad how many rope down from every winch
 * @param squadInterval ticks between two of them
 */
record Mission(String name, UUID ship, String dimension, double shake, double shakeSpeed, boolean scroll, int squad, int squadInterval, List<Guard> guards, List<Point> points) {
    /** Part of the usual lean into curves; the given angles already have some of it. */
    private static final double LEAN = 0.5;
    /** Usual ticks between two of the squad on one rope, so that four of them are down within ten seconds from 50 blocks up. */
    private static final int TICKS_BETWEEN = 18;
    private static final int SAMPLES_PER_LEG = 200;
    private static final Set<String> ACTIONS = Set.of("guards", "alarm", "drop", "wait_for_squad", "remove_guards");

    /** Stands in the middle between two floor blocks of the ship and looks along x, z in its coordinates. */
    record Guard(BlockPos floorA, BlockPos floorB, Vec3 look) {
    }

    /** @param speed blocks per second here; @param seconds how long the way to here takes, 0 to let the speeds decide;
     * @param shake part of the usual vibration on the way to here */
    record Point(String name, Vector3d position, double yaw, double pitch, double roll, double speed, double seconds, double shake, Set<String> actions) {
    }

    /** The poses for every tick, and the tick at which each point is reached. */
    record Flight(Route route, int[] arrivals) {
    }

    static List<String> list(MinecraftServer server) {
        return server.getResourceManager().listResources("ship_missions", id -> id.getPath().endsWith(".json")).keySet().stream()
            .map(id -> id.getPath().substring("ship_missions/".length(), id.getPath().length() - ".json".length())).distinct().sorted().toList();
    }

    /** @return null if there is none with this name */
    static Mission load(MinecraftServer server, String name) throws IOException {
        var found = server.getResourceManager().listResources("ship_missions", id -> id.getPath().equals("ship_missions/" + name + ".json"));
        if (found.isEmpty()) {
            return null;
        }
        try (Reader reader = found.values().iterator().next().openAsReader()) {
            return parse(name, JsonParser.parseReader(reader).getAsJsonObject());
        } catch (RuntimeException e) {
            throw new IOException("Mission " + name + " is broken: " + e.getMessage(), e);
        }
    }

    private static Mission parse(String name, JsonObject json) {
        List<Guard> guards = new ArrayList<>();
        for (JsonElement element : GsonHelper.getAsJsonArray(json, "guards", new JsonArray())) {
            JsonObject guard = element.getAsJsonObject();
            JsonArray between = guard.getAsJsonArray("between");
            JsonArray look = guard.getAsJsonArray("look");
            guards.add(new Guard(block(between.get(0)), block(between.get(1)), new Vec3(look.get(0).getAsDouble(), 0.0, look.get(1).getAsDouble())));
        }
        List<Point> points = new ArrayList<>();
        for (JsonElement element : json.getAsJsonArray("points")) {
            JsonObject p = element.getAsJsonObject();
            JsonArray pos = p.getAsJsonArray("pos");
            Set<String> actions = StreamSupport.stream(GsonHelper.getAsJsonArray(p, "do", new JsonArray()).spliterator(), false)
                .map(JsonElement::getAsString).collect(Collectors.toSet());
            if (!ACTIONS.containsAll(actions)) {
                throw new IllegalArgumentException("unknown action in " + actions);
            }
            points.add(new Point(GsonHelper.getAsString(p, "name", ""), new Vector3d(pos.get(0).getAsDouble(), pos.get(1).getAsDouble(), pos.get(2).getAsDouble()),
                GsonHelper.getAsDouble(p, "yaw"), GsonHelper.getAsDouble(p, "pitch", 0.0), GsonHelper.getAsDouble(p, "roll", 0.0),
                Math.max(0.5, GsonHelper.getAsDouble(p, "speed")), GsonHelper.getAsDouble(p, "seconds", 0.0),
                GsonHelper.getAsDouble(p, "shake", 1.0), actions));
        }
        if (points.size() < 2) {
            throw new IllegalArgumentException("at least two points are needed");
        }
        return new Mission(name, UUID.fromString(GsonHelper.getAsString(json, "ship")), GsonHelper.getAsString(json, "dimension", "minecraft:overworld"),
            GsonHelper.getAsDouble(json, "shake", 1.0), GsonHelper.getAsDouble(json, "shake_speed", 0.0), GsonHelper.getAsBoolean(json, "scroll", true),
            Mth.clamp(GsonHelper.getAsInt(json, "squad", 4), 1, RappelWinchBlockEntity.MAX_SQUAD),
            Math.max(1, GsonHelper.getAsInt(json, "squad_interval", TICKS_BETWEEN)), guards, points);
    }

    private static BlockPos block(JsonElement element) {
        JsonArray a = element.getAsJsonArray();
        return new BlockPos(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt());
    }

    /**
     * Between two points the speed changes evenly from one to the other. The angles turn evenly over the whole flight
     * instead of stopping at every point.
     */
    Flight fly() {
        int count = points.size();
        List<Vector3d> path = points.stream().map(Point::position).toList();
        double[][] lengths = new double[count - 1][SAMPLES_PER_LEG + 1];
        int[] arrivals = new int[count];
        double[] times = new double[count];
        double[][] angles = new double[3][count];
        for (int i = 0; i < count; i++) {
            Point point = points.get(i);
            angles[0][i] = point.yaw;
            angles[1][i] = point.pitch;
            angles[2][i] = point.roll;
            if (i == 0) {
                continue;
            }
            for (double[] angle : angles) {
                angle[i] = angle[i - 1] + Mth.wrapDegrees(angle[i] - angle[i - 1]);
            }
            double[] length = lengths[i - 1];
            Vector3d previous = path.get(i - 1);
            for (int k = 1; k <= SAMPLES_PER_LEG; k++) {
                Vector3d next = PathMath.curve(path, i - 1 + (double) k / SAMPLES_PER_LEG);
                length[k] = length[k - 1] + next.distance(previous);
                previous = next;
            }
            double seconds = point.seconds > 0.0 ? point.seconds : 2.0 * length[SAMPLES_PER_LEG] / (points.get(i - 1).speed + point.speed);
            arrivals[i] = arrivals[i - 1] + Math.max(1, (int) Math.round(seconds * 20.0));
            times[i] = arrivals[i];
        }
        double[][] slopes = new double[3][];
        for (int a = 0; a < 3; a++) {
            slopes[a] = PathMath.slopes(times, angles[a]);
        }

        List<Vector3d> positions = new ArrayList<>();
        List<Quaterniond> orientations = new ArrayList<>();
        for (int leg = 0; leg < count - 1; leg++) {
            double[] length = lengths[leg];
            double total = length[SAMPLES_PER_LEG];
            int ticks = arrivals[leg + 1] - arrivals[leg];
            int sample = 0;
            for (int tick = leg == 0 ? 0 : 1; tick <= ticks; tick++) {
                double t = (double) tick / ticks;
                double distance = Mth.clamp(PathMath.hermite(0.0, total, points.get(leg).speed / 20.0, points.get(leg + 1).speed / 20.0, ticks, t), 0.0, total);
                while (sample < SAMPLES_PER_LEG - 1 && length[sample + 1] < distance) {
                    sample++;
                }
                double step = length[sample + 1] - length[sample];
                positions.add(PathMath.curve(path, leg + (sample + (step < 1.0E-9 ? 1.0 : Mth.clamp((distance - length[sample]) / step, 0.0, 1.0))) / SAMPLES_PER_LEG));
                double[] at = new double[3];
                for (int a = 0; a < 3; a++) {
                    at[a] = PathMath.hermite(angles[a][leg], angles[a][leg + 1], slopes[a][leg], slopes[a][leg + 1], ticks, t);
                }
                orientations.add(ShipPlanCommand.orientation(at[0], at[1], at[2]));
            }
        }
        PathMath.lean(positions, orientations, List.of(), LEAN);
        double[] data = new double[positions.size() * Route.STRIDE];
        for (int i = 0; i < positions.size(); i++) {
            Route.write(data, i, positions.get(i), orientations.get(i));
        }
        return new Flight(new Route(dimension, data, List.of()), arrivals);
    }
}
