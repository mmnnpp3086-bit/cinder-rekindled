package local.shiprecorder;

import java.util.List;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** The curves that {@link FlightPlan} and {@link Mission} fly. */
final class PathMath {
    /** How much the ship leans into its acceleration, and the most it may lean (radians). */
    private static final double LEAN = 6.0, MAX_LEAN = Math.toRadians(14.0);
    /** Ticks over which the lean is averaged, so that it swings instead of snapping. */
    private static final int LEAN_WINDOW = 14;

    /** Centripetal Catmull-Rom spline through the points; at counts them from 0, 1.5 is halfway from the second to the third: no loops or overshoot between uneven points. */
    static Vector3d curve(List<Vector3d> points, double at) {
        int i = Math.min((int) at, points.size() - 2);
        double t = at - i;
        Vector3d p1 = points.get(i);
        Vector3d p2 = points.get(i + 1);
        Vector3d p0 = i > 0 ? points.get(i - 1) : new Vector3d(p1).mul(2.0).sub(p2);
        Vector3d p3 = i + 2 < points.size() ? points.get(i + 2) : new Vector3d(p2).mul(2.0).sub(p1);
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

    /** Tips the ship towards where it accelerates, like something that is held up by its own thrust. Stops stay level. */
    static void lean(List<Vector3d> positions, List<Quaterniond> orientations, List<Integer> stops, double strength) {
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
            // the window shrinks towards both ends and every stop, so that the ship stands there exactly as planned
            int half = Math.min(LEAN_WINDOW, Math.min(i, size - 1 - i));
            for (int stop : stops) {
                half = Math.min(half, Math.abs(i - stop));
            }
            if (half == 0) {
                continue;
            }
            double width = 2 * LEAN_WINDOW + 1;
            double ax = (x[i + half + 1] - x[i - half]) / width * LEAN * 4.0;
            double az = (z[i + half + 1] - z[i - half]) / width * LEAN * 4.0;
            double size2 = Math.sqrt(ax * ax + az * az);
            if (size2 > 1.0E-6) {
                double angle = strength * MAX_LEAN * Math.tanh(size2 / MAX_LEAN);
                orientations.get(i).premul(new Quaterniond().rotationAxis(angle, az / size2, 0.0, -ax / size2)).normalize();
            }
        }
    }

    /**
     * Slopes for a cubic Hermite curve through values at times, that never swings past the values (Fritsch-Carlson). The
     * curve starts and ends flat.
     */
    static double[] slopes(double[] times, double[] values) {
        double[] slopes = new double[values.length];
        for (int i = 1; i < values.length - 1; i++) {
            double h0 = times[i] - times[i - 1];
            double h1 = times[i + 1] - times[i];
            double d0 = (values[i] - values[i - 1]) / h0;
            double d1 = (values[i + 1] - values[i]) / h1;
            if (d0 * d1 > 0.0) {
                double w0 = 2.0 * h1 + h0;
                double w1 = h1 + 2.0 * h0;
                slopes[i] = (w0 + w1) / (w0 / d0 + w1 / d1);
            }
        }
        return slopes;
    }

    /** Cubic Hermite from a to b in the given duration, with slopes per time; t runs from 0 to 1. */
    static double hermite(double a, double b, double slopeA, double slopeB, double duration, double t) {
        double t2 = t * t;
        double t3 = t2 * t;
        return a * (2 * t3 - 3 * t2 + 1) + slopeA * duration * (t3 - 2 * t2 + t) + b * (-2 * t3 + 3 * t2) + slopeB * duration * (t3 - t2);
    }

    private PathMath() {
    }
}
