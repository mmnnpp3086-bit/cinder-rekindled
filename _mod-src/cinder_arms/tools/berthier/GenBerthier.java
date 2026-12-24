import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/**
 * Generates geo + texture of three guns: Berthier, Chauchat, Berthier Chauchat (the Berthier with the half-moon magazine of the Chauchat).
 * Style of Iron's musket and blunderbuss: few boxes, about one pixel per unit, round parts are boxes turned by 45 degrees, thin parts flat drawings.
 * The Berthier has the size, bore height (1.75) and hand positions of the Vetterli.
 * Usage (from _mod-src/cinder_arms): java tools/berthier/GenBerthier.java src/main/resources/assets/cinder_arms
 *
 * Units: z runs from the muzzle to the butt, -x is the right side of the gun. Every painted face has its own piece of texture:
 * sides: a string runs from the muzzle end to the butt end, rows from top to bottom;
 * up/down: the same string direction, rows from the right to the left side of the gun;
 * front/back: strings run from the right to the left side, rows from top to bottom. Faces without paint do not exist.
 */
public class GenBerthier {
    static final Map<Character, Integer> PAL = new HashMap<>();
    static {
        String[] p = {
            // walnut of the Berthier
            "a27130b", "b391d11", "c4b2818", "d5e341f", "e714128", "f845033",
            // steel (musket), 0 = bore
            "0050505", "1282629", "23b3a3b", "3504f50", "4595d5f", "56e7174", "6868b90", "7a3a8ad", "8bcc0c3",
            // brass, copper
            "x73582f", "yae8446", "zd79d46", "ua5636",
            // worn sheet metal of the Chauchat
            "A4b4a4d", "B5f5e61", "C757577", "D8b8b8d", "E9d9d9f", "Faeaeb0",
            // blackened magazine, W = open window
            "W141315", "K232224", "L302f31", "M3e3d3f", "N4e4d4f", "O626163",
            // worn pale stock
            "g3b3226", "h4e4333", "i615541", "j736650", "k857860",
            // dark pistol grip, brown front grip
            "l211613", "m2f211c", "n3e2c25", "o4e3930", "p3b2414", "q51331d", "r5e3d25",
            // tape, cloth
            "s1f2a47", "t2c3b62", "v3b4d7a", "w2b2b36", "X3b3c49"};
        for (String s : p) PAL.put(s.charAt(0), 0xff000000 | Integer.parseInt(s.equals("ua5636") ? "8a5636" : s.substring(1), 16));
        PAL.put('.', 0);
    }
    static final int TEX = 128;

