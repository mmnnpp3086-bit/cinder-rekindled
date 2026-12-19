package local.cinder;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.patryk3211.powergrid.electricity.wire.CurveParameters;
import org.patryk3211.powergrid.electricity.wire.HangingWireEntity;

import java.util.List;

/**
 * World-space view of a Power Grid hanging wire (a catenary). Local coordinate x runs horizontally from
 * -half (terminal 1) to +half (terminal 2); the height above terminal 1 is {@link CurveParameters#apply}.
 * Only loaded when Power Grid is installed.
 */
public record WireCurve(HangingWireEntity wire, Vec3 origin, Vec3 normal, double half, CurveParameters params) {
    public static final ResourceLocation IRON_WIRE = ResourceLocation.fromNamespaceAndPath("powergrid", "iron_wire");

    /** Null when the wire is not a slidable iron wire (other material, vertical, not yet resolved, broken). */
    public static WireCurve of(HangingWireEntity wire) {
        if (wire == null || wire.isRemoved()) return null;
        CurveParameters p = wire.curveParams;
        Vec3 t1 = wire.terminalPos1, t2 = wire.terminalPos2;
        if (p == null || !p.valid || p.isVertical() || t1 == null || t2 == null) return null;
        if (!IRON_WIRE.equals(BuiltInRegistries.ITEM.getKey(wire.getItem()))) return null;
        double half = p.getCurveSpan() / 2.0;
        if (!(half > 0.05)) return null;
        Vec3 origin = new Vec3((t1.x + t2.x) * 0.5, t1.y, (t1.z + t2.z) * 0.5);
        return new WireCurve(wire, origin, p.getNormal(), half, p);
    }

    public Vec3 point(double x) {
        return origin.add(normal.x * x, params.apply(x), normal.z * x);
    }

    /** dy/dx of the curve. */
    public double slope(double x) {
        double h = 0.01;
        return (params.apply(x + h) - params.apply(x - h)) / (2 * h);
    }

    /** Unit tangent in world space, pointing towards +x (terminal 2). */
    public Vec3 tangent(double x) {
        double m = slope(x);
        double inv = 1.0 / Math.sqrt(1.0 + m * m);
        return new Vec3(normal.x * inv, m * inv, normal.z * inv);
    }

    /** Local x of the point on the curve closest to {@code pos} (sampled). */
    public double closestX(Vec3 pos) {
        double bestX = 0, best = Double.MAX_VALUE;
        for (double x = -half; x <= half; x += 0.1) {
            double d = point(x).distanceToSqr(pos);
            if (d < best) { best = d; bestX = x; }
        }
        return bestX;
    }

    /**
     * Hanging wires that pass horizontally within {@code radius} of {@code center}. A wire entity sits at the
     * midpoint of its span (iron wire may be 128 blocks long here), and entity lookup only scans the chunk sections
     * around the query box, so a small box around the player misses long wires: search wide, then filter by the
     * wire's span line ourselves (its server-side bounding box also ignores the sag).
     */
    public static List<HangingWireEntity> wiresNear(Level level, Vec3 center, double radius) {
        AABB search = new AABB(center, center).inflate(SEARCH_RADIUS + radius);
        return level.getEntitiesOfClass(HangingWireEntity.class, search, w -> {
            Vec3 a = w.terminalPos1, b = w.terminalPos2;
            if (a == null || b == null) return false;
            double abx = b.x - a.x, abz = b.z - a.z;
            double len2 = abx * abx + abz * abz;
            double t = len2 < 1e-6 ? 0 : ((center.x - a.x) * abx + (center.z - a.z) * abz) / len2;
            t = Math.max(0, Math.min(1, t));
            double dx = a.x + abx * t - center.x, dz = a.z + abz * t - center.z;
            return dx * dx + dz * dz <= radius * radius;
        });
    }

    /** Half the longest iron wire (config powergrid_longer_wires: iron_wire = 128) plus margin. */
    private static final double SEARCH_RADIUS = 72;
}
