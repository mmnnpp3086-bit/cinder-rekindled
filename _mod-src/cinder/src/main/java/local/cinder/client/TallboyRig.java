package local.cinder.client;

/**
 * Walking of the Tallboy, without any Minecraft classes so the preview tool can run it too.
 * The two stilt tips are planted at fixed spots in the world and only move when a step is taken; the legs are then
 * solved backwards (hip, knee, ankle) from those spots, so nothing slides and stairs are really stepped on.
 * Runs per client, once per tick; {@link #pose} interpolates. Foot 0 is the right one, 1 the left one.
 */
public final class TallboyRig {
    /** Model pixels, as in tools/model.py: hip to knee, knee to ankle, ankle to tip. */
    public static final double THIGH = 40, SHIN = 34, BLADE = 24.3;
    /** Hip joint in the rider's own coordinates (vanilla humanoid, feet at y 24). */
    public static final double HIP_X = 9, HIP_Y = 12, HIP_Z = 1;
    /** Hip above the ground when standing: soles 5 blocks up plus the length of his own legs. */
    public static final double HIP_HEIGHT = 96.4;
    private static final double REACH = THIGH + SHIN - 0.6;
    /** How far a tip digs into the ground (blocks). */
    private static final double SINK = 0.04;
    /** Half the track width in blocks. */
    private static final double TRACK = 0.6;
    /** Ticks from the start of a stomp until it lands; the server deals its damage then. */
    public static final int STOMP_TICKS = 16;

    public interface World {
        /** Height of the ground at x, z, close to the given height. */
        double ground(double x, double z, double near);
        void lift(int foot, double x, double y, double z, boolean stomp);
        void land(int foot, double x, double y, double z, boolean stomp);
    }

    private static final class Foot {
        double x, y, z, ox, oy, oz, fx, fy, fz, tx, ty, tz, tilt, oTilt;
        /** Progress of the running step, negative while planted. */
        double t = -1;
        int dur;
        boolean stomp;

        /** How much this leg holds the hips down, 1 while planted; fades so they do not jump when it lifts or lands. */
        double hold = 1, oHold = 1;

        boolean planted() { return t < 0; }
        void rest() {
            oHold = hold;
            hold = t < 0 ? 1 : t < 0.4 ? 1 - smooth(t / 0.4) : smooth((t - 0.6) / 0.4);
            ox = x; oy = y; oz = z; oTilt = tilt;
        }
    }

    /** Angles for the model parts, radians, vanilla model directions. */
    public static final class Pose {
        /** Hip centre in model pixels, y down, ground at 0. */
        public double x, y, z, pitch, roll;
        public final double[] thigh = new double[2], thighRoll = new double[2], knee = new double[2], ankle = new double[2], ankleRoll = new double[2];
        public double tail, bell, recoil;
        /** Body thrown back by a hit (radians, negative = thrown forward) and to his left. */
        public double flinch, sway;
        /** Chains of the Tallboy Carrier's crate: back/forth and sideways, in his own coordinates. */
        public double cargoX, cargoZ;
    }

    private final Foot[] feet = {new Foot(), new Foot()};
    private boolean ready;
    private int last = 1, pause;
    private double vx, vz, px, pz;
    /** Height the body rests on, follows the entity softly up and down stairs. */
    private double base, oBase;
    /** Springs {value, previous value, speed}: drop of the hips, lean to the standing leg, forward pitch, coat tails, bell, recoil. */
    private final double[] drop = new double[3], lean = new double[3], pitch = new double[3], tail = new double[3], bell = new double[3], recoil = new double[3],
            flinch = new double[3], sway = new double[3], cargoX = new double[3], cargoZ = new double[3];

    private static void spring(double[] s, double target, double stiffness, double damping) {
        s[1] = s[0];
        s[2] = (s[2] + (target - s[0]) * stiffness) * damping;
        s[0] += s[2];
    }

    private static double lerp(double t, double a, double b) { return a + (b - a) * t; }
    private static double clamp(double v, double a, double b) { return v < a ? a : Math.min(v, b); }
    private static double smooth(double t) { t = clamp(t, 0, 1); return t * t * (3 - 2 * t); }
    private static double homeX(double x, double yaw, int i) { return x + Math.cos(yaw) * TRACK * (i == 0 ? -1 : 1); }
    private static double homeZ(double z, double yaw, int i) { return z + Math.sin(yaw) * TRACK * (i == 0 ? -1 : 1); }

    private void plant(int i, double x, double y, double z, double yaw, World world) {
        Foot f = feet[i];
        f.x = homeX(x, yaw, i);
        f.z = homeZ(z, yaw, i);
        f.y = world.ground(f.x, f.z, y) - SINK;
        f.t = -1;
        f.tilt = 0;
        f.rest();
    }