    static class Cube {
        double[] o, s, pivot, rot;
        Map<Character, String[]> faces = new LinkedHashMap<>();
        Map<Character, int[]> uv = new HashMap<>();
        Cube(double x0, double y0, double z0, double x1, double y1, double z1) {
            if (x1 <= x0 || y1 <= y0 || z1 <= z0) throw new IllegalStateException("cube corners at " + x0 + " " + y0 + " " + z0);
            o = new double[]{x0, y0, z0}; s = new double[]{x1 - x0, y1 - y0, z1 - z0};
        }
        Cube rot(double px, double py, double pz, double rx, double ry, double rz) { pivot = new double[]{px,py,pz}; rot = new double[]{rx,ry,rz}; return this; }
        /** faces: letters out of E(right) W(left) U D N(front) S(back) */
        Cube p(String f, String... rows) { for (char c : f.toCharArray()) faces.put(c, rows); return this; }
    }
    static Cube box(double x0, double x1, double y0, double y1, double z0, double z1) { return new Cube(x0, y0, z0, x1, y1, z1); }
    /** symmetric box */
    static Cube mid(double w, double y0, double y1, double z0, double z1) { return new Cube(-w / 2, y0, z0, w / 2, y1, z1); }
    /** Flat pixel drawing like on Iron's guns: exactly one pixel per unit, seen from both sides, '.' = transparent. */
    static Cube flat(double x, double y, double z, String... rows) { return new Cube(x - 0.001, y, z, x + 0.001, y + rows.length, z + rows[0].length()).p("EW", rows); }
    /** Beam whose upper edge runs from (z0, y0) to (z1, y1), thick downwards. */
    static Cube beam(double w, double thick, double z0, double y0, double z1, double y1) {
        return mid(w, y0 - thick, y0, z0, z0 + Math.hypot(z1 - z0, y1 - y0)).rot(0, y0, z0, Math.toDegrees(Math.atan2(y1 - y0, z1 - z0)), 0, 0);
    }
    /** Beam whose lower edge runs from (z0, y0) to (z1, y1), thick upwards. */
    static Cube under(double w, double thick, double z0, double y0, double z1, double y1) {
        return mid(w, y0, y0 + thick, z0, z0 + Math.hypot(z1 - z0, y1 - y0)).rot(0, y0, z0, Math.toDegrees(Math.atan2(y1 - y0, z1 - z0)), 0, 0);
    }
    /** Tube along z: a box turned by 45 degrees; shades from bright to dark: up right / up left, down left / right. */
    static Cube tube(double y, double d, double z0, double z1, String up, String down) {
        return mid(d, y - d / 2, y + d / 2, z0, z1).rot(0, y, 0, 0, 0, 45).p("E", up).p("U", up).p("W", down).p("D", down);
    }
    static Cube plain(Cube c, String side, String up, String down) { return c.p("EWNS", side).p("U", up).p("D", down); }

    record Bone(String name, String parent, double[] pivot, double[] rot, List<Cube> cubes) {}
    static final List<Bone> BONES = new ArrayList<>();
    static void bone(String n, String parent, double[] piv, double[] rot, Cube... c) { BONES.add(new Bone(n, parent, piv, rot, List.of(c))); }
    static double[] v(double a, double b, double c) { return new double[]{a,b,c}; }
    static Cube[] all(Object... parts) {
        List<Cube> l = new ArrayList<>();
        for (Object o : parts) if (o instanceof Cube c) l.add(c); else for (Cube c : (Cube[]) o) l.add(c);
        return l.toArray(new Cube[0]);
    }
    static void base() {
        bone("root", null, v(0, 2.45, 1.075), null);
        bone("right_arm", "root", v(0,0,0), null);
        bone("left_arm", "root", v(0,0,0), null);
    }

    static final double BORE = 1.75;

    // ------------------------------------------------------------------ half-moon magazine, the same on both guns

    static final double R = 5.5, IN = 2.2, MAG_W = 1.7;
    static final int SEG = 8;
    /** Half ring below (y, z), eight boxes around the centre: rim, groove, sheet with two curved windows (thin struts inside), inner band. */
    static Cube[] halfMoon(double y, double z, boolean tape) {
        List<Cube> l = new ArrayList<>();
        double step = 180.0 / SEG, half = R * Math.tan(Math.toRadians(step / 2));
        for (int i = 0; i < SEG; i++) {
            double a = -90 + step * (i + 0.5); // -90 = towards the muzzle
            double w = MAG_W + (i % 2 == 0 ? 0 : 0.05); // neighbours overlap near the centre, never in the same plane
            String in = "NN", sheet = "MM", rim = i % 3 == 1 ? "NO" : "NN";
            Cube c = mid(w, y - R, y - IN, z - half, z + half).rot(0, y, z, -a, 0, 0);
            c.p("EW", in, sheet, "LL", rim).p("D", i % 2 == 0 ? "MN" : "NM", "MM").p("U", "LL", "KL");
            c.p("N", "N", "M", "L", "N").p("S", "M", "M", "L", "N");
            l.add(c);
        }
        // one curved window on each side of the rib: narrow dark pieces that follow the round, thin bright struts between them
        for (int side = -1; side <= 1; side += 2) for (int i = 0; i < 4; i++) {
            double w = MAG_W + 0.11 + i % 2 * 0.02;
            l.add(mid(w, y - 4.55, y - 3.25, z - 0.46, z + 0.46).rot(0, y, z, side * (20 + 13 * i), 0, 0).p("EW", i == 3 ? "WWWW" : side < 0 ? "WWWO" : "OWWW"));
        }
        // the rib in the middle
        l.add(mid(MAG_W + 0.25, y - R - 0.05, y - IN + 0.05, z - 0.3, z + 0.3).p("EW", "O", "N", "N", "O").p("D", "O").p("NS", "NN", "MM", "MM", "NN").p("U", "N"));
        if (tape) l.add(mid(MAG_W + 0.3, y - R - 0.08, y - IN - 0.6, z - half, z + half * 0.9).rot(0, y, z, step * 0.55 - 90, 0, 0)
            .p("E", "tv", "vt", "st").p("W", "vt", "tv", "ts").p("D", "tv", "vt").p("U", "s").p("NS", "t", "v", "t"));
        return l.toArray(new Cube[0]);
    }

