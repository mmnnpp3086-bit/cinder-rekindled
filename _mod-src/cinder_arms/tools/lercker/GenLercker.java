import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/**
 * Generates geo + texture of the Lercker (small submachine gun with the magazine in the grip, tools/lercker/ref/vorlage_waagerecht.png),
 * sister of the PPR: same stock, same style. 60 photo pixels are one unit: z = (548 - x) / 60, y = 1.75 - (y - 355) / 60.
 * Usage (from _mod-src/cinder_arms): java tools/lercker/GenLercker.java src/main/resources/assets/cinder_arms
 *
 * Units: z runs from the muzzle to the butt, -x is the right side of the gun. Every painted face has its own piece of texture:
 * sides: a string runs from the muzzle end to the butt end, rows from top to bottom;
 * up/down: the same string direction, rows from the right to the left side of the gun;
 * front/back: strings run from the right to the left side, rows from top to bottom. Faces without paint do not exist.
 *
 * Second gun, Lercker Elite (ELITE): barrel LONGER units longer with the same muzzle, foregrip further in front, fixed walnut butt instead of
 * the sliding stock, magazine twice as long.
 *
 * Moving bones: cap (smooth rear cap = charging handle, z +STROKE = pulled back, STROKE is in GenLerckerAnimations), bolt (small slide in
 * the slot on the right, runs back with every shot), magazine (inside the grip), stock (z STOCK_IN = pushed in).
 */
