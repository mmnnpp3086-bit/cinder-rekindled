import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/**
 * Generates geo + texture of the VSS: integral suppressor with a hexagonal section, ribbed dust cover, skeleton stock of dark wood,
 * after the picture of the user (tools/vss/ref/vorlage.png).
 * Usage (from _mod-src/cinder_arms): java tools/vss/GenVss.java src/main/resources/assets/cinder_arms
 *
 * Units: z runs from the muzzle (-26) to the butt (17), -x is the right side of the gun, the bore lies at y BORE.
 * Every face has its own piece of texture, painted with rows of palette characters:
 * sides: a string runs from the muzzle end to the butt end, rows from top to bottom;
 * up/down: the same string direction, rows from the right to the left side of the gun;
 * front/back: strings run from the right to the left side, rows from top to bottom. Faces without paint do not exist.
 */
public class GenVss {
    static final Map<Character, Integer> PAL = new HashMap<>();
    static {
        String[] p = {
            // stock, dark red-brown
            "a21110d", "b2b1712", "c371d16", "d44241b", "e522c21", "f623627",
            // blackened steel, 0 = bore
            "0070707", "1121314", "2191b1c", "3212425", "42a2d2f", "5363a3c", "6434548", "7515357",
            // brass of the cartridge on top of the magazine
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
    static final double HEX = 1 / Math.sqrt(3);

    /**
     * Hexagonal bar along z, flat on top and below, edge at half height on both sides (three boxes, turned by 0 and +-60 degrees).
     * top / up / low / bottom: paint of the upper face, the two upper slanted faces, the two lower ones and the lower face; ends: colour of both ends.
     */
    static List<Cube> hex(double y, double h, double z0, double z1, String[] top, String[] up, String[] low, String[] bottom, String end) {
        double w = h * HEX;
        List<Cube> l = new ArrayList<>();
        l.add(mid(w, y - h / 2, y + h / 2, z0, z1).p("U", top).p("D", bottom).p("NS", end));
        l.add(mid(w, y - h / 2, y + h / 2, z0, z1).rot(0, y, 0, 0, 0, 60).p("U", up).p("D", low).p("NS", end));
        l.add(mid(w, y - h / 2, y + h / 2, z0, z1).rot(0, y, 0, 0, 0, -60).p("U", flip(up)).p("D", flip(low)).p("NS", end));
        return l;
    }
    static String[] flip(String[] r) { String[] o = r.clone(); Collections.reverse(Arrays.asList(o)); return o; }
    static List<Cube> ring(double y, double h, double z0, double z1) { return hex(y, h, z0, z1, s("4"), s("4"), s("1"), s("1"), "2"); }
    static String[] s(String... rows) { return rows; }

    static void model() {
        bone("root", null, v(0, 2.45, 1.075), null);
        bone("right_arm", "root", v(0,0,0), null);
        bone("left_arm", "root", v(0,0,0), null);

        List<Cube> cover = new ArrayList<>();
        // ---- dust cover: four dark ribs between light plates ----
        double[][] plate = {{-8, -6.9}, {-6.4, -4.8}, {-4.3, -2.1}, {-1.6, 0.6}, {1.1, 3.2}};
        String[][] top = {s("66"), s("667"), s("776", "667"), s("677", "776"), s("766", "665")}, up = {s("65", "55"), s("666", "655"), s("667", "566"), s("766", "665"), s("665", "655")};
        for (int i = 0; i < plate.length; i++) cover.addAll(hex(2.6, 2.8, plate[i][0], plate[i][1], top[i], up[i], s("3"), s("3"), "3"));
        cover.addAll(hex(2.6, 2.5, -7.9, 3.1, s("22222222222"), s("22222222222"), s("2"), s("2"), "2"));

        bone("gun", "root", v(0, 1.5, 1), null, all(
            // ---- suppressor: long thin tube, muzzle cap behind a dark ring, thicker collar at the rear ----
            hex(BORE, 2.8, -26, -25.2, s("6"), s("6", "5"), s("3", "2"), s("2"), "3"),
            mid(0.9, BORE - 0.45, BORE + 0.45, -26.02, -25.9).p("N", "0"),
            ring(BORE, 3.05, -25.2, -24.6),
            hex(BORE, 2.8, -24.6, -15.7, s("667777766", "666777766"), s("666777665", "555666555"), s("333222233", "322222223"), s("222112222", "221222122"), "3"),
            hex(BORE, 3.1, -15.7, -13.7, s("67", "66"), s("66", "55"), s("33", "23"), s("22"), "4"),
            ring(BORE, 3.35, -13.7, -13.1),
            hex(BORE, 3.1, -13.1, -11.5, s("66", "65"), s("65", "55"), s("32", "33"), s("22"), "3"),
            ring(BORE, 3.35, -11.5, -10.9),
            // front sight: post on a small foot
            mid(0.7, 2.9, 3.35, -25.6, -24.9).p("EW", "2").p("U", "3").p("NS", "2"),
            mid(0.34, 3.3, 4.7, -25.4, -25.05).p("EW", "2", "1").p("NS", "2", "1").p("U", "4"),
            // rear sight: low block with a leaf
            mid(1.3, 3, 3.9, -12.9, -10.9).p("EW", "12").p("U", "23").p("NS", "1"),
            mid(1.1, 3.9, 4.35, -11.7, -11.2).p("EW", "2").p("U", "3").p("N", "2").p("S", "1.1"),

            // ---- receiver: chunky front block, ribbed cover, flat sides ----
            hex(2.55, 3.15, -10.9, -8, s("766", "776"), s("665", "655"), s("333"), s("333"), "4"),
            mid(3.4, -0.45, 2.5, -10.9, -8).p("EW", "444", "333", "323").p("D", "222", "222").p("N", "333", "323", "222").p("S", "22"),
            cover,
            mid(3.1, -0.35, 2.6, -8, 3.4).p("E", "44454445443", "33343322332", "32233323222").p("W", "44544454443", "33233433322", "23333212322").p("D", "22222222222", "22222222222").p("N", "3").p("S", "33", "22", "22"),
            // pressed step on the right side with the slot of the charging handle
            new Cube(-1.7, 1.2, -8, -1.5, 2.45, -4.6).p("E", "5555", "2222").p("U", "6666").p("D", "2222").p("NS", "3"),
            // safety lever, right side
            new Cube(-1.66, 0.05, -2.6, -1.5, 0.45, 0.2).p("E", "111").p("U", "444").p("D", "1").p("NS", "1"),
            // trigger group, goes down into the grip
            mid(2.7, -1.0, -0.3, -4.3, 0.4).p("EW", "22322").p("D", "22222", "22222").p("NS", "2"),
            under(2.9, 1.6, -0.4, -1.75, 3.35, -0.45).p("EW", "3333", "2322").p("D", "2222", "2222").p("NS", "22"),
            mid(0.6, -2.4, -2.1, -4.2, 0).p("EW", "3343").p("U", "4").p("D", "2222").p("NS", "3"),
            mid(0.6, -2.4, -0.9, -4.2, -3.9).p("EW", "3").p("NS", "3", "3"),
            mid(0.4, -2, -0.9, -2.1, -1.7).rot(0, -1, -1.9, -12, 0, 0).p("EW", "5").p("NS", "5"),

            // ---- skeleton stock ----
            mid(2.2, -0.2, 1.75, 3.3, 5.3).p("EW", "de", "cd").p("U", "de", "ee").p("D", "ab").p("NS", "b"),
            beam(2.18, 1.4, 5.25, 1.75, 6.5, 1.2).p("EW", "e", "d").p("U", "e", "f"),
            mid(2.16, -0.25, 1.2, 5.3, 17.2).p("EW", "deeededddcbb", "cddcbbdccbbc").p("U", "eefeeefeeddc", "efeefeeeeddd").p("D", "abbabbabbaab", "babbabbabbaa").p("S", "dc"),
            // grip, leans back
            mid(2.24, -5.2, -0.6, -0.4, 3.45).rot(0, -0.6, 1.5, 21, 0, 0).p("EW", "bcdd", "bccd", "bbcd", "abcd", "abbc").p("N", "bb", "cb", "cc", "bc", "bb").p("S", "de", "ee", "ed", "de", "dd").p("U", "b").p("D", "aaba", "abaa"),
            mid(2.2, -5.3, -3.55, 2.3, 16.4).p("EW", "cccddccdddccdc", "bccbbccbabcccb").p("U", "eefeeeefeeeeef", "efeeefeeeefeee").p("D", "abbabbabbaabba", "babbabbabbaabb"),
            // strut and butt
            mid(1.7, -3.7, -0.2, 8.85, 10.2).p("EW", "a", "b", "c", "b").p("N", "cd", "dd", "dd", "cd").p("S", "cd", "de", "dd", "cc"),
            mid(2.24, -5.35, 1.22, 15.7, 17.25).p("EW", "bb", "cb", "cc", "dc", "cc", "cb", "bb").p("N", "cc", "dd", "dd", "ed", "dd", "cd", "cc").p("S", "cc", "dc", "cd", "cc", "bc", "cb", "bb").p("U", "dd", "cd").p("D", "aa"),
            mid(2.12, -4.6, 0, 15.7, 16.9).rot(0, 0, 15.7, -18, 0, 0).p("EW", "d", "c", "c", "d", "c").p("N", "de", "ee", "ed", "ee", "de")));

        // charging handle on the right side, z +3 = pulled back
        bone("charging_handle", "gun", v(-2, 1.75, -7), null,
            new Cube(-2.6, 1.55, -7.6, -1.65, 2.05, -6.9).p("E", "7").p("U", "7").p("D", "3").p("N", "5").p("S", "4"));

        // magazine, leans forward, pressed waffle pattern; one cartridge is painted on its open top
        bone("magazine", "gun", v(0, -0.4, -6.4), v(-11, 0, 0),
            mid(2.2, -5.7, 0, -8.5, -4.6).p("EW", "3233", "4544", "3233", "4454", "3323", "3333").p("N", "33", "43", "43", "43", "43", "32").p("S", "22", "32", "32", "32", "32", "22").p("U", "2yz2").p("D", "2222", "2222"));

        bone("attachment_optic", "gun", v(0, 4, -4.6), null);
        bone("attachment_bayonet", "gun", v(0, 0.2, -23), null);
        bone("attachment_muzzle", "gun", v(0, BORE, -25.8), null);
    }

    public static void main(String[] a) throws Exception { write(a[0], "vss"); }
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