    // ------------------------------------------------------------------ Berthier

    static void berthier(boolean moon) {
        base();
        List<Cube> gun = new ArrayList<>(List.of(
            // barrel, free in front, on top of the wood behind the nose cap
            tube(BORE, 1.5, -30, -9, "554445455444344444433", "433334333333233333322").p("NS", "00", "00"),
            mid(0.35, 2.35, 3.15, -29.3, -28.5).rot(0, 2.75, -28.9, 45, 0, 0).p("EWNSUD", "6"),
            // cleaning rod with a brass tip
            mid(0.6, 0.1, 0.7, -28.4, -25).p("EW", "y554").p("U", "z665").p("D", "x333").p("NS", "y"),
            // nose cap and rear band go around wood and barrel
            mid(2.4, -0.1, 1.8, -25.4, -24.4).p("EW", "6", "4").p("U", "5").p("D", "3").p("NS", "55", "44"),
            tube(BORE, 1.75, -25.4, -24.4, "6", "4").p("NS", "5"),
            mid(2.5, -0.35, 1.8, -17.6, -16.6).p("EW", "5", "3").p("U", "4").p("D", "2").p("NS", "44", "33"),
            tube(BORE, 1.75, -17.6, -16.6, "5", "4").p("NS", "4"),
            // full stock, thin in front
            mid(2.1, 0, 1.75, -24.4, -17).p("EW", "deeeeddd", "ccddcccc").p("U", "ddddcccc").p("D", "bbcccbbb").p("NS", "d", "c"),
            // around the receiver: flat finger groove, bright screw above the magazine
            mid(2.3, -0.2, 1.7, -17, 0.4).p("EW", "eeeddddeeeffeeeed", "dbbbbcddd5deeeddc").p("U", "cccccccccdddddddd").p("D", "b").p("N", "d", "c").p("S", "c", "b"),
            // belly: gets deeper towards the trigger guard
            under(2.26, 1.7, -17, -0.2, 1.4, -1.95).p("EW", "ddddddeeedddeeeddd", "ccccccdddccccccddc").p("D", "bbbcccbbbbcccbbbbb").p("NS", "c", "b"),
            // rear sight: low base with its leaf
            mid(1, 2.3, 3.1, -15, -12.4).p("EW", "554").p("U", "676").p("D", "3").p("N", "5").p("S", "4"),
            // receiver: ring in front, open port, dark well
            tube(BORE, 2.05, -10.2, -6.6, "4554", "3443").p("NS", "4", "3"),
            mid(2.2, 1.6, 2.0, -6.7, -3.2).p("EW", "4554").p("U", "4114", "4114", "4114").p("NS", "4"),
            // trigger and round guard, flat
            flat(0, -4.2, -2.6, "4...4", "4...4", ".444."),
            mid(0.3, -3.1, -1.4, -0.6, -0.2).rot(0, -1.6, -0.4, -12, 0, 0).p("EWNS", "5").p("D", "4")));
        if (!moon) {
            // flat steel floor of the clip magazine, a little below the wood
            gun.add(under(1.4, 0.9, -8, -1.3, -2.6, -1.9).p("EW", "333332").p("D", "221122").p("N", "3").p("S", "2"));
        }
        // slim wrist, bright screw at its beginning
        gun.add(beam(2.05, 2.8, -0.2, 1.65, 6.9, -0.8).p("EW", "edeeeddd", "d5deeedd", "cccddccc").p("U", "dddccccc").p("D", "bbbbbbbb").p("NS", "c", "c", "b"));
        gun.add(mid(2.2, -1.6, 0.8, 0.3, 1.7).p("EW", "ee", "ed", "dc").p("U", "d").p("D", "b").p("S", "c"));
        gun.add(beam(1.2, 0.4, -0.3, 1.9, 4, 0.4).p("EW", "4").p("U", "5443").p("NS", "4"));
        // butt: step up behind the wrist, straight comb, belly line down to the toe, slanted end
        gun.add(beam(2.12, 3, 5.7, -0.05, 16.4, -2.2).p("EW", "deeeffeeed", "ddeeefffee", "cddddeeeed").p("U", "deeddeeedd").p("D", "b").p("NS", "d", "d", "c"));
        gun.add(under(2.08, 2.7, 1, -1.9, 15, -7).p("EW", "cdddddeeeeeeddd", "ccdddddddeeeddd", "bbcccccccccdccc").p("D", "bbbcccbbbbcccbb").p("NS", "c", "c", "b"));
        double tilt = -Math.toDegrees(Math.atan2(1.4, 4.85));
        gun.add(mid(2.2, -7.1, -1.95, 15, 15.7).rot(0, -7.1, 15, tilt, 0, 0).p("EW", "5", "4", "4", "3", "3").p("U", "6").p("D", "2").p("N", "4").p("S", "56", "45", "45", "54", "44"));
        bone("gun", "root", v(0, 1.5, 1), null, gun.toArray(new Cube[0]));

        // bolt, bright steel: turns around the bore axis, slides back 4.5 units
        bone("bolt", "gun", v(0, BORE, -3), null,
            mid(1.3, BORE - 0.65, BORE + 0.65, -8.6, -4).p("EW", "76676").p("U", "78777").p("D", "4").p("N", "4").p("S", "4"),
            tube(BORE, 1.7, -4.2, 0.1, "7667", "5445").p("NS", "6"),
            tube(BORE, 1.95, -4, -3, "7", "5").p("NS", "6"),
            tube(BORE, 1.2, 0.1, 1.1, "7", "5").p("NS", "7"));
        bone("bolt_handle", "bolt", v(-1.2, BORE, -3.5), v(0, 0, 0),
            box(-1.75, -1.2, -0.7, 2, -3.8, -3.2).p("EW", "7", "7", "6").p("NS", "6", "6", "5").p("U", "7").p("D", "4"),
            box(-2, -0.95, -1.5, -0.5, -4, -3).p("EW", "7").p("NS", "6").p("U", "8").p("D", "5"));

        if (moon) {
            bone("magazine", "gun", v(0, -0.7, -8.3), v(-5.6, 0, 0), halfMoon(-0.75, -8.3, false));
        } else {
            // clip with three rounds, goes into the magazine as a whole; hidden unless the hand holds it (BerthierClipAdjuster)
            bone("clip", "gun", v(0, 2.2, -5), null,
                mid(0.8, 1.7, 3.9, -5.2, -4).p("EW", "44", "33").p("U", "5").p("D", "3").p("N", "4").p("S", "3"),
                round(1.75), round(2.45), round(3.15));
            bone("cartridge", "gun", v(0, 2.4, -5.5), null, round(1.9));
        }
        // scope mount like on the Vetterli: 40 degrees to the left around the bore axis
        bone("attachment_optic", "gun", v(0.8, 2.71, -8), v(0, 0, 40));
        bone("attachment_bayonet", "gun", v(0, 0.5, -26), null);
        bone("attachment_muzzle", "gun", v(0, BORE, -29.7), null);
    }
    /** brass case, copper bullet at the front */
    static Cube round(double y) { return mid(0.6, y, y + 0.6, -6.7, -4.1).p("EW", "uyz").p("U", "uzz").p("D", "uxx").p("N", "u").p("S", "y"); }

