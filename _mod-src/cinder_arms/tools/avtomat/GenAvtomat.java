import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/**
 * Generates geo + texture of the Avtomat (Mosin-Nagant with barrel shroud, drum magazine and automatic action)
 * (skeleton and hand positions of Iron's musket, own model).
 * Usage (from _mod-src/cinder_arms): java tools/avtomat/GenAvtomat.java src/main/resources/assets/cinder_arms
 *
 * Units: z runs from the muzzle (-36) to the butt (17), -x is the right side of the gun, the bore axis is y 1.75.
 * Every face has its own piece of texture, painted with rows of palette characters (any size, stretched over the face):
 * sides: a string runs from the muzzle end to the butt end, rows from top to bottom;
 * up/down: the same string direction, rows from the right to the left side of the gun;
 * front/back: strings run from the right to the left side, rows from top to bottom. Faces without paint do not exist.
 */
public class GenAvtomat {
    static final Map<Character, Integer> PAL = new HashMap<>();
    static {
        String[] p = {
            // wood, orange-brown
            "h2c160d", "i3f2114", "j53301d", "k683d25", "l7a4a2e", "m885638",
            // steel (musket), 0 = bore
            "0130811", "1282629", "23b3a3b", "3504f50", "4595d5f", "56e7174", "6868b90", "7a3a8ad", "8bcc0c3",
            // brass (clockwork rifle), copper
            "x73582f", "yae8446", "zd79d46", "c9a5636",
            // leather
            "q3a2119", "r5c3524", "s774731",
            // darker leather: hanging sling and strap on the butt, must not look like the wood
            "Q22140f", "R35211a", "S462c22",
            // cloth
            "C6f6250", "D8f8068", "Eae9f84", "Fc8bb9f"};
        for (String s : p) PAL.put(s.charAt(0), 0xff000000 | Integer.parseInt(s.substring(1), 16));
        PAL.put('.', 0);
    }
    static final int TEX = 128;
    static final double BORE = 1.75;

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
    /** symmetric box */
    static Cube mid(double w, double y0, double y1, double z0, double z1) { return new Cube(-w / 2, y0, z0, w / 2, y1, z1); }
    static Cube box(double x0, double x1, double y0, double y1, double z0, double z1) { return new Cube(x0, y0, z0, x1, y1, z1); }

    record Bone(String name, String parent, double[] pivot, double[] rot, List<Cube> cubes) {}
    static final List<Bone> BONES = new ArrayList<>();
    static void bone(String n, String parent, double[] piv, double[] rot, Cube... c) { BONES.add(new Bone(n, parent, piv, rot, List.of(c))); }
    static double[] v(double a, double b, double c) { return new double[]{a,b,c}; }

