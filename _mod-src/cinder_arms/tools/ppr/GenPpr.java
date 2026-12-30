import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/**
 * Generates geo + texture of the PPR (Rukavishnikov submachine gun of 1942, tools/ppr/ref/vorlage.png), same style as the other guns:
 * about one pixel per unit, thin parts flat. 36 photo pixels (reference scaled to 1500 px width) are one unit.
 * Usage (from _mod-src/cinder_arms): java tools/ppr/GenPpr.java src/main/resources/assets/cinder_arms
 *
 * Units: z runs from the muzzle to the butt, -x is the right side of the gun. Every painted face has its own piece of texture:
 * sides: a string runs from the muzzle end to the butt end, rows from top to bottom;
 * up/down: the same string direction, rows from the right to the left side of the gun;
 * front/back: strings run from the right to the left side, rows from top to bottom. Faces without paint do not exist.
 *
 * Moving bones: slide (everything in front: tube with ejection port, sleeve, barrel, front sight, muzzle attachments; z +STROKE = locked back,
 * STROKE is in GenPprAnimations), magazine (inside the grip), stock (z STOCK_IN = pushed in).
 */
public class GenPpr {
    static final Map<Character, Integer> PAL = new HashMap<>();
    static {
        String[] p = {
            // blued steel, 0 = bore, 7 8 = worn edges
            "0050506", "115171a", "21e2125", "3292d32", "4353a40", "5464c53", "65b6269", "7858a8d", "8aaaaa4",
            // grey-blue frame
            "A2e343b", "B3d444c", "C4b545d", "D5b656f", "E707b85",
            // walnut
            "a361c12", "b472618", "c573120", "d683c27", "e794a30", "f8a5a3c",
            // brass
            "x59452a", "yae8446", "zd0a357"};
        for (String s : p) PAL.put(s.charAt(0), 0xff000000 | Integer.parseInt(s.substring(1), 16));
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

    /**
     * Eight-sided tube along z made of four boxes. Paint: top, then on around the left side (upper left, left, lower left, bottom,
     * lower right, right, upper right); a side may have two rows (separated by /), the first is the one nearer to the top.
     */
    static Cube[] oct(double d, double z0, double z1, String front, String back, String... side) {
        Cube[] c = new Cube[4];
        double w = d * Math.tan(Math.toRadians(22.5));
        for (int k = 0; k < 4; k++) {
            c[k] = mid(w, BORE - d / 2, BORE + d / 2, z0, z1).rot(0, BORE, 0, 0, 0, 45 * k);
            c[k].p("U", side[k].split("/")).p("D", side[k + 4].split("/"));
            if (front != null) c[k].p("N", front);
            if (back != null) c[k].p("S", back);
        }
        return c;
    }
    /** One of the eight walls of a round shell, k as in oct; from/to: part of its width, 0 = upper edge, 1 = lower edge. */
    static Cube wall(int k, double d, double thick, double from, double to, double z0, double z1, String out, String edge) {
        double w = d * Math.tan(Math.toRadians(22.5));
        double a = -w / 2 + w * from, b = -w / 2 + w * to;
        if (k > 4) { double t = -a; a = -b; b = t; } // on the right side the upper edge is at +x
        return box(a, b, BORE + d / 2 - thick, BORE + d / 2, z0, z1).rot(0, BORE, 0, 0, 0, 45 * k).p("U", out).p("D", "1").p("EW", "1").p("N", edge).p("S", "2");
    }

    record Bone(String name, String parent, double[] pivot, double[] rot, List<Cube> cubes) {}
    static final List<Bone> BONES = new ArrayList<>();
    static void bone(String n, String parent, double[] piv, double[] rot, Cube... c) { BONES.add(new Bone(n, parent, piv, rot, List.of(c))); }
    static double[] v(double a, double b, double c) { return new double[]{a,b,c}; }
    static Cube[] all(Object... parts) {
        List<Cube> l = new ArrayList<>();
        for (Object o : parts) if (o == null) continue; else if (o instanceof Cube c) l.add(c); else for (Cube c : (Cube[]) o) l.add(c);
        return l.toArray(new Cube[0]);
    }

    static final double BORE = 1.75, D = 3, LIP = 0.85, TRAY = -2.05, END = 8.3, GRIP_TILT = -4.5;

    /** PPR Cutter: longer barrel on a rail, folding wooden grip below it, walnut butt instead of the sliding stock, strongly curved magazine. */
    static boolean CUTTER;
    /** Cutter: how much longer the barrel is in front of the sight. */
    static final double LONGER = 3.6;
    static double front() { return CUTTER ? -LONGER : 0; }

    static Cube grip(Cube c) { return c.rot(0, -0.6, -0.4, GRIP_TILT, 0, 0); }

    static void model() {
        bone("root", null, v(0, 2.45, 1.075), null);
        bone("right_arm", "root", v(0,0,0), null);
        bone("left_arm", "root", v(0,0,0), null);

        bone("gun", "root", v(0, 1.5, 1), null, all(
            // ---- receiver: thick smooth round shell. The upper walls end at the lip, the lower ones run on to the front as a shallow tray.
            // A thin bright line sweeps down around the rear cap ----
            wall(0, D, 0.35, 0, 1, LIP, END, "33333363", "6"),
            wall(1, D, 0.35, 0, 1, LIP, END, "44444464", "6"), wall(7, D, 0.35, 0, 1, LIP, END, "44444464", "6"),
            wall(2, D, 0.35, 0, 0.5, LIP, END, "33333633", "5"), wall(6, D, 0.35, 0, 0.5, LIP, END, "33333633", "5"),
            wall(2, D, 0.35, 0.5, 1, LIP - 0.9, END, "222225222", "4"), wall(6, D, 0.35, 0.5, 1, LIP - 0.9, END, "222225222", "4"),
            wall(3, D, 0.35, 0, 1, TRAY, END, "2222225111", "4"), wall(5, D, 0.35, 0, 1, TRAY, END, "2222225111", "4"),
            wall(4, D, 0.35, 0, 1, TRAY, END, "1111141111", "3"),
            oct(D - 0.5, END - 0.4, END - 0.02, "0", "2", "1", "1", "1", "1", "1", "1", "1", "1"),
            // small rear sight
            mid(0.5, 3.1, 3.55, 7.5, 7.9).p("EW", "4").p("NS", "5").p("U", "6"),

            // ---- frame: flat, angular, grey-blue; runs out slanted in front ----
            mid(1.5, -0.85, 0.35, -2, 8.1).p("EW", "CCDCCCDBCC", "BCCBCCBACB").p("U", "B").p("D", "AABAAABAAB").p("NS", "B"),
            mid(1.5, -0.85, 0.73, -4.7, -2).p("EW", "DCD", "CBC").p("U", "C").p("D", "A").p("N", "C"),
            mid(1.5, 0.12, 0.73, -6.4, -4.7).p("EW", "DC").p("U", "D").p("N", "D").p("D", "A"),
            under(1.48, 0.62, -6.38, 0.12, -4.6, -0.85).p("EW", "DC").p("D", "BA").p("N", "C"),
            mid(1.46, -0.45, 0.3, -5.4, -4.6).p("EW", "C"),
            // flat lever on the right, rail on the left
            box(-0.95, -0.7, 0.28, 0.68, -5.2, -2.1).p("E", "5E6").p("U", "D").p("D", "A").p("N", "5").p("S", "4"),
            box(0.7, 0.95, 0.28, 0.68, -6.2, -2.1).p("W", "DDED").p("U", "D").p("D", "A").p("N", "C").p("S", "B"),

            // ---- trigger guard and trigger, flat ----
            new Cube(-0.001, -3.15, -5.05, 0.001, -0.6, -1.85).p("EW", "4...4", "4...4", "5...4", ".444."),
            new Cube(-0.001, -2.1, -2.95, 0.001, -0.6, -2.45).rot(0, -0.6, -2.7, -8, 0, 0).p("EW", "7", "6"),

            // ---- pistol grip, nearly upright, a bit fuller at the lower back; dark magazine well below, steel catch in front of it ----
            mid(2.25, -0.95, 0.2, -1.95, 1.4).p("EW", "bccb").p("NS", "cbc").p("D", "b").p("U", "b"),
            grip(mid(2.2, -6.3, -0.7, -2.05, 1.15)).p("E", "bcc", "ced", "dee", "cde", "ded", "dec").p("W", "ccb", "dec", "eed", "ded", "ded", "ced")
                .p("N", "bcb", "cdc", "cdc", "bcb", "cdc", "bcb").p("S", "bbb", "bcb", "ccb").p("U", "b").p("D", "aaaa", "a00a", "aaaa"),
            grip(mid(2, -6.1, -2.5, 1.1, 1.6)).p("EW", "d", "e", "d", "c").p("S", "cc", "dd", "cd", "bc").p("U", "d").p("D", "a"),
            grip(mid(2.3, -6.32, -5.5, -0.95, 0.1)).p("EW", "4").p("U", "5").p("NS", "3").p("D", "3"),
            CUTTER ? rail() : new Cube[0], CUTTER ? butt() : new Cube[0]));

        // ---- everything that moves with the barrel ----
        bone("slide", "gun", v(0, BORE, -4), null, all(
            // tube with the ejection port on the right, its rear end always stays inside the receiver
            oct(2, -6.9, 1.4, null, "2", "433433443", "544544554", "334333333", "223222222", "112111111", "223222222", "334000xxx/334323323", "544544554/544000xxx"),
            // worn bright ring behind the sleeve
            oct(2.07, -4.9, -4.45, "6", "6", "7", "8", "7", "5", "4", "5", "7", "8"),
            // sleeve with six fine ribs
            oct(1.86, -9.9, -6.9, "3", null, "41414141414", "51515151515", "41414141414", "31313131313", "20202020202", "31313131313", "41414141414", "51515151515"),
            tube(BORE, 1.05, -10.3, -9.8, "2", "1"),
            oct(1.72, -10.8, -10.2, "4", "3", "5", "6", "4", "3", "2", "3", "4", "6"),
            // barrel, slimmer towards the muzzle
            tube(BORE, 1.0, -13.2, -10.7, "545", "323").p("NS", "3"),
            tube(BORE, 0.89, -15.4, -13.1, "44", "33").p("NS", "3"),
            tube(BORE, 0.78, -19.1 + front(), -15.3, CUTTER ? "55445544" : "5544", CUTTER ? "33233323" : "3323").p("N", "0").p("S", "3"),
            CUTTER ? runner() : new Cube[0],
            // front sight block around the barrel, small sight
            mid(1.3, 0.95, 2.45, -17.5, -16.3).p("EW", "5", "4").p("U", "6").p("D", "2").p("NS", "4", "3"),
            mid(0.3, 2.4, 3.35, -17.2, -16.7).p("EW", "6", "5").p("NS", "5").p("U", "7")));
        // Cutter: the rail is in the way below the barrel, its front end carries the bayonet
        if (CUTTER) bone("attachment_bayonet", "gun", v(0, 0.2, RAIL_END + 0.2), null);
        else bone("attachment_bayonet", "slide", v(0, 0.5, -16.4), null);
        bone("attachment_muzzle", "slide", v(0, BORE, -18.4 + front()), null);

        // ---- magazine inside the grip, only its floor plate shows; the bone has the tilt of the grip ----
        bone("magazine", "gun", v(0, -0.6, -0.4), v(GRIP_TILT, 0, 0), all(
            mid(1.3, -6.3, -0.4, -1.75, 0.75).p("EW", "454", "343", "343", "353", "343", "333").p("N", "4").p("S", "3").p("U", "zzy").p("D", "2"),
            CUTTER ? curve() : new Cube[0],
            CUTTER ? null : mid(1.9, -6.75, -6.3, -2.3, 0.95).p("EW", "5465").p("U", "4").p("D", "3").p("N", "5").p("S", "4")));

        if (CUTTER) foregrip();

        // ---- stock: flat rail, slides into the frame; steel holder with a second wooden grip ----
        if (!CUTTER) bone("stock", "gun", v(0, -0.3, 17), null,
            mid(0.8, -0.72, 0.12, 6.7, 17).p("EW", "CCDDCCDCDC").p("U", "DDEDDEDDDE").p("D", "A").p("N", "B"),
            mid(1.7, -1.4, 0.95, 16.9, 19.2).p("EW", "43", "34", "33").p("U", "44").p("D", "2").p("N", "5", "4", "3").p("S", "4", "3", "3"),
            mid(1.6, 0.9, 1.55, 17.05, 19.1).p("EW", "de").p("U", "ed").p("NS", "c"),
            mid(1.7, -6.2, -1.3, 17, 19).rot(0, -1.3, 18, 5, 0, 0).p("E", "bc", "de", "ed", "de", "cd").p("W", "cb", "ed", "de", "ed", "dc").p("N", "c", "d", "d", "c", "c").p("S", "b", "d", "e", "d", "c").p("D", "a"));

        // on the receiver, does not move; 40 degrees to the left around the bore axis like on the other guns
        bone("attachment_optic", "gun", v(0.93, 2.9, 3.7), v(0, 0, 40));
    }

    static final double RAIL_END = -18.2, RAIL_TOP = 0.6, HINGE_Z = -12.8, HINGE_Y = -0.25;

    /** Cutter: the frame runs on to the front sight as a rail, two low edges guide the runner of the barrel. */
    static Cube[] rail() {
        return all(
            mid(1.2, 0, RAIL_TOP, RAIL_END, -6.2).p("EW", "DCCDCCCDCCDC", "BCBBCBBBCBBB").p("U", "BCCBCCCBCCBC").p("D", "AABAAABAABAA").p("N", "D").p("S", "B"),
            // slanted nose like the frame, stop in front
            under(1.18, 0.4, RAIL_END - 0.02, 0, RAIL_END + 1.6, -0.42).p("EW", "DC").p("D", "BA").p("N", "C"),
            mid(1.3, 0.1, 0.72, RAIL_END - 0.02, RAIL_END + 0.35).p("EW", "E").p("U", "E").p("N", "D").p("S", "C").p("D", "A"),
            // lug of the folding grip
            mid(1.3, -0.5, 0.1, HINGE_Z - 0.75, HINGE_Z + 0.75).p("EW", "45", "34").p("NS", "4").p("D", "2"));
    }
    /** Cutter: small brass runner below the front sight block, bent up at both ends, glides on the rail when the barrel runs back. */
    static Cube[] runner() {
        return all(
            mid(1.5, 0.3, 0.86, -17.4, -15.4).p("EW", "zyyz", "yxyx").p("U", "zyzz").p("D", "x").p("NS", "y"),
            mid(0.7, 0.8, 1.2, -17.2, -15.6).p("EW", "yx").p("NS", "x"),
            under(1.46, 0.45, -17.4, 0.36, -18, 0.95).p("EW", "zy").p("U", "z").p("D", "x").p("NS", "z"),
            under(1.46, 0.45, -15.4, 0.36, -14.8, 0.95).p("EW", "zy").p("U", "z").p("D", "x").p("NS", "z"));
    }
    /** Cutter: walnut grip below the rail, modelled folded out; rotation x FOLDED (GenPprAnimations) lays it back below the rail. */
    static void foregrip() {
        double y = HINGE_Y, z = HINGE_Z;
        bone("foregrip", "gun", v(0, y, z), null,
            mid(0.9, y - 0.8, y + 0.2, z - 0.45, z + 0.45).p("EW", "6", "4").p("NS", "5").p("D", "3"),
            mid(1.5, y - 5.4, y - 0.7, z - 0.8, z + 0.8).p("E", "cd", "de", "ed", "de", "dc").p("W", "dc", "ed", "de", "ed", "cd").p("N", "d", "e", "d", "e", "c").p("S", "c", "d", "d", "c", "b").p("U", "d").p("D", "a"),
            // two grooves and a steel cap
            mid(1.56, y - 2.35, y - 2, z - 0.86, z + 0.86).p("EWNS", "b").p("U", "b").p("D", "a"),
            mid(1.56, y - 3.75, y - 3.4, z - 0.86, z + 0.86).p("EWNS", "b").p("U", "b").p("D", "a"),
            mid(1.6, y - 5.65, y - 5.3, z - 0.9, z + 0.9).p("EW", "54").p("NS", "4").p("U", "5").p("D", "3"));
    }
    /** Cutter: walnut butt, begins behind the receiver as a wrist below its round end. */
    static Cube[] butt() {
        return all(
            // steel collar around the end of the frame, screw in the wrist
            mid(1.9, -1.05, 0.5, 7.7, 8.5).p("EW", "5", "3").p("U", "5").p("D", "2").p("NS", "4"),
            beam(2, 2.9, 8.28, 1.9, 13, 0.7).p("EW", "edeed", "dd5ed", "ccddc").p("U", "eddee").p("D", "bbcbb").p("N", "d", "c", "b").p("S", "c"),
            beam(2.1, 2.8, 12.3, 1.25, 20, 0.45).p("EW", "deeffeee", "ddeeefed", "cddeeddd").p("U", "eddeeede").p("D", "b").p("N", "e", "d", "c").p("S", "c"),
            under(2.06, 2.4, 9, -1.2, 19, -4.95).p("EW", "cdddeeeeede", "bccdddeeddd", "bbcccddcccc").p("D", "bbcccbbbccb").p("NS", "c", "b"),
            mid(2.08, -4.95, -3, 18.2, 19.85).p("EW", "ed", "dc").p("D", "b").p("NS", "b"),
            mid(2.02, -3.3, -0.4, 14.4, 19.8).p("EW", "deefe", "ddeed", "dedde").p("NS", "c").p("UD", "c"),
            // steel butt plate
            mid(2.2, -5.35, 0.65, 19.75, 20.35).rot(0, 0.65, 19.75, -5, 0, 0).p("EW", "5", "4", "4", "3", "3").p("U", "6").p("D", "2").p("N", "4").p("S", "56", "45", "45", "54", "44"));
    }
    /** Cutter: the magazine leaves the grip straight down and bends forward by almost a right angle, one box every STEP degrees. */
    static final double RADIUS = 5.2, STEP = 12, DEPTH = 2.7;
    static final int PARTS = 7;
    static Cube[] curve() {
        List<Cube> l = new ArrayList<>();
        double y = -6.35, z = -0.5; // middle of the magazine where it leaves the grip; the centre of the bend lies in front of it
        double len = 2 * (RADIUS + DEPTH / 2) * Math.tan(Math.toRadians(STEP / 2));
        for (int i = 0; i <= PARTS; i++) {
            boolean end = i == PARTS;
            Cube c = end ? mid(1.9, y - len / 2 - 0.35, y - len / 2 + 0.1, z - DEPTH / 2 - 0.2, z + DEPTH / 2 + 0.2).p("EW", "5465").p("U", "4").p("D", "3").p("N", "5").p("S", "4")
                : mid(i % 2 == 0 ? 1.7 : 1.66, y - len / 2, y + len / 2, z - DEPTH / 2, z + DEPTH / 2)
                    .p("EW", i % 2 == 0 ? "4354" : "3343", i % 2 == 0 ? "3453" : "4354").p("N", "3").p("S", "4", "5").p("U", "4").p("D", "2");
            l.add(c.rot(0, y, z - RADIUS, -STEP * (end ? PARTS - 1 : i), 0, 0));
        }
        return l.toArray(new Cube[0]);
    }

    public static void main(String[] a) throws Exception {
        model(); write(a[0], "ppr");
        CUTTER = true; model(); write(a[0], "ppr_cutter");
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