    // ------------------------------------------------------------------ Chauchat

    static Cube rod(double x, double y, double z0, double z1, double d, String side) {
        return box(x - d / 2, x + d / 2, y - d / 2, y + d / 2, z0, z1).p("EW", side).p("U", side.replace('5', '6').replace('4', '5')).p("D", "3").p("NS", "5");
    }
    static void chauchat() {
        base();
        bone("gun", "root", v(0, 1.5, 1), null, all(
            // ---- muzzle clamp, thin barrel, spring, thick barrel ----
            mid(1.5, 1, 2.5, -27, -26.2).p("EW", "5", "3").p("U", "6").p("D", "2").p("N", "00", "00").p("S", "4"),
            tube(BORE, 1, -26.2, -22.6, "5654", "3433").p("S", "3"),
            tube(BORE, 1.45, -22.6, -19.8, "35353", "13131").p("NS", "3"),
            tube(BORE, 1.75, -19.8, -15.8, "5655", "3443").p("N", "4").p("S", "3"),
            // ---- carrying bow of round steel above the barrel, bent down to it in front ----
            rod(0, 4.1, -24.4, -15.4, 0.45, "566555455"),
            mid(0.45, 1.75, 3.9, -24.4, -23.95).p("EW", "5", "4").p("NS", "5", "4"),
            beam(0.45, 0.45, -15.6, 4.3, -14.6, 3.1).p("EWNSUD", "4"),
            rod(0, 3.2, -23.2, -15.6, 0.4, "4554454"),
            mid(0.9, 1, 3.4, -23.2, -22.5).p("EW", "4", "3").p("NS", "4", "3").p("U", "5").p("D", "2"),
            // ---- bracket below the barrel with the front grip ----
            rod(0, -0.45, -20.6, -15.6, 0.45, "56554"),
            mid(0.45, -0.3, 1.2, -18.6, -18.15).p("EW", "4", "3").p("NS", "4", "3"),
            // ---- receiver: long box of worn sheet, front and rear part with a seam ----
            mid(2.4, -0.3, 3, -16, -7.4).p("E", "DEEDDCDEE", "DDEFEEDDD", "BCCBCCCBC").p("W", "DDEEFEDDE", "CDDEEDDCD", "CBCCBCCCB").p("U", "CDDCCDDDC", "CCDDDCCDC").p("D", "BABBABBAB").p("N", "DC", "CC", "BB").p("S", "B"),
            mid(2.5, -0.5, 3.05, -7.4, 2.4).p("E", "DEEDDDEEDD", "EDDCDDEFED", "DDEDDCDDDC", "BCBBCCBCCB").p("W", "DDEEDDCDDD", "EFEBBDDEED", "DEDBBDDDCD", "CBCCBCCBBC").p("U", "CDDDCCDDCC", "DDCCDDDCCD").p("D", "A").p("N", "CC").p("S", "BB"),
            // dark cover strip on top, rounded cap at the rear
            mid(1.5, 3, 3.3, -15.8, 1.4).p("EW", "343343443343").p("U", "344334433443", "433443344334").p("NS", "3"),
            mid(2.2, 0.2, 3.2, 1.4, 4).p("EW", "443", "433", "332").p("U", "544", "554").p("D", "2").p("N", "4").p("S", "33", "33", "22"),
            mid(1.7, 0.5, 2.8, 4, 4.7).p("EW", "4", "3", "2").p("U", "4").p("D", "2").p("S", "33", "32").p("N", "3"),
            // lower part, darker, runs up to the rear
            mid(2.1, -1.8, -0.4, -7, 0.4).p("EW", "BBCBBBBB", "ABBABBAA").p("D", "AAAAAAAA").p("N", "B", "A").p("S", "A"),
            under(2.08, 1.5, 0.2, -1.8, 4, -0.3).p("EW", "BBAA", "AAAA").p("D", "AAAA").p("S", "A").p("N", "A"),
            // ---- bolt with a wide head standing on the box ----
            mid(0.55, 3.2, 4.3, -14.3, -13.75).p("EW", "5").p("NS", "4"),
            mid(1, 4.2, 4.7, -14.5, -13.5).p("EW", "6").p("NS", "5").p("U", "7").p("D", "3"),
            // ---- square guard and trigger, flat ----
            flat(0, -4.7, -6, "3...", "3...", "3333"),
            flat(0.02, -3.8, -4.3, "5", "4").rot(0, -1.8, -4, 10, 0, 0),
            // ---- pistol grip, dark wood, leans back; steel strap down its back ----
            mid(1.8, -8.6, -1.4, -2.9, -0.3).rot(0, -1.6, -1.6, 20, 0, 0).p("EW", "mno", "noo", "nno", "mnn", "non", "nnm", "mmm").p("N", "n", "m").p("S", "o", "n", "m").p("D", "ll"),
            // ---- neck with its spring ----
            tube(BORE, 1.7, 4.6, 6, "6363", "4141").p("NS", "3"),
            tube(BORE - 0.05, 1.2, 6, 7.2, "5", "3").p("NS", "3"),
            // ---- pale worn stock: step on top, gets taller to the rear, two screws ----
            beam(1.9, 2.1, 6.8, 2.75, 14.6, 2.75).p("EW", "iijkjjki", "h5i5jkjj").p("U", "ijjkjijj").p("D", "g").p("N", "i", "h").p("S", "h"),
            beam(1.96, 1.6, 9.6, 3.15, 14.6, 3.15).p("EW", "jkjjk", "ijkjj").p("U", "ijkjj").p("N", "i").p("S", "i").p("D", "h"),
            under(1.86, 2.2, 7, 0.65, 14.5, -3.55).p("EW", "hijjijjkj", "hhijjijji", "ghhhihhih").p("D", "ghghhghgg").p("NS", "h"),
            mid(1.8, -1.8, 1, 11.6, 14.6).p("EW", "jij", "ijj", "iji").p("NS", "h").p("D", "h"),
            // cloth strip with an eyelet
            mid(2.04, 0.3, 3.22, 12.4, 13.8).p("EW", "XX", "X6", "wX").p("U", "Xw").p("D", "w").p("NS", "w"),
            // ---- thick grey butt plate, sling loop below it ----
            mid(2.3, -4.2, 3.4, 14.6, 15.9).p("EW", "CB", "DC", "DC", "CC", "DC", "CB", "BA").p("U", "DC").p("D", "A").p("N", "B").p("S", "CC", "DC", "CD", "DD", "CD", "DC", "CB"),
            flat(0, -5.1, 14.8, "4")));
        // front grip: brown with grooves, metal screw below
        bone("front_grip", "gun", v(0, -0.6, -18.4), null,
            mid(1.7, -1.1, -0.65, -19.3, -17.5).p("EW", "rq").p("U", "r").p("D", "p").p("NS", "q"),
            mid(1.4, -5.2, -1, -19.1, -17.7).p("E", "qr", "pq", "qr", "pq", "qr").p("W", "rq", "qp", "rq", "qp", "rq").p("NS", "q", "p", "q", "p", "q").p("D", "p"),
            mid(0.7, -6.1, -5.2, -18.75, -18.05).p("EWNS", "5", "4").p("D", "3"));
        // rear sight, folded down when something is mounted for aiming (ChauchatAdjuster)
        bone("rear_sight", "gun", v(0, 3.3, -5.4), null,
            mid(0.9, 3.2, 3.7, -5.9, -4.9).p("EW", "5").p("U", "6").p("NS", "4"),
            mid(0.9, 3.6, 5.2, -5.55, -5.2).p("NS", "6.6", "565").p("EW", "6", "5").p("U", "6.6"));
        // long charging tube on the left, z +4 = back
        bone("charging_handle", "gun", v(1.6, 2.2, -3.4), null,
            box(1.2, 1.85, 1.95, 2.6, -3.8, 4).p("EW", "67766766", "33333333").p("U", "56655655").p("D", "3").p("N", "4").p("S", "1"));
        bone("magazine", "gun", v(0, -0.3, -10.6), null, halfMoon(-0.35, -10.6, true));

        // scope beside bolt and rear sight, 40 degrees to the left: touches the upper left edge of the box
        bone("attachment_optic", "gun", v(1.15, 3, -9.2), v(0, 0, 40));
        bone("attachment_bayonet", "gun", v(0, 0.9, -23.5), null);
        bone("attachment_muzzle", "gun", v(0, BORE, -26.8), null);
    }

