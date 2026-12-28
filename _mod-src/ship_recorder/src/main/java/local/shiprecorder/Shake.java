package local.shiprecorder;

import org.joml.Quaterniond;
import org.joml.Vector3d;

/** Vibration of a machine that flaps its wings: a slow bob, the beat of the wings and a fine rattle on top. */
final class Shake {
    /** Wing beats per second. */
    private static final double BEAT = 2.4;

    /** Shakes a pose around its own position. Strength 1 is a clearly visible, still walkable vibration. */
    static void apply(double seconds, double strength, Vector3d position, Quaterniond orientation) {
        if (strength <= 0.0) {
            return;
        }
        double beat = Math.sin(wave(seconds, BEAT));
        double x = 0.010 * Math.sin(wave(seconds, 7.3)) + 0.05 * Math.sin(wave(seconds, 0.31));
        double y = 0.055 * beat + 0.012 * Math.sin(wave(seconds, 8.7)) + 0.10 * Math.sin(wave(seconds, 0.23));
        double z = 0.010 * Math.sin(wave(seconds, 6.1) + 1.0) + 0.05 * Math.sin(wave(seconds, 0.27) + 2.0);
        double pitch = 0.45 * Math.sin(wave(seconds, BEAT) + 1.2) + 0.10 * Math.sin(wave(seconds, 7.9)) + 0.5 * Math.sin(wave(seconds, 0.29));
        double roll = 0.16 * Math.sin(wave(seconds, 6.7) + 0.5) + 0.7 * Math.sin(wave(seconds, 0.21) + 1.5);
        position.add(x * strength, y * strength, z * strength);
        orientation.rotateX(Math.toRadians(pitch * strength)).rotateZ(Math.toRadians(roll * strength));
    }

    private static double wave(double seconds, double frequency) {
        return seconds * frequency * 2.0 * Math.PI;
    }

    private Shake() {
    }
}
