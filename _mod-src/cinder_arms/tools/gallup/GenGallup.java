import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/**
 * Generates geo + texture of the Gallup Shotgun (side-by-side with a four-chamber cylinder and an underlever), drawn in the
 * style of Iron's musket and blunderbuss: few boxes, about one pixel per unit, barrels and chambers are boxes turned by 45 degrees.
 * Usage (from _mod-src/cinder_arms): java tools/gallup/GenGallup.java src/main/resources/assets/cinder_arms
 *
 * Units: z runs from the muzzle (-32) to the butt (17), -x is the right side of the gun, the barrels lie at y BARREL.
 * Every face has its own piece of texture, painted with rows of palette characters:
 * sides: a string runs from the muzzle end to the butt end, rows from top to bottom;
 * up/down: the same string direction, rows from the right to the left side of the gun;
 * front/back: strings run from the right to the left side, rows from top to bottom. Faces without paint do not exist.
 */
public class GenGallup {
    static final Map<Character, Integer> PAL = new HashMap<>();
    static {
        String[] p = {
            // stock, dark red-brown; g h = chequering
            "a1c0a06", "b2a110a", "c3a190f", "d4c2214", "e5f2c1a", "f713722", "g1a100d", "h2b1c17",
            // browned barrels
            "i1d1613", "j2a201b", "k372a23", "l45362d", "m55443a",
            // dark steel, 0 = bore
            "0130811", "1221e20", "22e2b2e", "33c3a3d", "44c4b4e", "55f5f62", "6757578",
            // old bronze
            "u5a4526", "v73582f", "w8f6c3a", "xa57f42", "ybb8f49", "zcf9f50"};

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
    /** symmetric box */
    static Cube mid(double w, double y0, double y1, double z0, double z1) { return new Cube(-w / 2, y0, z0, w / 2, y1, z1); }
    /** Flat pixel drawing like on Iron's guns: exactly one pixel per unit, seen from both sides, '.' = transparent. */
    static Cube flat(double x, double y, double z, String... rows) { return new Cube(x - 0.001, y, z, x + 0.001, y + rows.length, z + rows[0].length()).p("EW", rows); }
    static Cube box(double x0, double x1, double y0, double y1, double z0, double z1) { return new Cube(x0, y0, z0, x1, y1, z1); }

    record Bone(String name, String parent, double[] pivot, double[] rot, List<Cube> cubes) {}
    static final List<Bone> BONES = new ArrayList<>();
    static void bone(String n, String parent, double[] piv, double[] rot, Cube... c) { BONES.add(new Bone(n, parent, piv, rot, List.of(c))); }
    static double[] v(double a, double b, double c) { return new double[]{a,b,c}; }

    /** Beam whose upper edge runs from (z0, y0) to (z1, y1), thick downwards. */
    static Cube beam(double w, double thick, double z0, double y0, double z1, double y1) {
        double len = Math.hypot(z1 - z0, y1 - y0);
        return mid(w, y0 - thick, y0, z0, z0 + len).rot(0, y0, z0, Math.toDegrees(Math.atan2(y1 - y0, z1 - z0)), 0, 0);
    }
    static Cube[] all(Object... parts) {
        List<Cube> l = new ArrayList<>();
        for (Object o : parts) if (o instanceof Cube c) l.add(c); else for (Object c : (List<?>) o) l.add((Cube) c);
        return l.toArray(new Cube[0]);
    }
    /** Beam whose lower edge runs from (z0, y0) to (z1, y1), thick upwards. */
    static Cube under(double w, double thick, double z0, double y0, double z1, double y1) {
        return mid(w, y0, y0 + thick, z0, z0 + Math.hypot(z1 - z0, y1 - y0)).rot(0, y0, z0, Math.toDegrees(Math.atan2(y1 - y0, z1 - z0)), 0, 0);
    }

    static final double BARREL = 2.2, SIDE = 1.1, AXIS = BARREL - SIDE;

    /** Tube along z: a box turned by 45 degrees like Iron's barrels, r = up right, l = up left, dl / dr = down left / right. */
    static Cube tube(double x, double y, double d, double z0, double z1, String[] r, String[] l, String[] dl, String[] dr) {
        return box(x - d / 2, x + d / 2, y - d / 2, y + d / 2, z0, z1).rot(x, y, 0, 0, 0, 45).p("E", r).p("U", l).p("W", dl).p("D", dr);
    }
    static String[] s(String... rows) { return rows; }

    /** One of the four barrels of the cylinder: bore in front, open chamber at the back. */
    static Cube chamber(double x, double y) {
        return tube(x, y, 1.7, -12, -6, s("lmmllk", "klllkk"), s("klllkk", "lmmllk"), s("jkkkjj", "ijjjji"), s("ijjjji", "jkkkjj")).p("N", "kj", "ji").p("S", "kj", "ji");
    }
    /** Brass cap of the breech behind a chamber, its pin is the dark pixel in the middle of the back. */
    static Cube cap(double x, double y, double z1) {
        return tube(x, y, 1.72, -6, z1, s("zy", "yx"), s("yx", "zy"), s("xw", "wv"), s("wv", "xw")).p("S", "yxx", "x4w", "xww");
    }

    static Cube head(double x, double y) { return tube(x, y, 1.1, -6.4, -5.95, s("y"), s("y"), s("x"), s("x")).p("S", "z"); }

    static void model() {
        bone("root", null, v(0, 2.45, 1.075), null);
        bone("right_arm", "root", v(0,0,0), null);
        bone("left_arm", "root", v(0,0,0), null);

        String[] lit = {"kklllllkkllllmmllllk", "kkkkllkkkkkklllkkkkk"}, low = {"jjjkkkjjjjkkkkkjjjkj", "ijjjjjiijjjjjjiiijjj"};
        bone("gun", "root", v(0, 1.5, 1), null,
            // ---- two barrels side by side with a rib between them, black muzzles, blade sight ----
            tube(-SIDE, BARREL, 1.5, -32, -12, lit, s(lit[1], lit[0]), low, s(low[1], low[0])).p("NS", "00", "00"),
            tube(SIDE, BARREL, 1.5, -32, -12, lit, s(lit[1], lit[0]), low, s(low[1], low[0])).p("NS", "00", "00"),
            mid(1, BARREL - 0.4, BARREL + 0.5, -32, -12).p("U", "jkkjkkkjjkkkjkkjkkkj").p("D", "i").p("NS", "0"),
            flat(0, BARREL + 0.5, -31, "45"),

            // ---- forestock: chequered, thinner towards the muzzle ----
            mid(2.6, -0.4, BARREL - 0.6, -19, -13).p("EW", "hghghb", "ghghgb").p("U", "cbbbbb", "aaaaaa", "aaaaaa", "cbbbbb").p("D", "bghghb", "bhghgb", "bghghb").p("NS", "b"),
            mid(2, 0.3, BARREL - 0.6, -24, -19).p("EW", "bcdcb").p("U", "b").p("D", "abcba", "abbba").p("N", "a").p("S", "b"),

            // ---- frame: front plate, trough under the cylinder ----
            mid(3, -2, BARREL - 0.7, -13, -12).p("EW", "y", "x", "w", "v").p("U", "x").p("D", "v").p("N", "xyx", "wxw", "wwv", "vvu").p("S", "v"),
            mid(3, -2, -1.2, -12, -4).p("EW", "xyyxxywx").p("U", "wvvvvvvw", "vuuuuuuv", "wvvvvvvw").p("D", "vwvvwvvu", "wwxwwvwv", "vwvvwvvu").p("S", "v"),

            // ---- breech: caps behind three chambers, open at the lower right ----
            cap(-SIDE, BARREL, -4.4), cap(SIDE, BARREL, -4.4), cap(SIDE, BARREL - 2 * SIDE, -4.4),
            // middle of the breech with the dark head of the cylinder axis
            mid(1.4, 0.9, 2.5, -6, -3.9).p("U", "yx", "xw").p("EW", "xw", "wv").p("S", "33", "21").p("D", "v"),
            // left wall next to the loading port, its floor
            box(-0.3, 1.32, -1.9, 1.2, -6, -2.6).p("W", "yxx", "xwx", "wvw").p("E", "vuv", "uuv", "vvv").p("D", "vwv").p("N", "v"),
            // ---- frame behind the port, slopes down to the wrist ----
            beam(2.6, 3, -4.2, 2.1, 1.8, 0.75).p("EW", "zyyyxy", "yxwwwx", "xwvvww").p("U", "yyxxyx", "xwwwwx", "yyxxyx").p("D", "vwvvwv").p("NS", "wvw", "vuv", "uuu"),
            // dark block that carries the hammers
            beam(1.4, 0.8, -3.6, 2.5, -0.6, 1.75).p("EW", "323").p("U", "433", "344").p("NS", "3"),
            // triggers one behind the other
            flat(0, -3.4, -1.5, "3", "4").rot(0, -1.5, -1, -8, 0, 0),
            flat(0, -3.7, 0.2, "3", "4").rot(0, -1.5, 0.7, -8, 0, 0),

            // small lever of the loading port on the right side
            flat(-1.5, -1.3, -5.2, "..45", "455."),

            // ---- stock: chequered wrist with brass rosettes, comb with its step, dark butt plate ----
            beam(2.2, 2.6, 1.6, 0.75, 7.6, -1.45).p("EW", "bzyhgh", "gyxghg", "bghghb").p("U", "bhghgb", "hghghg", "bhghgb").p("D", "aabaab").p("NS", "a"),
            beam(2, 3.2, 7, -0.55, 16.2, -1.85).p("EW", "bcdccdccb", "cdeedeedc", "deffeeedc").p("U", "bcddcdccb", "cddcdddcb").p("D", "a").p("NS", "b"),
            under(1.98, 3, 6.4, -3.65, 14.8, -7.1).p("EW", "deefeeedcb", "cddeeddccb", "bbccbbcbba").p("D", "abbabbbaba", "bbabbabbab").p("NS", "b"),
            mid(1.96, -7.25, -4, 14, 15.7).p("EW", "cb", "cb", "ba").p("D", "a").p("S", "a"),
            mid(2.04, -7.6, -1.9, 15.6, 16.6).p("EW", "3", "3", "2", "2", "2", "1").p("U", "3").p("D", "1").p("S", "33", "32", "22", "23", "22", "11"));

        // four chambers around the axis, turns by 90 degrees per lever stroke
        bone("cylinder", "gun", v(0, AXIS, -9), null, chamber(-SIDE, BARREL), chamber(SIDE, BARREL), chamber(-SIDE, BARREL - 2 * SIDE), chamber(SIDE, BARREL - 2 * SIDE));
        // cartridge in the open chamber at the lower right, the hand brings a new one while loading
        bone("cartridge", "cylinder", v(-SIDE, BARREL - 2 * SIDE, -8), null,
            tube(-SIDE, BARREL - 2 * SIDE, 1.1, -8.95, -5.95, s("ffz"), s("eey"), s("ddx"), s("eey")).p("N", "d").p("S", "z"));

        // cartridge heads in the other three chambers, seen in the port when the cylinder turns
        bone("rounds", "cylinder", v(0, AXIS, -6), null, head(-SIDE, BARREL), head(SIDE, BARREL), head(SIDE, BARREL - 2 * SIDE));
        // brass slider in front of the port
        bone("slider", "gun", v(-1.35, 0.6, -3), null, box(-1.45, -1.25, 0.1, 1.1, -4.6, -1.6).p("E", "zyx").p("UDNS", "w"));

        // hammers side by side; model position = fallen
        String[] hammer = {"4...", "45.5", ".454", ".34."};
        bone("hammer_right", "gun", v(-0.75, 1.8, -2), null, flat(-0.75, 1.6, -4, hammer));
        bone("hammer_left", "gun", v(0.75, 1.8, -2), null, flat(0.75, 1.6, -4, hammer));

        // trigger guard and finger loop in one piece, swings down and forward around its front end
        bone("lever", "gun", v(0, -1.6, -3.6), null, flat(0, -5.6, -4,
            "44.........",
            ".4....4555.",
            ".45..54...5",
            "..4554.555.").rot(0, -1.6, -3.6, -9, 0, 0));

        bone("attachment_optic", "gun", v(0, BARREL + 0.5, -17), null);
        bone("attachment_bayonet", "gun", v(0, BARREL - 1.2, -29), null);
        bone("attachment_muzzle", "gun", v(0, BARREL, -31.9), null);
    }

    public static void main(String[] a) throws Exception { write(a[0], "gallup"); }
    static void write(String dir, String name) throws Exception {
        BONES.clear();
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