    public static void main(String[] a) throws Exception {
        berthier(false); write(a[0], "berthier");
        berthier(true); write(a[0], "berthier_chauchat");
        chauchat(); write(a[0], "chauchat");
    }
    static void write(String dir, String name) throws Exception {
        // every painted face gets a rectangle, equal ones share it; tallest first
        Map<String, BufferedImage> img = new LinkedHashMap<>();
        Map<String, int[]> place = new HashMap<>();
        int cubes = 0;
        for (Bone b : BONES) for (Cube c : b.cubes) { cubes++; for (var f : c.faces.entrySet()) { BufferedImage i = paint(f.getKey(), f.getValue()); img.putIfAbsent(key(i), i); } }
        List<String> order = new ArrayList<>(img.keySet());
        order.sort(Comparator.comparingInt((String k) -> -img.get(k).getHeight()).thenComparingInt(k -> -img.get(k).getWidth()).thenComparing(k -> k));
        BufferedImage tex = new BufferedImage(TEX, TEX, BufferedImage.TYPE_INT_ARGB);
        int x = 0, y = 0, h = 0;
        for (String k : order) {
            BufferedImage i = img.get(k);
            if (x + i.getWidth() > TEX) { x = 0; y += h; h = 0; }
            if (y + i.getHeight() > TEX) throw new IllegalStateException("texture full");
            for (int q = 0; q < i.getHeight(); q++) for (int p = 0; p < i.getWidth(); p++) tex.setRGB(x + p, y + q, i.getRGB(p, q));
            place.put(k, new int[]{x, y, i.getWidth(), i.getHeight()});
            x += i.getWidth(); h = Math.max(h, i.getHeight());
        }
        for (Bone b : BONES) for (Cube c : b.cubes) for (var f : c.faces.entrySet()) c.uv.put(f.getKey(), place.get(key(paint(f.getKey(), f.getValue()))));
        Path root = Path.of(dir);
        ImageIO.write(tex, "png", root.resolve("textures/item/" + name + ".png").toFile());
        Files.writeString(root.resolve("geo/item/" + name + ".geo.json"), json(name));
        System.out.println(name + ": cubes " + cubes + ", texture rows used " + (y + h));
        BONES.clear();
    }
    static String key(BufferedImage i) {
        return i.getWidth() + "x" + i.getHeight() + Arrays.toString(i.getRGB(0, 0, i.getWidth(), i.getHeight(), null, 0, i.getWidth()));
    }
    static BufferedImage paint(char f, String[] rows) {
        int n = rows.length, len = rows[0].length();
        boolean ud = f == 'U' || f == 'D';
        BufferedImage i = new BufferedImage(ud ? n : len, ud ? len : n, BufferedImage.TYPE_INT_ARGB);
        for (int r = 0; r < n; r++) {
            if (rows[r].length() != len) throw new IllegalStateException("rows of different length: " + Arrays.toString(rows));
            for (int k = 0; k < len; k++) {
                int col = PAL.get(rows[r].charAt(k));
                if (ud) i.setRGB(r, len - 1 - k, col);
                else i.setRGB(f == 'E' || f == 'S' ? len - 1 - k : k, r, col); // east: muzzle on the right; back: right side of the gun on the right
            }
        }
        return i;
    }

