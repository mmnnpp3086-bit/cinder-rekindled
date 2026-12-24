import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/**
 * Generates geo + texture of the Falli (FN FAL prototype in .30 Carbine with the barrel cut off in front of the handguard),
 * drawn in the style of Iron's musket and blunderbuss: few boxes, about one pixel per unit, round parts are boxes turned by 45 degrees.
 * Usage (from _mod-src/cinder_arms): java tools/falli/GenFalli.java src/main/resources/assets/cinder_arms
 *
 * Units: z runs from the muzzle (-26) to the butt (17), -x is the right side of the gun, the bore lies at y BORE.
 * Every face has its own piece of texture, painted with rows of palette characters:
 * sides: a string runs from the muzzle end to the butt end, rows from top to bottom;
 * up/down: the same string direction, rows from the right to the left side of the gun;
 * front/back: strings run from the right to the left side, rows from top to bottom. Faces without paint do not exist.
 */
public class GenFalli {
    static final Map<Character, Integer> PAL = new HashMap<>();
    static {
        String[] p = {
            // stock and handguard, dark red-brown
            "a21100b", "b2f1810", "c3d2014", "d4b2818", "e5a311d", "f683b23",
            // pistol grip, a bit lighter
            "g3d2316", "h52311c", "i633e24", "j724a2c",
            // parkerized steel, grey with a touch of olive, 0 = bore
            "00a0a09", "11c1c1a", "22a2a27", "3373733", "444443f", "552524c", "6616159", "7717168",
            // brass of the cartridges on top of the magazine
            "ya57f42", "zcf9f50"};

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

    static final double BORE = 1.6;

    /** Tube along z: a box turned by 45 degrees like Iron's barrels, r = up right, l = up left, dl / dr = down left / right. */
    static Cube tube(double y, double d, double z0, double z1, String[] r, String[] l, String[] dl, String[] dr) {
        return mid(d, y - d / 2, y + d / 2, z0, z1).rot(0, y, 0, 0, 0, 45).p("E", r).p("U", l).p("W", dl).p("D", dr);
    }
    static String[] s(String... rows) { return rows; }

    static void model() {
        bone("root", null, v(0, 2.45, 1.075), null);
        bone("right_arm", "root", v(0,0,0), null);
        bone("left_arm", "root", v(0,0,0), null);

        bone("gun", "root", v(0, 1.5, 1), null,
            // ---- all that is left of the barrel: a short black muzzle in front of the dark handguard cap ----
            tube(BORE, 1.1, -26, -24.7, s("44"), s("43"), s("33"), s("32")).p("N", "0"),
            tube(BORE, 1.7, -24.8, -24, s("5", "4"), s("5", "4"), s("3", "3"), s("3", "2")).p("N", "44", "33").p("S", "3"),
            // front sight, flat
            flat(0, 2.4, -24.6, "5.", "54"),

            // ---- handguard: round wood with grooves (only painted), thinner towards the muzzle ----
            tube(BORE, 2, -24, -18, s("ecfcec", "dbecdb"), s("dbecdb", "ecfcec"), s("cbdbcb", "bacabb"), s("bacabb", "cbdbcb")).p("N", "bb", "ab"),
            tube(BORE, 2.3, -18, -11, s("fcfcecf", "ecdbdbe"), s("ecdbdbe", "fcfcecf"), s("dbdbcbd", "cacabac"), s("cacabac", "dbdbcbd")).p("N", "cb", "bb"),

            // ---- receiver: flat cover over the whole length, step along the side, slot of the charging handle on the left ----
            mid(1.8, 2, 3, -11, 3).p("E", "45544445544454").p("W", "45544445544454").p("U", "56655566555665", "45544455444554").p("N", "44").p("S", "44"),
            mid(2.2, 0, 2, -11.5, 3).p("E", "445554444455444", "334443333344433").p("W", "422222222255444", "334443333344433").p("U", "555655555565555", "555555655555565")
                .p("D", "222222222222222").p("N", "44", "33").p("S", "33", "22"),
            mid(2, -1, 0, -9.5, 2.6).p("EW", "433343333432").p("D", "223222222322", "222322222232").p("N", "33").p("S", "22"),

            // rear sight: small plate with a hole
            new Cube(-0.75, 3, 1.4, 0.75, 4.5, 1.8).p("NS", "565", "5.5", "454").p("EW", "5", "5", "4").p("U", "666"),

            // ---- trigger guard and trigger, flat ----
            flat(0, -3, -4.6, "4....", ".4444"),
            flat(0, -2.4, -2.6, "5", "4").rot(0, -1, -2, -8, 0, 0),

            // ---- pistol grip, leans back ----
            mid(1.8, -6.6, -0.6, -0.7, 1.9).rot(0, -0.8, 0.6, 26, 0, 0).p("EW", "hih", "iji", "iji", "hih", "hig", "ghg").p("N", "h", "i", "i", "h", "h", "g").p("S", "g", "h", "h", "g", "g", "g").p("D", "ggg", "ggg"),

            // ---- stock: straight, gets much taller towards the butt, sling slot with its steel bar, cut off square ----
            beam(2, 3, 2.8, 2.5, 16.4, 0.65).p("EW", "cdddcddedddcdc", "deeeddeeefeeed", "deefeeeffeeedd").p("U", "cddccdddcddcdd", "bccbccccbccbcc").p("NS", "b"),
            under(1.98, 2.9, 2.8, -0.6, 15.6, -4.96).p("EW", "deeeffeeddeeed", "cddeeeddcdaadc", "bccddccccb44cb").p("D", "abbabbbabbabba", "bbabbabbbabbab").p("NS", "b"),
            mid(2.02, -5.1, 0.6, 15.4, 17).p("EW", "d", "e", "e", "d", "c", "b").p("U", "c").p("D", "a").p("N", "b").p("S", "cc", "dc", "cd", "cc", "bc", "bb"));

        // charging handle on the left side, z +5 = locked back
        bone("charging_handle", "gun", v(1.1, 1.5, -9.5), null,
            new Cube(1.05, 1.1, -10, 2.1, 1.9, -9).p("EW", "6").p("U", "7").p("D", "4").p("N", "6").p("S", "5"));

        // magazine, straight, leans a little forward; two cartridges are painted on its open top
        bone("magazine", "gun", v(0, -0.5, -6.5), v(-4, 0, 0),
            mid(1.6, -7, 0, -8.6, -4.6).p("EW", "4343", "4353", "4353", "4353", "4353", "4353", "3333").p("N", "4", "4", "4", "4", "4", "4", "3").p("S", "3", "3", "3", "3", "3", "3", "2").p("U", "2yz2").p("D", "2222"));

        bone("attachment_optic", "gun", v(0, 3, -5.5), null);
        bone("attachment_bayonet", "gun", v(0, 0.4, -23), null);
        bone("attachment_muzzle", "gun", v(0, BORE, -25.8), null);
    }

    public static void main(String[] a) throws Exception { write(a[0], "falli"); }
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
