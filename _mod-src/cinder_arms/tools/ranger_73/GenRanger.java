import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/**
 * Generates geo + texture of the Ranger and the Frontier (Winchester 73, lever action): same gun, the Frontier has no long magazine tube.
 * (skeleton of Iron's musket, own model). Usage (from _mod-src/cinder_arms): java tools/ranger_73/GenRanger.java src/main/resources/assets/cinder_arms
 *
 * Units: z runs from the muzzle (-36) to the butt (17), -x is the right side of the gun, the bore axis is y 1.75.
 * Every face has its own piece of texture, painted with rows of palette characters (any size, stretched over the face):
 * sides: a string runs from the muzzle end to the butt end, rows from top to bottom;
 * up/down: the same string direction, rows from the right to the left side of the gun;
 * front/back: strings run from the right to the left side, rows from top to bottom. Faces without paint do not exist.
 */
public class GenRanger {
    static final Map<Character, Integer> PAL = new HashMap<>();
    static {
        String[] p = {
            // wood, orange-brown
            "h24140d", "i35200f", "j462a1b", "k573524", "l68422d", "m7a5039",
            // steel (musket), 0 = bore
            "0130811", "1282629", "23b3a3b", "3504f50", "4595d5f", "56e7174", "6868b90", "7a3a8ad", "8bcc0c3",
            // brass (clockwork rifle), copper
            "x73582f", "yae8446", "zd79d46", "c9a5636"};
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
    /** Flat pixel drawing like on Iron's guns: exactly one pixel per unit, seen from both sides, '.' = transparent. */
    static Cube flat(double x, double y, double z, String... rows) { return new Cube(x - 0.001, y, z, x + 0.001, y + rows.length, z + rows[0].length()).p("EW", rows); }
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
    /** Flat bar through the points z, y (thickness th around the line), top/bottom shading by direction. */
    static List<Cube> bar(double w, double th, String side, double... zy) {
        List<Cube> l = new ArrayList<>();
        for (int i = 0; i + 3 < zy.length; i += 2) {
            double z0 = zy[i], y0 = zy[i + 1], z1 = zy[i + 2], y1 = zy[i + 3];
            double len = Math.hypot(z1 - z0, y1 - y0), k = th * 0.32;
            l.add(mid(w - 0.015 * (i / 2 % 3), y0 - th / 2, y0 + th / 2, z0 - k, z0 + len + k).rot(0, y0, z0, Math.toDegrees(Math.atan2(y1 - y0, z1 - z0)), 0, 0)
                .p("EW", "" + side.charAt(i / 2 % side.length())).p("U", "7").p("D", "4").p("NS", "5"));
        }
        return l;
    }
    /** Beam whose lower edge runs from (z0, y0) to (z1, y1), thick upwards. */
    static Cube under(double w, double thick, double z0, double y0, double z1, double y1) {
        return mid(w, y0, y0 + thick, z0, z0 + Math.hypot(z1 - z0, y1 - y0)).rot(0, y0, z0, Math.toDegrees(Math.atan2(y1 - y0, z1 - z0)), 0, 0);
    }

    /** Hanging ring on the left side: eight short bars around (z, y). */
    static List<Cube> ring(double x, double y, double z, double r) {
        List<Cube> l = new ArrayList<>(); String s = "87665667";
        double h = r * 0.4142 + 0.05;
        for (int i = 0; i < 8; i++) l.add(box(x - 0.08, x + 0.08, y + r - 0.12, y + r + 0.12, z - h, z + h).rot(x, y, z, 45 * i, 0, 0).p("EW", "" + s.charAt(i)).p("UD", "6").p("NS", "5"));
        return l;
    }

    static void model(boolean longTube) {
        bone("root", null, v(0, 2.45, 1.075), null);
        bone("right_arm", "root", v(0,0,0), null);
        bone("left_arm", "root", v(0,0,0), null);

        List<Object> gun = new ArrayList<>(List.of(
            // ---- barrel, black muzzle, flat blade sight ----
            oct(BORE, 1.4, -34.5, -7, "5556555655555", "4445444444544", "3344433334433", "3333333333333", "2222222222222", '0', '3'),
            flat(0, 2.35, -33.6, "56"),
            // rear sight: leaf with notch
            mid(0.86, 2.36, 2.64, -10.6, -8.2).p("EW", "5665").p("U", "6776", "5445", "6776").p("NS", "5"),
            mid(0.86, 2.6, 3.0, -8.75, -8.4).p("EW", "6").p("U", "7").p("NS", "7.7", "666"),

            // ---- forestock: wood up to the middle of the barrel, steel cap tapering towards the muzzle ----
            trough(2.4, 1.85, -0.72, -18.9, -7.4, new String[]{g(12, 21, "lm"), "jjjjjjjjjjjj", "jjjjjjjjjjjj", g(12, 22, "ml")},
                grain(12, 23, "ml", "lk", "kl"), g(12, 24, "kj"), g(12, 25, "ij"), 'i', '.'),
            trough(2.46, 1.95, -0.78, -19.6, -18.8, new String[]{"6", "5", "5", "6"}, new String[]{"6", "5"}, "4", "3", '5', '4'),
            trough(2.1, 1.75, -0.5, -20.1, -19.5, new String[]{"6", "5", "5", "6"}, new String[]{"6", "5"}, "4", "3", '4', '4'),
            oct(0.6, 1.94, -20.12, -19.6, "6", "5", "5", "4", "3", '4', '4')));
        if (longTube) gun.addAll(List.of(
            // ---- magazine tube below the barrel with its band ----
            oct(0.5, 1.24, -34.2, -20, "5555555", "4454445", "4443444", "3333333", "2222222", '4', '3'),
            oct(0.5, 1.48, -31.2, -30.5, "7", "6", "6", "5", "3", '5', '4'),
            mid(1.1, 0.6, 1.5, -31.15, -30.55).p("EW", "6").p("NS", "5")));
        else gun.add(oct(0.55, 1.5, -20.35, -19.6, "6", "5", "5", "4", "3", '5', '4'));

        gun.addAll(List.of(
            // ---- receiver: front collar, tall block with the open port on top, long side plates ----
            mid(2.7, -0.95, 2.62, -7.6, -6.6).p("EW", "76", "65", "54", "54", "43").p("U", "66", "77", "66").p("D", "22").p("NS", "555", "444", "333"),
            // side walls next to the carrier, front wall
            box(-1.24, -0.78, -1.25, 2.5, -6.7, -4.4).p("E", "6666", "5555", "4445", "4444", "4444", "3333").p("W", "3").p("U", "6776").p("D", "2222").p("NS", "4"),
            box(0.78, 1.24, -1.25, 2.5, -6.7, -4.4).p("W", "6666", "5555", "4445", "4444", "4444", "3333").p("E", "3").p("U", "6776").p("D", "2222").p("NS", "4"),
            mid(1.6, -0.9, 2.5, -6.8, -6.45).p("U", "6").p("NS", "3").p("D", "3"),
            // long part up to the hammer
            mid(2.4, -1.3, 2.5, -4.6, -0.9).p("EW", "666666", "555555", "445554", "444444", "444444", "333333").p("U", "555555", "444444", "444444", "555555").p("D", "222222").p("N", "3").p("S", "4"),
            // sloping tang part, meets the wrist
            beam(2.38, 2.1, -1.5, 2.5, 1.7, 0.86).p("EW", "6666", "5555", "4445", "4444").p("U", "6665", "4444", "4444", "6665").p("D", "2").p("NS", "4"),
            under(2.36, 2.0, -1.3, -1.24, 1.0, -1.72).p("EW", "4444", "3333").p("D", "22222").p("NS", "3"),
            // rear edge ring of the frame
            beam(2.52, 2.66, 1.3, 1.02, 1.85, 0.8).p("EW", "7", "6", "6", "5", "4").p("U", "7", "6", "7").p("D", "3").p("NS", "4"),

            // ---- trigger ----
            flat(0.05, -2.6, -1, "3", "4").rot(0, -1, -0.5, -12, 0, 0),

            // ---- stock: wrist, comb with its step, long straight lower edge ----
            beam(2.16, 2.3, 1.6, 0.76, 6.0, -0.73).p("EW", "mmllmm", "llllll", "llkkll", "kkkkkk").p("U", "lmmmml", "mmllmm", "lmmmml").p("D", "j").p("NS", "l", "k"),
            // steel tang on top of the wrist
            beam(0.9, 0.3, 1.8, 0.8, 4.6, -0.15).p("U", "5665", "6776").p("EW", "5555").p("NS", "6"),
            beam(2.1, 1.6, 5.3, -0.62, 6.9, -0.3).p("EW", "lm", "ll").p("U", "mm", "lm").p("NS", "l"),
            beam(2.2, 2.9, 6.7, -0.28, 14.75, -1.27).p("EW", "mmmmllmm", "lmmmmmml", "llllmmll", "kllllllk").p("U", "lmmmmllm", "mmllmmmm", "lmmmmllm").p("D", "j").p("NS", "l", "k"),
            under(2.12, 1.9, 1.75, -1.85, 13.8, -5.85).p("EW", "lllllllllllll", "kkkklllllkkkk", "kjjkkkkkkjjkk").p("D", "jjjjjjjjjjjjj", "ijjjijjjijjji").p("NS", "k", "j"),
            under(2.1, 0.75, 12.0, -5.25, 14.45, -6.06).p("EW", "kjj").p("D", "jij", "jji").p("NS", "j"),
            under(2.1, 1.4, 12.0, -5.25, 14.2, -5.98).p("EW", "kkj", "kkk").p("NS", "j"),
            // toe of the butt, crescent butt plate
            mid(2.08, -5.9, -3.0, 13.55, 14.42).rot(0, -3.3, 14.45, 15, 0, 0).p("EW", "lk", "kk", "kj").p("D", "i").p("S", "4"),
            mid(2.34, -3.7, -1.16, 14.4, 14.85).rot(0, -1.2, 14.8, -7, 0, 0).p("EW", "7", "6", "5").p("U", "7").p("D", "4").p("N", "4").p("S", "66", "55", "45"),
            mid(2.3, -6.42, -3.2, 14.12, 14.57).rot(0, -3.4, 14.4, 15, 0, 0).p("EW", "5", "5", "4", "4").p("U", "5").p("D", "3").p("N", "4").p("S", "45", "54", "44", "33"),
            // sling swivel under the butt
            mid(0.44, -5.05, -4.5, 9.5, 9.95).p("EW", "6", "5").p("NS", "6", "5").p("D", "4"),
            mid(1.0, -6.1, -4.9, 9.64, 9.82).p("N", "6666", "6..6", "5..5", "5555").p("S", "6666", "6..6", "5..5", "5555").p("EW", "5").p("U", "6").p("D", "4"),
            // saddle ring on the left side of the frame
            box(1.18, 1.42, 0.62, 0.98, 0.02, 0.5).p("EW", "6").p("UDNS", "5"),
            ring(1.36, 0.1, 0.26, 0.62)));
        bone("gun", "root", v(0, 1.5, 1), null, all(gun.toArray()));

        // brass carrier between the side walls: seen from above and below, lifts the round when the lever is open
        bone("carrier", "gun", v(0, 0, -5.4), null, all(
            mid(1.58, -1.42, 1.9, -6.46, -4.55).p("U", "xzzx", "yzzy", "xxxx", "yzzy", "xzzx").p("D", "xyyx", "yyyy", "xyyx").p("EW", "y", "x").p("NS", "yzy", "yyy", "xxx")));
        // dust cover with the bolt behind it, slides back together with the lever
        bone("bolt", "gun", v(0, 2.5, -3), null, all(
            mid(1.3, 2.3, 2.76, -5.0, -1.7).p("EW", "66665", "44444").p("U", "67776", "56665", "67776").p("D", "3").p("NS", "5"),
            mid(0.8, 2.74, 2.88, -4.6, -2.2).p("EW", "7").p("U", "8778").p("NS", "6"),
            oct(BORE - 0.1, 0.9, -4.7, -1.8, "8", "7", "6", "5", "4", '6', '5')));
        // loading gate on the right side with its scooped recess
        gun.clear();
        bone("gate", "gun", v(-1.2, 0.4, -2.9), null,
            box(-1.32, -1.18, -0.1, 0.95, -4.4, -2.5).p("E", "55677", "23456", "44566").p("U", "7776").p("D", "3333").p("NS", "5").p("W", "3"));
        // hammer: body between the sides, spur bending back; model position = lowered
        bone("hammer", "gun", v(0, 0.6, 0.1), null, flat(0, 1, -1, ".54", "45.", "34."));
        // lever: trigger guard and hand loop in one piece, turns down and forward around its front end
        bone("lever", "gun", v(0, -1.15, -2.1), null, flat(0, -5, -3,
            "3.......",
            "43.4554.",
            ".4453..4",
            "....4354"));
        // round between the fingers while loading, otherwise inside the frame
        bone("cartridge", "gun", v(0, 0.4, -3.6), null, mid(0.56, 0.12, 0.68, -4.4, -2.5).p("EW", "cyyz").p("U", "czzz").p("D", "cxxx").p("N", "c").p("S", "y"));

        bone("attachment_optic", "gun", v(0.8, 2.71, -8), v(0, 0, 40));
        bone("attachment_bayonet", "gun", v(0, 0.5, -31), null);
        bone("attachment_muzzle", "gun", v(0, BORE, -34.2), null);
    }

    public static void main(String[] a) throws Exception { write(a[0], "ranger_73", true); write(a[0], "frontier_73c", false); }
    static void write(String dir, String name, boolean longTube) throws Exception {
        BONES.clear();
        model(longTube);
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