    static String n(double d) { return new java.math.BigDecimal(d).setScale(4, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(); }
    static String arr(double[] d) { return "[" + n(d[0]) + ", " + n(d[1]) + ", " + n(d[2]) + "]"; }
    static String json(String name) {
        StringBuilder s = new StringBuilder("{\n\t\"format_version\": \"1.12.0\",\n\t\"minecraft:geometry\": [\n\t\t{\n\t\t\t\"description\": {\n"
            + "\t\t\t\t\"identifier\": \"geometry." + name + "\",\n\t\t\t\t\"texture_width\": " + TEX + ",\n\t\t\t\t\"texture_height\": " + TEX + ",\n"
            + "\t\t\t\t\"visible_bounds_width\": 6,\n\t\t\t\t\"visible_bounds_height\": 3,\n\t\t\t\t\"visible_bounds_offset\": [0, 0.5, 0]\n\t\t\t},\n\t\t\t\"bones\": [\n");
        String names = "EWUDNS"; String[] full = {"east", "west", "up", "down", "north", "south"};
        for (int i = 0; i < BONES.size(); i++) {
            Bone b = BONES.get(i);
            s.append("\t\t\t\t{\n\t\t\t\t\t\"name\": \"").append(b.name).append("\"");
            if (b.parent != null) s.append(",\n\t\t\t\t\t\"parent\": \"").append(b.parent).append("\"");
            s.append(",\n\t\t\t\t\t\"pivot\": ").append(arr(b.pivot));
            if (b.rot != null) s.append(",\n\t\t\t\t\t\"rotation\": ").append(arr(b.rot));
            if (!b.cubes.isEmpty()) {
                s.append(",\n\t\t\t\t\t\"cubes\": [\n");
                for (int k = 0; k < b.cubes.size(); k++) {
                    Cube c = b.cubes.get(k);
                    s.append("\t\t\t\t\t\t{\"origin\": ").append(arr(c.o)).append(", \"size\": ").append(arr(c.s));
                    if (c.rot != null) s.append(", \"pivot\": ").append(arr(c.pivot)).append(", \"rotation\": ").append(arr(c.rot));
                    s.append(", \"uv\": {");
                    boolean first = true;
                    for (int j = 0; j < 6; j++) {
                        int[] u = c.uv.get(names.charAt(j)); if (u == null) continue;
                        boolean d = names.charAt(j) == 'D';
                        s.append(first ? "" : ", ").append("\"").append(full[j]).append("\": {\"uv\": [").append(u[0]).append(", ").append(d ? u[1] + u[3] : u[1])
                            .append("], \"uv_size\": [").append(u[2]).append(", ").append(d ? -u[3] : u[3]).append("]}");
                        first = false;
                    }
                    s.append("}}").append(k + 1 < b.cubes.size() ? ",\n" : "\n");
                }
                s.append("\t\t\t\t\t]");
            }
            s.append("\n\t\t\t\t}").append(i + 1 < BONES.size() ? ",\n" : "\n");
        }
        return s.append("\t\t\t]\n\t\t}\n\t]\n}\n").toString();
    }
}