    /** yaw = body yaw in radians, Minecraft direction (0 looks to +z). */
    public void tick(double x, double y, double z, double yaw, World world) {
        if (!ready || Math.hypot(x - px, z - pz) > 3) {
            for (int i = 0; i < 2; i++) plant(i, x, y, z, yaw, world);
            px = x;
            pz = z;
            vx = vz = 0;
            base = y;
            ready = true;
        }
        oBase = base;
        base = clamp(lerp(0.16, base, y), y - 1.2, y + 1.2);
        double oldX = vx, oldZ = vz;
        vx = lerp(0.35, vx, x - px);
        vz = lerp(0.35, vz, z - pz);
        px = x;
        pz = z;
        double speed = Math.hypot(vx, vz);
        boolean moving = speed > 0.015;
        double dx = moving ? vx / speed : 0, dz = moving ? vz / speed : 0;
        for (Foot f : feet) f.rest();

        if (pause > 0) pause--;
        boolean busy = false;
        for (int i = 0; i < 2; i++) {
            if (feet[i].planted()) continue;
            busy = true;
            advance(i, yaw, speed, dx, dz, world);
        }
        if (!busy && pause == 0) {
            int next = -1;
            double worst = 0;
            for (int i = 0; i < 2; i++) {
                double ex = feet[i].x - homeX(x, yaw, i), ez = feet[i].z - homeZ(z, yaw, i);
                double off = moving ? -(ex * dx + ez * dz) + 0.5 * Math.abs(ex * dz - ez * dx) : Math.hypot(ex, ez);
                if (i != last) off += 0.35;                       // left, right, left
                if (off > worst) {
                    worst = off;
                    next = i;
                }
            }
            if (next >= 0 && worst > (moving ? 0.42 : 0.62)) {
                Foot f = feet[next];
                step(f, f.x, f.y + SINK, f.z, moving ? (int) clamp(1.3 / speed, 8, 15) : 12, false);
                aim(f, next, x, z, yaw, speed, dx, dz, world, y);
                world.lift(next, f.x, f.y, f.z, false);
            }
        }
        for (int i = 0; i < 2; i++) {
            Foot f = feet[i];
            if (!f.planted()) continue;
            if (Math.hypot(f.x - x, f.z - z) > 2.6 || Math.abs(f.y - y) > 3.2) {   // pushed or fell away from it
                plant(i, x, y, z, yaw, world);
            } else {                                                              // block under the tip broken or placed
                f.y += clamp(world.ground(f.x, f.z, y) - SINK - f.y, -0.35, 0.35);
            }
        }

        int air = !feet[0].planted() ? 0 : !feet[1].planted() ? 1 : -1;
        double lift = air < 0 ? 0 : Math.sin(Math.PI * clamp(feet[air].t, 0, 1));
        boolean stomp = air >= 0 && feet[air].stomp;
        spring(drop, lift * (stomp ? -2.6 : -0.6), 0.22, 0.72);
        spring(lean, air < 0 ? 0 : (air == 0 ? 1 : -1) * (0.35 + 0.65 * lift), 0.10, 0.70);
        spring(pitch, clamp(speed * 0.25, 0, 0.04) + (stomp ? (feet[air].t < 0.7 ? -0.10 : 0.16) : 0), 0.14, 0.74);
        spring(tail, clamp(speed * 2.2, 0, 0.4), 0.09, 0.86);
        spring(bell, 0, 0.16, 0.95);
        spring(recoil, 0, 0.30, 0.66);
        spring(flinch, 0, 0.20, 0.78);
        spring(sway, 0, 0.17, 0.80);
        double ax = vx - oldX, az = vz - oldZ;                 // the crate lags behind when he starts and swings on when he stops
        cargoX[2] += 0.35 * (az * Math.cos(yaw) - ax * Math.sin(yaw));
        cargoZ[2] -= 0.12 * (ax * Math.cos(yaw) + az * Math.sin(yaw));
        spring(cargoX, 0, 0.032, 0.955);
        spring(cargoZ, 0, 0.032, 0.94);
    }

    private static void step(Foot f, double tx, double ty, double tz, int dur, boolean stomp) {
        f.fx = f.x;
        f.fy = f.y;
        f.fz = f.z;
        f.tx = tx;
        f.ty = ty - SINK;
        f.tz = tz;
        f.t = 0;
        f.dur = dur;
        f.stomp = stomp;
    }