public class GenLercker {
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
            "x59452a", "yae8446", "zd0a357",
            // ivory
            "vcfc6a6", "we9e2c8"};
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
    static void bone(String n, String parent, double[] piv, double[] rot, Cube... c) { BONES.add(new Bone(n, parent, piv, rot, List.of(all((Object[]) c)))); }
    static double[] v(double a, double b, double c) { return new double[]{a,b,c}; }
    static Cube[] all(Object... parts) {
        List<Cube> l = new ArrayList<>();
        for (Object o : parts) if (o == null) continue; else if (o instanceof Cube c) l.add(c); else for (Cube c : (Cube[]) o) l.add(c);
        return l.toArray(new Cube[0]);
    }

    static final double BORE = 1.75, D = 2, GRIP_TILT = 8, FORE_TILT = 33;
    static boolean ELITE;
    /** Elite: everything at the muzzle / the foregrip moves forward by this much. */
    static double front() { return ELITE ? -4 : 0; }
    static double foregrip() { return ELITE ? -3.4 : 0; }
    /** Elite: four more pixels for the longer tube. */
    static String ext(String s) {
        if (!ELITE) return s;
        StringJoiner j = new StringJoiner("/");
        for (String r : s.split("/")) j.add(r.substring(0, 6) + r.substring(2, 6) + r.substring(6));
        return j.toString();
    }
    static Cube[] move(double dz, Cube... c) {
        for (Cube q : c) { q.o[2] += dz; if (q.pivot != null) q.pivot[2] += dz; }
        return c;
    }
    /** The stock is the one of the PPR, only further in front. */
    static final double STOCK = -2.8;

    static Cube grip(Cube c) { return c.rot(0, -0.4, -1, GRIP_TILT, 0, 0); }
    static Cube fore(Cube c) { return c.rot(0, 0.2, -11.9, FORE_TILT, 0, 0); }
    /** Fine checkering, dark and light by turns. */
    static String[] checks(int w, int h, char a, char b) {
        String[] s = new String[h];
        for (int y = 0; y < h; y++) { StringBuilder l = new StringBuilder(); for (int x = 0; x < w; x++) l.append((x + y) % 2 == 0 ? a : b); s[y] = l.toString(); }
        return s;
    }
    static String knurl(char a, char b) { return String.join("/", checks(4, 4, a, b)); }

    static void model() {
        bone("root", null, v(0, 2.45, 1.075), null);
        bone("right_arm", "root", v(0,0,0), null);
        bone("left_arm", "root", v(0,0,0), null);

        // strings of the tube: 18 pixels from z -13.3 to 4.55; milled flats on both sides, ejection port at the upper left
        String flat = "332555555533325533/222444444422224422", flatLeft = "332555555533325533/222444444422224422";
        double f = front(), h = foregrip();
        bone("gun", "root", v(0, 1.5, 1), null, all(
            // ---- long round tube with two milled flats on each side ----
            oct(D, -13.3 + f, 4.55, "3", "1", ext("334333333343333333"), ext("4454444444440x4444"), ext(flatLeft), ext("112111111211111211"), ext("111111111111111111"), ext("112111111211111211"), ext(flat), ext("445444444544444544")),
            // knurled ring in front of the cap
            oct(D + 0.08, 4.55, 5.45, "3", "1", knurl('5', '3'), knurl('6', '3'), knurl('5', '2'), knurl('4', '1'), knurl('3', '1'), knurl('4', '1'), knurl('5', '2'), knurl('6', '3')),
            // smooth ring in front, then the ribbed barrel nut; the muzzle hardly sticks out
            oct(D + 0.08, -14.15 + f, -13.3 + f, "4", "3", "4", "5", "4", "3", "2", "3", "4", "5"),
            oct(D - 0.08, -14.9 + f, -14.15 + f, "3", null, "5/2/5/2", "6/2/6/2", "5/1/5/1", "4/1/4/1", "3/1/3/1", "4/1/4/1", "5/1/5/1", "6/2/6/2"),
            tube(BORE, 0.85, -15.15 + f, -14.85 + f, "4", "2").p("N", "0"),
            // small sights, flat
            flat2(0, 2.7, 3.35, 3.65, 4.1, "5", "4"),
            flat2(0, 2.75, 3.15, -13.95 + f, -13.55 + f, "6"),

            // ---- frame below the tube: flat and angular, houses the rail of the stock behind the grip ----
            mid(1.5, -0.95, 1.05, -11 + h, -1.9).p("EW", ELITE ? "44544454444" : "44544444", ELITE ? "33433343343" : "33433343").p("U", "4").p("D", "21221221"),
            mid(1.5, -0.88, 0.95, 0.4, 4.65).p("EW", "4344", "3323").p("U", "4").p("D", "2122").p("S", "3"),
            // long slot right below the tube
            box(-0.77, -0.7, 0.72, 1.04, -10.2, -3.5).p("E", "000000").p("D", "2"),
            box(0.7, 0.77, 0.72, 1.04, -10.2, -3.5).p("W", "222222").p("D", "2"),
            // sling loop on the right with its lug
            box(-1.06, -0.7, 0.1, 0.5, 2.5, 2.95).p("ENS", "4").p("U", "5").p("D", "2"),
            new Cube(-1.081, -0.05, 1.85, -1.079, 1.75, 2.75).rot(0, 0.85, 2.3, 35, 0, 0).p("EW", "666", "6.6", "5.5", "5.5", "555"),

            // ---- trigger (ivory, open to the front) and the band that runs from the grip to the foregrip, flat ----
            new Cube(-0.001, -2.6, -3.55, 0.001, -0.9, -2.5).p("EW", "ww.", ".ww", ".ww", ".wv", "wv."),
            strap(-2.2, -2.8, -5.3 + h, -2.85, 0.5), strap(-5.15 + h, -2.8, -7.7 + h, -4.15, 0.6),
            mid(0.9, -3.4, -0.8, -9.4 + h, -7.35 + h).p("EW", "34", "34", "33", "43").p("S", "4", "5", "4", "4").p("D", "2"),

            // ---- pistol grip: smooth wooden head with a round nose, checkered below, steel strap behind and in front ----
            mid(2.3, -0.2, 1.1, -2.75, 1.3).p("EW", "cdec", "bcdb").p("N", "c").p("S", "c", "b").p("U", "d").p("D", "a"),
            nose(0), nose(45), nose(90), nose(135),
            grip(mid(2.1, -2.75, 0, -2.45, 0.35)).p("EW", "ced", "ded", "cde").p("NS", "bcb", "cdc", "bcb").p("D", "b"),
            grip(mid(2.2, -6.45, -2.4, -2.5, 0.65)).p("EW", checks(9, 11, 'b', 'c')).p("N", "bcb", "cdc", "bcb", "bcb").p("S", "bcb", "cdc", "bcb", "bcb").p("U", "c").p("D", "aaaa", "a00a", "aaaa"),
            grip(mid(1.2, -6.6, 0.2, 0.3, 0.95)).p("EW", "4", "4", "3", "4", "3", "4", "3").p("S", "5", "4", "4", "5", "4", "4", "5").p("U", "4").p("D", "2"),
            grip(mid(1, -6.4, -2.6, -2.85, -2.4)).p("EW", "3", "4", "3", "4").p("N", "4", "4", "5", "4").p("U", "4").p("D", "2"),

            // ---- foregrip: slanted walnut with four finger grooves in front, two screws, steel edge behind ----
            move(h, all(
                mid(1.9, -0.6, 0.95, -13.15, -10.8).p("EW", "dcb", "edc").p("N", "e", "d").p("S", "b").p("U", "c").p("D", "b"),
                fore(mid(1.9, -6.3, 0, -12.6, -10.75)).p("EW", "dcb", "ded", "edc", "ded", "dcd", "ded", "dec", "cdb").p("N", "d").p("S", "b").p("D", "a", "a", "a"),
                fore(mid(1.96, -2.3, -1.8, -11.9, -11.4)).p("EW", "6"), fore(mid(1.96, -5.1, -4.6, -11.9, -11.4)).p("EW", "6"),
                finger(-1.5), finger(-3.05), finger(-4.6), finger(-6.15),
                fore(mid(1.3, -6.2, -1.2, -10.8, -10.3)).p("EW", "4", "3", "4", "4", "3").p("S", "4", "3", "4").p("D", "2"))),

            // ---- folding lever in front, flat, on a small bracket below the ring ----
            move(f, all(
                mid(0.8, 0.25, 0.8, -14.1, -13.1).p("EW", "43").p("N", "4").p("D", "2").p("S", "2"),
                new Cube(-0.001, -3.5, -13.9, 0.001, 0.45, -13).rot(0, 0.3, -13.4, -8, 0, 0).p("EW", ".44", ".44", ".44", "344", "34.", "33."))),
            ELITE ? butt() : new Cube[0]));

        // ---- charging handle: the smooth cap, its thinner inner tube stays inside the gun when it is pulled back ----
        bone("cap", "gun", v(0, BORE, 6.6), null, all(
            oct(D + 0.06, 5.45, 7.8, "3", "2", "444", "655", "544", "332", "221", "332", "544", "655"),
            oct(1.5, 1.6, 5.5, null, null, "5555", "6666", "5555", "3333", "2222", "3333", "5555", "6666")));

        // ---- small bolt slide in the slot, a flat steel block with a raised lip in front ----
        bone("bolt", "gun", v(-0.9, 0.9, -9), null,
            box(-0.98, -0.72, 0.5, 1.12, -10.1, -7.8).p("E", "555", "344").p("U", "6").p("D", "2").p("N", "4").p("S", "3"),
            box(-1.2, -0.72, 0.5, 1.3, -10.25, -9.85).p("E", "7", "6").p("U", "7").p("D", "3").p("N", "5").p("S", "4"));

        // its lug sits below the barrel nut, in front of the folding lever
        bone("attachment_bayonet", "gun", v(0, 0.45, -15.2 + front()), null);
        bone("attachment_muzzle", "gun", v(0, BORE, -14.6 + front()), null);

        // ---- magazine inside the grip, only its floor plate shows; the bone has the tilt of the grip ----
        bone("magazine", "gun", v(0, -0.4, -1), v(GRIP_TILT, 0, 0),
            mid(1.3, -6.5, -0.4, -2.1, 0.3).p("EW", "454", "343", "343", "353", "343", "333").p("N", "4").p("S", "3").p("U", "zzy").p("D", "2"),
            // Elite: as much again below the grip, with a pressed rib on both sides
            ELITE ? mid(1.7, -6.5 - EXTRA, -6.1, -2.6, 0.75).p("EW", "3443", "4554", "3443", "4543", "3443", "3543", "3443").p("N", "5", "4", "4", "5", "4", "4", "4").p("S", "4", "3", "3", "4", "3", "3", "3") : null,
            ELITE ? mid(1.84, -5.8 - EXTRA, -7.2, -1.35, -0.5).p("EW", "5", "4", "5", "4", "5").p("NS", "4").p("U", "6").p("D", "2") : null,
            mid(1.9, -6.95 - (ELITE ? EXTRA : 0), -6.5 - (ELITE ? EXTRA : 0), -2.9, 1).p("EW", "5465").p("U", "4").p("D", "3").p("N", "5").p("S", "4"));

        // ---- stock of the PPR: flat rail, slides into the frame; steel holder with a second wooden grip ----
        double s = STOCK;
        if (!ELITE) bone("stock", "gun", v(0, -0.3, 17 + s), null,
            mid(0.8, -0.72, 0.12, 6.7 + s, 17 + s).p("EW", "CCDDCCDCDC").p("U", "DDEDDEDDDE").p("D", "A").p("N", "B"),
            mid(1.7, -1.4, 0.95, 16.9 + s, 19.2 + s).p("EW", "43", "34", "33").p("U", "44").p("D", "2").p("N", "5", "4", "3").p("S", "4", "3", "3"),
            mid(1.6, 0.9, 1.55, 17.05 + s, 19.1 + s).p("EW", "de").p("U", "ed").p("NS", "c"),
            mid(1.7, -6.2, -1.3, 17 + s, 19 + s).rot(0, -1.3, 18 + s, 5, 0, 0).p("E", "bc", "de", "ed", "de", "cd").p("W", "cb", "ed", "de", "ed", "dc").p("N", "c", "d", "d", "c", "c").p("S", "b", "d", "e", "d", "c").p("D", "a"));

        // on the tube, 40 degrees to the left around the bore axis like on the other guns
        bone("attachment_optic", "gun", v(0.64, 2.52, 0.6), v(0, 0, 40));
    }
    /** Elite: how much longer the magazine is, exactly the length of the normal one. */
    static final double EXTRA = 6.1;
    /** Elite: walnut butt. It starts at the end of the frame and stays below the cap, which still has to run back 3 units above it. */
    static Cube[] butt() {
        double tilt = -5;
        return all(
            // steel collar at the frame, slim wrist with a screw
            mid(1.7, -1.15, 0.6, 4.3, 5.1).p("EW", "5", "3").p("U", "5").p("D", "2").p("S", "4").p("N", "3"),
            beam(1.75, 1.75, 4.9, 0.5, 11.2, 0.1).p("EW", "dedeed", "c5ddcd").p("U", "eddeed").p("D", "bbcbbb").p("S", "c"),
            // the comb steps up behind the reach of the cap, belly line down to the toe
            beam(1.9, 2.6, 10.9, 0.85, 17.6, 0.2).p("EW", "deeffee", "ddeeefe", "cddeedd").p("U", "eddeeed").p("D", "b").p("N", "e", "d", "c").p("S", "c"),
            under(1.86, 1.7, 7.4, -1.45, 16.8, -4.8).p("EW", "cdddeeeeede", "bccdddeeddd", "bbcccddcccc").p("D", "bbcccbbbccb").p("NS", "c", "b"),
            mid(1.88, -4.75, -3, 16.1, 17.45).p("EW", "ed", "dc").p("D", "b").p("NS", "b"),
            mid(1.82, -3.2, -0.6, 12.6, 17.4).p("EW", "deefe", "ddeed", "dedde").p("NS", "c").p("UD", "c"),
            // steel butt plate
            mid(2, -5.15, 0.35, 17.35, 17.95).rot(0, 0.35, 17.35, tilt, 0, 0).p("EW", "5", "4", "4", "3", "3").p("U", "6").p("D", "2").p("N", "4").p("S", "56", "45", "45", "54", "44"));
    }
    /** Flat side view at x, corners instead of rows. */
    static Cube flat2(double x, double y0, double y1, double z0, double z1, String... rows) { return new Cube(x - 0.25, y0, z0, x + 0.25, y1, z1).p("EW", rows).p("NS", "5").p("U", "6"); }
    /** Flat band whose upper edge runs from (z0, y0) forward to (z1, y1). */
    static Cube strap(double z0, double y0, double z1, double y1, double h) {
        return new Cube(-0.001, y1 - h, z1, 0.001, y1, z1 + Math.hypot(z0 - z1, y0 - y1)).rot(0, y1, z1, Math.toDegrees(Math.atan2(y0 - y1, z0 - z1)), 0, 0).p("EW", "4544");
    }
    static Cube nose(double a) { return mid(2.3, 0.04, 0.74, -3.6, -1.9).rot(0, 0.39, -2.75, a, 0, 0).p("EW", "d").p("UDNS", "c"); }
    static Cube finger(double y) { return fore(mid(1.7, y, y + 1.05, -12.95, -12.5)).p("EW", "e").p("N", "e").p("U", "d").p("D", "b"); }

    public static void main(String[] a) throws Exception {
        model(); write(a[0], "lercker");
        ELITE = true; model(); write(a[0], "lercker_elite");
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