    /**
     * Octagonal tube around (0, y): four crossed slabs. Colours from top to bottom: up, upper slope, side, lower slope, down
     * (null = open there). Front/back: one colour for the whole end face, '.' = none.
     */
    static List<Cube> oct(double y, double d, double z0, double z1, String up, String upper, String side, String lower, String down, char front, char back) {
        double t = d * 0.41421;
        List<Cube> l = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            Cube c = new Cube(-d / 2, y - t / 2, z0, d / 2, y + t / 2, z1);
            if (i > 0) c.rot(0, y, 0, 0, 0, i == 1 ? 45 : -45);
            // +45: the right side turns up, -45: the left side turns up
            String e = i == 0 ? side : i == 1 ? upper : lower, w = i == 0 ? side : i == 1 ? lower : upper;
            if (e != null) c.p("E", e);
            if (w != null) c.p("W", w);
            ends(c, front, back, i > 0 && upper == null, i == 1);
            l.add(c);
        }
        Cube c = new Cube(-t / 2, y - d / 2, z0, t / 2, y + d / 2, z1);
        if (up != null) c.p("U", up);
        if (down != null) c.p("D", down);
        if (up != null) ends(c, front, back, false, false);
        else { if (front != '.') c.p("N", ".", "" + front); if (back != '.') c.p("S", ".", "" + back); }
        l.add(c);
        return l;
    }
    /** half: only the part that points down (a slab whose upper end is open) */
    static void ends(Cube c, char front, char back, boolean half, boolean rightUp) {
        if (front != '.') c.p("N", !half ? "" + front : rightUp ? "." + front : front + ".");
        if (back != '.') c.p("S", !half ? "" + back : rightUp ? back + "." : "." + back);
    }
    /** Wooden trough: flat top, straight sides, bottom rounded off like the lower half of an octagon. */
    static List<Cube> trough(double w, double top, double bottom, double z0, double z1, String[] up, String[] side, String lower, String down, char front, char back) {
        double y = bottom + w / 2, t = w * 0.41421;
        if (top < y - t / 2) throw new IllegalStateException("trough too flat");
        List<Cube> l = oct(y, w, z0, z1, null, null, null, lower, down, front, back);
        l.remove(0);
        Cube c = mid(w, y - t / 2, top, z0, z1).p("EW", side).p("U", up);
        if (front != '.') c.p("N", "" + front);
        if (back != '.') c.p("S", "" + back);
        l.add(c);
        return l;
    }
    /** Beam whose upper edge runs from (z0, y0) to (z1, y1), thick downwards. */
    static Cube beam(double w, double thick, double z0, double y0, double z1, double y1) {
        double len = Math.hypot(z1 - z0, y1 - y0);
        return mid(w, y0 - thick, y0, z0, z0 + len).rot(0, y0, z0, Math.toDegrees(Math.atan2(y1 - y0, z1 - z0)), 0, 0);
    }
    /** Sling hanging through the points z, y. */
    static List<Cube> sling(double w, double... zy) {
        List<Cube> l = new ArrayList<>();
        for (int i = 0; i + 3 < zy.length; i += 2) {
            boolean down = zy[i + 3] < zy[i + 1];
            double dz = zy[i + 2] - zy[i], dy = zy[i + 3] - zy[i + 1], k = 0.07 / Math.hypot(dz, dy);
            l.add(beam(w - 0.02 * (i % 4), 0.22, zy[i] - dz * k, zy[i + 1] - dy * k, zy[i + 2] + dz * k, zy[i + 3] + dy * k).p("U", down ? "RS" : "SR").p("D", down ? "QR" : "RR").p("EW", "R").p("NS", "R"));
        }
        return l;
    }
    /** Grain: rows of runs of two shades each, always the same for the same seed. */
    static String[] grain(int len, int seed, String... shades) {
        Random r = new Random(seed); String[] out = new String[shades.length];
        for (int i = 0; i < shades.length; i++) {
            StringBuilder s = new StringBuilder(); boolean b = r.nextBoolean();
            while (s.length() < len) { int n = 2 + r.nextInt(3); s.append(("" + shades[i].charAt(b ? 1 : 0)).repeat(n)); b = !b; }
            out[i] = s.substring(0, len);
        }
        return out;
    }
    static String g(int len, int seed, String shades) { return grain(len, seed, shades)[0]; }
    static Cube[] all(Object... parts) {
        List<Cube> l = new ArrayList<>();
        for (Object o : parts) if (o instanceof Cube c) l.add(c); else for (Object c : (List<?>) o) l.add((Cube) c);
        return l.toArray(new Cube[0]);
    }
    /** Torn end of a cloth strip hanging down on both sides; rows from top to bottom, '.' = torn off. */
    static List<Cube> flaps(double x, double top, double bottom, double z0, double z1, double tilt, String[] right, String[] left) {
        return List.of(box(-x - 0.12, -x, bottom, top, z0, z1).p("EW", right).rot(-x, top, 0, 0, 0, -tilt),
                       box(x, x + 0.12, bottom, top, z0, z1).p("EW", left).rot(x, top, 0, 0, 0, tilt));
    }

    static void model() {
        bone("root", null, v(0, 2.45, 1.075), null);
        bone("right_arm", "root", v(0,0,0), null);
        bone("left_arm", "root", v(0,0,0), null);

        // ---- barrel ----
        List<Object> gun = new ArrayList<>(List.of(
            // wide barrel shroud, black opening inside a steel rim
            oct(BORE, 2.7, -36, -23, "6677776666677", "5566666555556", "4455554444445", "3344433333334", "2233322222233", '0', '3'),
            oct(BORE, 3.05, -35.8, -33.8, "87", "76", "65", "54", "33", '6', '4'),
            // ring sight on its post
            mid(0.7, 3.02, 3.4, -33.1, -31.9).p("EW", "65").p("U", "76").p("N", "6").p("S", "5"),
            mid(1.26, 3.36, 4.62, -32.68, -32.32).p("E", "7", "6", "5").p("W", "7", "6", "5").p("U", "8").p("D", "4").p("NS", "787", "6.6", "565"),
            // double ring where the shroud ends
            oct(BORE, 3.15, -24.1, -23.5, "8", "7", "6", "5", "4", '6', '5'),
            oct(BORE, 3.0, -23.5, -23.1, "5", "4", "4", "3", "2", '4', '4'),
            // tube under the wrapping, runs on to the big band
            oct(BORE, 2.7, -23, -8.4, "655566655566655", "544455544455544", "443334443334443", "332223332223332", "222222222222222", '3', '3'),

            // ---- leather and cloth on the bare tube ----
            oct(BORE, 2.98, -22.9, -21.9, "s", "s", "r", "r", "q", 'r', 'r'),
            // loose end of the sling at the front
            mid(1, -3.4, 0.35, -22.75, -22.53).p("N", "R", "S", "R", "R").p("S", "Q", "R", "R", "Q").p("EW", "R").p("D", "Q"),
            sling(1, -22.2, 0.4, -21.1, -1.3, -19.9, -2.35, -18.8, -2.5, -17.8, -1.5, -17.0, -0.3),
            sling(1, -16.7, -0.3, -15.7, -1.9, -14.3, -3.1, -12.6, -3.7, -10.9, -3.5, -9.6, -2.8, -8.7, -0.75),
            // torn cloth, all the way around the tube, ends hanging down on both sides
            oct(BORE, 2.94, -21.7, -20.0, "FE", "EF", "EE", "DE", "DC", 'D', 'D'),
            flaps(1.47, 2.2, -0.9, -21.6, -20.1, 5, new String[]{"EFE", "EED", "DEE", ".DE", "..D"}, new String[]{"FEE", "EFE", "EED", "DE.", "D.."}),
            oct(BORE, 2.96, -19.2, -17.1, "EFF", "FEF", "EFE", "EED", "DDC", 'D', 'D'),
            flaps(1.48, 2.2, -2.3, -19.0, -17.3, 4, new String[]{"EFF", "FEE", "EED", "EDE", "DE.", ".E.", ".D."}, new String[]{"FFE", "EFE", "DEE", ".EE", ".ED", "..D", "..."}),

            // ---- forestock: wood up to the middle of the tube on both sides ----
            trough(3.24, 2.05, -0.35, -16.6, -12.4, new String[]{"lmml", "kkkk", "kkkk", "lmml"}, grain(5, 3, "lm", "kl"), g(5, 4, "jk"), "ijji", '.', '.'),
            trough(3.3, 2.05, -0.8, -12.5, -8.2, new String[]{"mllm", "kkkk", "kkkk", "mllm"}, grain(5, 7, "ml", "lk", "kl"), g(5, 8, "kj"), "jiij", 'i', '.'),
            // cloth on the tube between the straps; the middle strip also goes around the wood
            oct(BORE, 2.92, -15.5, -14.7, "F", "E", "D", null, null, '.', '.'),
            oct(BORE, 2.94, -14.4, -12.8, "EF", "FE", "ED", null, null, '.', '.'),
            trough(3.42, 2.17, -0.44, -14.4, -12.8, new String[]{"EF", "DE", "DE", "FE"}, new String[]{"FE", "EF", "DE"}, "ED", "DC", 'D', 'D'),
            flaps(1.71, 1.6, -1.3, -14.2, -13.0, 3, new String[]{"EF", "FE", "ED", ".D"}, new String[]{"FE", "EE", "DE", "D."}),
            oct(BORE, 2.92, -12.4, -11.6, "E", "F", "E", null, null, '.', '.'),
            // leather straps around wood and tube
            oct(BORE, 3.08, -17.0, -15.9, "s", "s", "r", null, null, 'r', 'r'),
            trough(3.5, 2.12, -0.48, -17.0, -15.9, new String[]{"r", "r"}, new String[]{"s", "r"}, "r", "q", 'q', 'q'),
            oct(BORE, 3.08, -11.3, -10.2, "s", "s", "r", null, null, 'r', 'r'),
            trough(3.52, 2.12, -0.92, -11.3, -10.2, new String[]{"r", "r"}, new String[]{"s", "s", "r"}, "r", "q", 'q', 'q')));

        // ---- big band with the rear sight ears ----
        gun.addAll(List.of(
            oct(1.4, 3.72, -9.2, -7.8, "87", "76", "65", "54", "33", '5', '4'),
            oct(1.4, 3.95, -8.8, -8.2, "8", "7", "6", "5", "4", '6', '5'),
            box(-0.75, -0.3, 3.0, 3.55, -10.9, -8.3).p("E", "567").p("W", "456").p("U", "678").p("D", "333").p("N", "6").p("S", "7").rot(0, 3.2, -10.6, 15, 0, 0),
            box(0.3, 0.75, 3.0, 3.55, -10.9, -8.3).p("W", "567").p("E", "456").p("U", "678").p("D", "333").p("N", "6").p("S", "7").rot(0, 3.2, -10.6, 15, 0, 0),

            // ---- receiver: wood on both sides, steel inside, open port ----
            trough(2.7, 1.3, -1.05, -8.5, 2.2, new String[]{g(10, 11, "lm"), "jjjjjjjjkk", "jjjjjjjjkk", g(10, 12, "ml")}, grain(10, 13, "lm", "kl"), g(10, 14, "jk"), g(10, 15, "ij"), 'i', 'k'),
            // chamber ring, port with its dark inside, rear bridge
            oct(BORE, 2.1, -7.9, -6.9, "7", "6", "5", "4", "3", '4', '3'),
            mid(1.9, 1.0, 1.72, -7, -2.2).p("U", "22222", "11111", "11111", "22222").p("EW", "55554", "44443").p("NS", "3"),
            oct(BORE, 2.0, -2.3, 0.4, "766", "665", "554", "443", "333", '4', '4'),

            // ---- open frame above the bolt: thin rail past the port, clamp, long cap bending down at the rear, two rods below ----
            box(0.42, 1.12, 2.66, 2.94, -7.9, -1.6).p("EW", "656655").p("U", "787776").p("D", "333333").p("NS", "5"),
            box(-0.85, 1.22, 2.52, 3.1, -1.9, -0.7).p("EW", "7", "5").p("U", "8", "7").p("D", "3").p("N", "66", "55").p("S", "55", "44"),
            box(-1.1, -0.72, 1.2, 2.86, -1.75, -0.85).p("EW", "6", "5").p("U", "7").p("NS", "5"),
            box(0.72, 1.1, 1.2, 2.86, -1.75, -0.85).p("EW", "6", "5").p("U", "7").p("NS", "5"),
            mid(1.3, 2.54, 2.88, -0.9, 6.3).p("EW", "6655665").p("U", "7766777", "6777666").p("D", "3333333").p("NS", "5"),
            mid(0.8, 2.87, 3.02, -0.8, 6.1).p("EW", "7776677").p("U", "8877788").p("NS", "6"),
            beam(1.32, 0.56, 6.1, 3.0, 7.22, 2.06).p("EW", "66").p("U", "87", "76").p("D", "33").p("NS", "5"),
            mid(1.3, 0.5, 2.2, 6.68, 7.2).p("EW", "6", "5", "4").p("U", "6").p("D", "3").p("N", "4", "4", "3").p("S", "77", "66", "55"),
            box(-0.6, -0.36, 0.5, 0.74, 1.0, 6.9).p("EW", "566555").p("U", "766777").p("D", "333333"),
            box(0.36, 0.6, 0.5, 0.74, 1.0, 6.9).p("EW", "566555").p("U", "766777").p("D", "333333"),

            // ---- drum magazine: wide steel disc at the back, tapering towards the muzzle, plate and hub ----
            oct(-3.75, 5.2, -2.4, -1.4, "6", "6", "5", "4", "3", '4', '3'),
            oct(-3.75, 4.95, -4.4, -2.4, "77", "76", "66", "55", "44", '5', '4'),
            oct(-3.7, 4.5, -6.2, -4.2, "88", "77", "66", "55", "44", '5', '4'),
            oct(-3.65, 4.0, -7.2, -6.2, "7", "6", "5", "4", "3", '5', '4'),
            mid(1.8, -4.55, -2.75, -7.4, -6.6).p("EW", "4", "3").p("U", "5").p("D", "2").p("N", "44", "33"),
            mid(1.8, -4.65, -2.85, -2.0, -1.2).p("EW", "3", "2").p("U", "4").p("D", "2").p("S", "44", "33"),
            // steel collar between wood and drum, thumb plate on the left side
            mid(3.1, -1.55, -0.55, -7.1, -1.6).p("EW", "776665", "554554").p("U", "777766", "777766").p("D", "333333").p("NS", "66", "44"),
            box(1.5, 1.78, -2.7, -0.6, -4.6, -1.7).p("W", "766", "655", "554").p("E", "444").p("U", "7").p("D", "3").p("NS", "5").rot(1.55, -0.6, 0, 0, 0, 20),

            // ---- trigger guard as an open frame, trigger ----
            mid(0.8, -2.5, -0.9, -1.5, -0.9).p("EW", "6", "5", "4").p("D", "3").p("NS", "4"),
            mid(0.7, -2.85, -2.5, -1.5, 1.4).p("EW", "6655").p("U", "4444").p("D", "3333").p("NS", "5"),
            mid(0.7, -2.8, -0.7, 1.35, 1.7).p("EW", "6", "5").p("U", "4").p("D", "3").p("N", "4").p("S", "6", "5").rot(0, -2.8, 1.4, 14, 0, 0),
            mid(0.3, -2.45, -0.8, -0.1, 0.25).p("EW", "6", "5").p("NS", "5", "4").p("D", "3").rot(0, -0.8, 0, 14, 0, 0)));

        // ---- stock: straight lines, the wrist slopes down, the comb rises again, straight lower edge ----
        gun.addAll(List.of(
            beam(2.5, 1.7, 1.6, 1.28, 6.1, -0.45).p("EW", "mmlll", "lllll", "llkkk").p("U", "llmml", "mmllm").p("D", "j").p("NS", "l", "k"),
            beam(2.14, 0.4, 1.7, 1.45, 6.2, -0.28).p("EW", "mmmll").p("U", "mllmm", "lmmll").p("S", "l"),
            // lower edge from the magazine to the butt
            beam(2.3, 2.22, -1.4, 1.21, 16.0, -3.52).p("EW", "lllllllllkkkkkkkk", "kkkkkkkkkkkkkkkkk", "kkkkkkjjjjjjkkkjj").p("D", "jjjjjjjjjjjjjjjjj", "jjjjjjjjjjjjjjjjj").p("NS", "k", "j"),
            beam(1.7, 0.35, 0.4, -1.45, 16.0, -5.7).p("EW", "jjjjjjjjjjjjjjjj").p("D", grain(16, 24, "ij", "ij")).p("NS", "i"),
            // comb and butt
            beam(2.36, 1.8, 5.6, -0.5, 8.3, 0.0).p("EW", "lmm", "lll").p("U", "lmm", "mml").p("NS", "l", "k"),
            beam(2.42, 3.6, 8.1, 0.0, 16.0, -0.55).p("EW", "mmmmmlmm", "lllllmml", "llllllll", "llkkkkkk").p("U", "lmmmmlmm", "mmmllmmm").p("D", "j").p("NS", "l", "k"),
            beam(1.9, 0.4, 7.6, 0.14, 15.75, -0.38).p("EW", "mmmmmmmm").p("U", "mmmllmmm", "lmmmmmml").p("NS", "l"),
            // leather strap around the comb, strap back to the pad, steel buckle
            beam(2.62, 2.6, 9.6, 0.02, 10.7, -0.05).p("EW", "S", "S", "R").p("U", "S").p("D", "Q").p("NS", "S", "R", "Q"),
            beam(2.06, 0.4, 9.6, 0.22, 10.7, 0.15).p("EW", "S").p("U", "S").p("NS", "R"),
            beam(2.58, 0.85, 10.6, -1.85, 15.9, -2.22).p("EW", "SSSS", "RRRR").p("U", "RRRR").p("D", "QQQQ").p("NS", "R"),
            beam(2.68, 1.0, 9.35, -1.75, 10.95, -1.86).p("EW", "666", "5.5", "444").p("U", "7").p("D", "3").p("NS", "5"),
            // steel butt plate like on the Mosin-Nagant
            beam(2.62, 5.82, 15.7, -0.31, 17.0, -0.4).p("EW", "6", "5", "5", "4", "4").p("U", "6", "7").p("D", "3").p("N", "4").p("S", "66", "55", "45", "54", "44")));
        bone("gun", "root", v(0, 1.5, 1), null, all(gun.toArray()));

        // bolt: does not turn, slides straight back 4 units inside the frame, together with the rod and the handle on the right side
        bone("bolt", "gun", v(0, BORE, -3), null, all(
            oct(BORE, 1.42, -7, 1.0, "78777767", "67766656", "56655545", "45544434", "33333333", '3', '4'),
            oct(BORE, 1.0, 0.9, 1.9, "6", "6", "5", "4", "3", '.', '4'),
            // cocking knob
            oct(BORE, 1.5, 1.8, 2.4, "8", "7", "6", "5", "4", '5', '7'),
            // rod along the side, handle with its knob
            box(-1.72, -1.24, 1.42, 1.9, -7.3, 0.9).p("EW", "66776667").p("U", "77887778").p("D", "44444444").p("NS", "5"),
            box(-1.4, -0.6, 1.5, 1.8, -1.2, -0.5).p("U", "6").p("D", "3").p("NS", "5"),
            box(-2.2, -1.6, 1.3, 1.75, -2.25, -1.75).p("EW", "6").p("U", "7").p("D", "4").p("NS", "6"),
            box(-3.0, -2.1, 1.0, 1.9, -2.45, -1.55).p("E", "7").p("W", "5").p("U", "8").p("D", "5").p("N", "7").p("S", "6")));

        // stripper clip standing in the clip guide with five rounds; hidden unless a clip is being loaded (AvtomatClipAdjuster)
        bone("clip", "gun", v(0, 2.2, -4), null,
            mid(0.44, 2.08, 5.52, -4.22, -3.78).p("EW", "7", "6", "6", "5").p("U", "7").p("D", "4").p("NS", "7", "6", "6", "5"));
        Cube[] r = new Cube[5];
        for (int i = 0; i < 5; i++) r[i] = round(1.9 + 0.58 * i);
        bone("clip_rounds", "clip", v(0, 2.2, -5.5), null, r);
        // single round between the fingers, hidden unless rounds are loaded one by one
        bone("cartridge", "gun", v(0, 2.4, -5.5), null, round(1.9));

        // scope mount, 40 degrees to the left around the bore axis like on the Mosin-Nagant, further out because of the thick tube
        bone("attachment_optic", "gun", v(1.16, 3.13, -8), v(0, 0, 40));
        bone("attachment_bayonet", "gun", v(0, 0.2, -33), null);
        bone("attachment_muzzle", "gun", v(0, BORE, -35.7), null);
    }
    /** brass case, copper bullet at the front */
    static Cube round(double y) {
        return mid(0.56, y + 0.22, y + 0.78, -6.78, -4.22).p("EW", "cyz").p("U", "czz").p("D", "cxx").p("N", "c").p("S", "y");
    }

    public static void main(String[] a) throws Exception {
        model();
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
        Path root = Path.of(a[0]);
        ImageIO.write(tex, "png", root.resolve("textures/item/avtomat.png").toFile());
        Files.writeString(root.resolve("geo/item/avtomat.geo.json"), json());
        System.out.println("cubes " + cubes + ", texture rows used " + (y + h));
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
    static String json() {
        StringBuilder s = new StringBuilder("{\n\t\"format_version\": \"1.12.0\",\n\t\"minecraft:geometry\": [\n\t\t{\n\t\t\t\"description\": {\n"
            + "\t\t\t\t\"identifier\": \"geometry.avtomat\",\n\t\t\t\t\"texture_width\": " + TEX + ",\n\t\t\t\t\"texture_height\": " + TEX + ",\n"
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