    /** Where the tip should land: far enough ahead that it is under the hip in the middle of its time on the ground. */
    private void aim(Foot f, int i, double x, double z, double yaw, double speed, double dx, double dz, World world, double near) {
        double ahead = speed * (1 - f.t) * f.dur + Math.min(1.05, speed * (f.dur + 6) / 2);
        f.tx = homeX(x, yaw, i) + dx * ahead;
        f.tz = homeZ(z, yaw, i) + dz * ahead;
        f.ty = world.ground(f.tx, f.tz, near) - SINK;
    }

    private void advance(int i, double yaw, double speed, double dx, double dz, World world) {
        Foot f = feet[i];
        f.t += 1.0 / f.dur;
        if (!f.stomp && f.t < 0.6) aim(f, i, px, pz, yaw, speed, dx, dz, world, f.fy);
        if (f.t >= 0.999) {
            f.x = f.tx;
            f.y = f.ty;
            f.z = f.tz;
            f.tilt = 0;
            f.t = -1;
            last = i;
            pause = f.stomp ? 8 : speed > 0.13 ? 1 : 3;
            drop[2] += f.stomp ? 4.2 : 1.3;
            pitch[2] += f.stomp ? 0.05 : 0.012;
            tail[2] += f.stomp ? 0.16 : 0.05;
            bell[2] += (i == 1 ? 0.30 : 0.14) * (f.stomp ? 1.6 : 1);
            cargoX[2] -= f.stomp ? 0.030 : 0.010;
            cargoZ[2] += (i == 0 ? 1 : -1) * (f.stomp ? 0.010 : 0.004);
            world.land(i, f.x, f.y + SINK, f.z, f.stomp);
            return;
        }
        double up, over;
        if (f.stomp) {      // knee high up, hang, then straight down
            over = smooth(f.t / 0.62);
            up = f.t < 0.55 ? smooth(f.t / 0.55) : f.t < 0.74 ? 1 : 1 - Math.pow((f.t - 0.74) / 0.26, 2);
            f.tilt = f.t < 0.74 ? 0.35 * smooth(f.t / 0.4) : 0.35 * (1 - (f.t - 0.74) / 0.26);
        } else {            // tip trails behind, swings to the front and stabs
            over = smooth(f.t / 0.86);
            up = f.t < 0.42 ? smooth(f.t / 0.42) : f.t < 0.6 ? 1 : 1 - Math.pow((f.t - 0.6) / 0.4, 2);
            f.tilt = f.t < 0.3 ? 0.55 * smooth(f.t / 0.3) : lerp(smooth((f.t - 0.3) / 0.45), 0.55, -0.22) * (f.t < 0.8 ? 1 : (1 - f.t) / 0.2);
        }
        double high = f.stomp ? 1.9 : 0.75 + Math.abs(f.ty - f.fy) * 0.35;
        f.x = lerp(over, f.fx, f.tx);
        f.z = lerp(over, f.fz, f.tz);
        // up a stair the height comes early, down a stair late
        f.y = lerp(f.ty > f.fy ? smooth(f.t / 0.5) : smooth((f.t - 0.35) / 0.65), f.fy, f.ty) + up * high;
    }

    /** The server started a stomp at this spot. */
    public void stomp(double x, double y, double z, World world) {
        if (!ready) return;
        int i = Math.hypot(feet[0].x - x, feet[0].z - z) <= Math.hypot(feet[1].x - x, feet[1].z - z) ? 0 : 1;
        Foot other = feet[1 - i];
        if (!other.planted()) {                                     // put the other one down first
            other.x = other.tx;
            other.y = other.ty;
            other.z = other.tz;
            other.t = -1;
            other.tilt = 0;
        }
        step(feet[i], x, y, z, STOMP_TICKS, true);
        world.lift(i, feet[i].x, feet[i].y, feet[i].z, true);
    }

    /** Shot fired, power 0 to 1. */
    public void kick(double power) {
        recoil[2] += 0.05 + 0.09 * power;
        tail[2] += 0.03 + 0.05 * power;
    }

    /** The rider was hit: ahead and left say where from (unit vector in his own directions). Body goes the other way, knees give in, stilts stay planted. */
    public void hit(double ahead, double left) {
        flinch[2] += 0.21 * ahead;
        sway[2] -= 0.17 * left;
        drop[2] += 2.6;
        tail[2] += 0.10;
        bell[2] += 0.22;
        cargoX[2] += 0.05 * ahead;
        cargoZ[2] += 0.015 * left;
    }

    public void ring(double power) {
        bell[2] += power;
    }

    /** Rz * Rx, vanilla model directions. */
    private static double[] rot(double[] v, double pitch, double roll) {
        double y = v[1] * Math.cos(pitch) - v[2] * Math.sin(pitch), z = v[1] * Math.sin(pitch) + v[2] * Math.cos(pitch);
        return new double[]{v[0] * Math.cos(roll) - y * Math.sin(roll), v[0] * Math.sin(roll) + y * Math.cos(roll), z};
    }

    private static double[] unrot(double[] v, double pitch, double roll) {
        double x = v[0] * Math.cos(roll) + v[1] * Math.sin(roll), y = -v[0] * Math.sin(roll) + v[1] * Math.cos(roll);
        return new double[]{x, y * Math.cos(pitch) + v[2] * Math.sin(pitch), -y * Math.sin(pitch) + v[2] * Math.cos(pitch)};
    }

    /** Pose for a renderer that stands at x, y, z and is turned by yaw (radians). */
    public Pose pose(double partial, double x, double y, double z, double yaw, Pose out) {
        double c = Math.cos(yaw), s = Math.sin(yaw), leanNow = lerp(partial, lean[1], lean[0]);
        double[][] ankle = new double[2][], hip = new double[2][];
        double[] tilt = new double[2];
        for (int i = 0; i < 2; i++) {
            Foot f = feet[i];
            if (!ready) {
                ankle[i] = new double[]{(i == 0 ? -16 : 16) * TRACK, 0, 0};
            } else {
                double wx = lerp(partial, f.ox, f.x) - x, wy = lerp(partial, f.oy, f.y) - y, wz = lerp(partial, f.oz, f.z) - z;
                tilt[i] = lerp(partial, f.oTilt, f.tilt);
                ankle[i] = new double[]{(wx * c + wz * s) * 16, -wy * 16, -(-wx * s + wz * c) * 16};
            }
            ankle[i][1] -= BLADE * Math.cos(tilt[i]);
            ankle[i][2] -= BLADE * Math.sin(tilt[i]);
        }
        double kick = lerp(partial, recoil[1], recoil[0]);
        out.flinch = lerp(partial, flinch[1], flinch[0]);
        out.sway = lerp(partial, sway[1], sway[0]);
        out.pitch = lerp(partial, pitch[1], pitch[0]) - kick * 0.8 - out.flinch;
        out.roll = leanNow * 0.055 + out.sway;
        out.x = leanNow * 2.2 + (ankle[0][0] + ankle[1][0]) * 0.12 + out.sway * 12;
        out.z = kick * 14 + out.flinch * 14;
        out.y = -HIP_HEIGHT + lerp(partial, drop[1], drop[0]) + (ready ? (y - lerp(partial, oBase, base)) * 16 : 0);
        for (int i = 0; i < 2; i++) hip[i] = rot(new double[]{i == 0 ? -HIP_X : HIP_X, 0, HIP_Z}, out.pitch, out.roll);
        for (int i = 0; i < 2; i++) {                            // hips never higher than a standing leg allows
            double hold = ready ? lerp(partial, feet[i].oHold, feet[i].hold) : 1;
            double h = Math.hypot(ankle[i][0] - out.x - hip[i][0], ankle[i][2] - out.z - hip[i][2]);
            out.y += hold * Math.max(0, ankle[i][1] - Math.sqrt(Math.max(0, REACH * REACH - h * h)) - hip[i][1] - out.y);
        }
        for (int i = 0; i < 2; i++) {
            double[] d = unrot(new double[]{ankle[i][0] - out.x - hip[i][0], ankle[i][1] - out.y - hip[i][1],
                    ankle[i][2] - out.z - hip[i][2]}, out.pitch, out.roll);
            double down = Math.max(1, d[1]), side = Math.atan2(-d[0], down), r = Math.hypot(d[0], down);
            double dist = clamp(Math.hypot(r, d[2]), 24, REACH);
            double a = Math.atan2(d[2], r) - Math.acos(clamp((THIGH * THIGH + dist * dist - SHIN * SHIN) / (2 * THIGH * dist), -1, 1));
            double b = Math.PI - Math.acos(clamp((THIGH * THIGH + SHIN * SHIN - dist * dist) / (2 * THIGH * SHIN), -1, 1));
            out.thigh[i] = a;
            out.thighRoll[i] = side;
            out.knee[i] = b;
            out.ankle[i] = tilt[i] - a - b - out.pitch;
            out.ankleRoll[i] = -side - out.roll;
        }
        out.tail = lerp(partial, tail[1], tail[0]);
        out.bell = lerp(partial, bell[1], bell[0]);
        out.recoil = kick;
        out.cargoX = clamp(lerp(partial, cargoX[1], cargoX[0]) - out.pitch, -0.45, 0.45);
        out.cargoZ = clamp(lerp(partial, cargoZ[1], cargoZ[0]) - out.roll, -0.045, 0.045); // stays between the stilts
        return out;
    }
}
