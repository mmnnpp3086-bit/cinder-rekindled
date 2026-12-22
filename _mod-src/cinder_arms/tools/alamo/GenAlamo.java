import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/**
 * Generates geo + texture of the Alamo (break-action shotgun with a magazine tube and loader on the left side).
 * Usage (from _mod-src/cinder_arms): java tools/alamo/GenAlamo.java src/main/resources/assets/cinder_arms
 *
 * Every face is painted by hand with rows of palette characters:
 * E/W/U/D: a string runs from the muzzle end to the butt end; rows of E/W go from top to bottom,
 * rows of U/D from the right to the left side of the gun. N/S: columns right to left, rows top to bottom.
 */
public class GenAlamo {
    static final Map<Character, Integer> PAL = new HashMap<>();
    static {
        String[] p = {
            // wood, red-brown
            "h2a1009", "i38170c", "j491f11", "k5b2917", "l6c331d", "m7a3d23",
            // steel (musket), 0 = bore
            "0130811", "1282629", "23b3a3b", "3504f50", "4595d5f", "56e7174", "6868b90", "7a3a8ad", "8bcc0c3",
            // brass (clockwork rifle)
            "x73582f", "yae8446", "zd79d46",
            // rust, rope
            "q3a2119", "r5c3524", "s774731", "a6b5433", "b94794a"};
        for (String s : p) PAL.put(s.charAt(0), 0xff000000 | Integer.parseInt(s.substring(1), 16));
        PAL.put('.', 0);
    }
    static final int TEX = 128;

    static class Cube {
        double[] o, s, pivot, rot; double inflate; int u, v;
        Map<Character, String[]> faces = new LinkedHashMap<>();
        Cube(double x, double y, double z, double a, double b, double c) { o = new double[]{x,y,z}; s = new double[]{a,b,c}; }
        Cube inf(double i) { inflate = i; return this; }
        Cube rot(double px, double py, double pz, double rx, double ry, double rz) { pivot = new double[]{px,py,pz}; rot = new double[]{rx,ry,rz}; return this; }
        /** faces: letters out of E(right) W(left) U D N(front) S(back) */
        Cube p(String f, String... rows) { for (char c : f.toCharArray()) faces.put(c, rows); return this; }
        int w() { return 2*((int)s[0]+(int)s[2]); }
        int h() { return (int)s[1]+(int)s[2]; }
    }
    record Bone(String name, String parent, double[] pivot, double[] rot, List<Cube> cubes) {}
    static final List<Bone> BONES = new ArrayList<>();
    static void bone(String n, String parent, double[] piv, double[] rot, Cube... c) { BONES.add(new Bone(n, parent, piv, rot, List.of(c))); }
    static double[] v(double a, double b, double c) { return new double[]{a,b,c}; }

    static void model() {
        bone("root", null, v(0, 2.45, 1.075), null);
        bone("right_arm", "root", v(0,0,0), null);
        bone("left_arm", "root", v(0,0,0), null);
        bone("gun", "root", v(0, 1.5, 1), null,
            // action bar: its dark top is seen when the barrel is open
            new Cube(-1, -1, -7, 2, 2, 8).inf(0.22)
                .p("E", "56776675", "45566554").p("W", "44555544", "34444443").p("U", "12222222", "12222222").p("D", "33444433", "33444433").p("N", "55", "44").p("S", "44", "33"),
            // standing breech and the slope down to the wrist
            new Cube(-1, 1, -3, 2, 2, 2).inf(0.22)
                .p("E", "76", "66").p("W", "65", "55").p("U", "77", "76").p("D", "33", "33").p("N", "55", "44").p("S", "44", "44"),
            new Cube(-1, 1, -1, 2, 2, 3).inf(0.2).rot(0, 3, -1, -31, 0, 0)
                .p("E", "665", "554").p("W", "564", "454").p("U", "665", "765").p("D", "333", "333").p("NS", "44", "33"),
            // trigger guard, trigger
            new Cube(0, -4.1, -3.4, 0, 3, 5).inf(0.001)
                .p("EW", "6...5",
                         "5...5",
                         ".565."),
            new Cube(0.03, -2.9, -1.3, 0, 2, 1).inf(0.001).rot(0, -1.1, -0.8, 20, 0, 0).p("EW", "5", "6"));

        // wrist, slopes down from the receiver; steel tang on its top
        bone("stock", "gun", v(0, 1.9, 0.5), v(-25, 0, 0),
            new Cube(-1, -0.4, 0.2, 2, 2, 5).inf(0.12)
                .p("EW", "klllk", "jkkkj")
                .p("U", "4443k", "4443k")
                .p("D", "hiijj", "hijji").p("NS", "ii", "ii"));
        // pistol grip below the wrist
        bone("grip", "gun", v(0, -1.6, 4.4), v(14, 0, 0),
            new Cube(-1, -3.2, 3, 2, 2, 3).inf(0.08)
                .p("EW", "jkl", "jkk").p("U", "jjj", "jjj").p("D", "hii", "hii").p("N", "jj", "ii").p("S", "ii", "hh"));
        // butt: comb nearly level, underside covered by the sloping belly
        bone("stockbutt", "gun", v(0, 0.1, 5), v(-8, 0, 0),
            new Cube(-1, -4.9, 5, 2, 5, 10).inf(0.05)
                .p("EW", "klllllmlll", "kkllmmmlkk", "...lllmmll", ".......lll", "..........")
                .p("U", "klllllllmk", "kllmlllllk").p("D", "..........", "..........")
                .p("N", "ll", "kk", "..", "..", "..").p("S", "jj", "jj", "ii", "ii", "hh"),
            new Cube(-1, -4.9, 15, 2, 5, 1).inf(0.08)
                .p("EW", "7", "6", "5", "5", "4").p("U", "7", "6").p("D", "2", "2").p("NS", "56", "45", "44", "54", "33"));
        bone("belly", "gun", v(0, -2.5, 5), v(-21, 0, 0),
            new Cube(-1, -2.5, 4, 2, 2, 11).inf(0.02)
                .p("EW", "kkkllllkkkk", "jjjkkkkjjjj").p("U", "...........", "...........").p("D", "hiiiiiiiiih", "hiiiiiiiiih").p("NS", "ii", "hh"));

        // everything that tips down around the hinge (rotation x + = open)
        bone("break_action", "gun", v(0, -0.4, -6.8), null,
            // long barrel, turned by 45 degrees
            new Cube(-1, 0.75, -30, 2, 2, 27).inf(-0.15).rot(0, 1.75, 0, 0, 0, 45)
                .p("UE", "655444444444444444444444555",
                         "544333333333333333333333444")
                .p("WD", "543333333333333333333333344",
                         "432222222222222222222222233")
                .p("N", "00", "00").p("S", "00", "00"),
            // wooden forestock, gets thinner towards the muzzle
            new Cube(-1, -1.15, -14, 2, 2, 7).inf(0.1).rot(0, -1.15, -7, -5, 0, 0)
                .p("EW", "klmmlll", "jkklkkk").p("U", "iiiiiii", "iiiiiii").p("D", "hiijjii", "hijjiii").p("NS", "kk", "jj"),
            // magazine tube on the left side
            new Cube(1.4, 0.95, -13, 2, 2, 10).inf(-0.2).rot(2.4, 1.95, 0, 0, 0, 45)
                .p("UE", "r6776s677s",
                         "q5665r566r")
                .p("WD", "r5665s556s",
                         "q4454r445q")
                .p("N", "44", "33").p("S", "00", "00"),
            new Cube(1.4, 0.95, -13, 2, 2, 1).inf(-0.1).rot(2.4, 1.95, 0, 0, 0, 45)
                .p("UE", "s", "r").p("WD", "r", "q").p("N", "43", "32").p("S", "rr", "qq"),
            // side plate that carries the tube
            new Cube(1, 0, -12, 1, 1, 5).inf(0.12)
                .p("E", "33333").p("W", "5r565").p("U", "44444").p("D", "33333").p("N", "s").p("S", "3"),
            new Cube(1, -1, -7, 1, 2, 4).inf(0.14)
                .p("E", "3333", "3333").p("W", "6456", "5r54").p("U", "4444").p("D", "3333").p("N", "5", "r").p("S", "3", "3"));

        // loader: carries a shell from the tube into the open barrel (moves back z +, over to the barrel x -)
        bone("loader", "break_action", v(2.4, 1.95, -1), null,
            new Cube(1.4, 0.95, -3, 2, 2, 5).inf(-0.18).rot(2.4, 1.95, 0, 0, 0, 45)
                .p("UE", "67765",
                         "5665r")
                .p("WD", "5665s",
                         "4554r")
                .p("N", "11", "00").p("S", "rs", "qr"),
            new Cube(1.4, 0.95, 1, 2, 2, 1).inf(-0.12).rot(2.4, 1.95, 0, 0, 0, 45)
                .p("UE", "s", "r").p("WD", "r", "q").p("N", "rr", "rr").p("S", "sr", "rq"),
            new Cube(1.35, -1, -3, 1, 2, 4).inf(0.1)
                .p("E", "3333", "3333").p("W", "5ss6", "4rr5").p("U", "4444").p("D", "3333").p("N", "5", "4").p("S", "5", "4"),
            // cord around the loader
            new Cube(1.4, 0.95, -1.3, 2, 2, 1).inf(-0.04).rot(2.4, 1.95, 0, 0, 0, 45)
                .p("UE", "a", "b").p("WD", "b", "a").p("NS", "aa", "aa"));

        bone("attachment_optic", "break_action", v(0, 2.9, -7), null);
        bone("attachment_bayonet", "break_action", v(0, 0.45, -27), null);
        bone("attachment_muzzle", "break_action", v(0, 1.75, -29.7), null);
    }

    public static void main(String[] a) throws Exception {
        model();
        // shelf packing of the box UV footprints, tallest first
        List<Cube> all = new ArrayList<>();
        for (Bone b : BONES) all.addAll(b.cubes);
        List<Cube> sorted = new ArrayList<>(all);
        sorted.sort(Comparator.comparingInt((Cube c) -> -c.h()).thenComparingInt(c -> -c.w()));
        List<int[]> shelves = new ArrayList<>(); // y, height, xEnd
        int bottom = 0;
        for (Cube c : sorted) {
            int[] hit = null;
            for (int[] sh : shelves) if (sh[2] + c.w() <= TEX && c.h() <= sh[1]) { hit = sh; break; }
            if (hit == null) { hit = new int[]{bottom, c.h(), 0}; shelves.add(hit); bottom += c.h(); }
            c.u = hit[2]; c.v = hit[0]; hit[2] += c.w();
        }
        if (bottom > TEX) throw new IllegalStateException("texture full: " + bottom);

        BufferedImage img = new BufferedImage(TEX, TEX, BufferedImage.TYPE_INT_ARGB);
        for (Cube c : all) paint(img, c);
        Path root = Path.of(a[0]);
        Files.createDirectories(root.resolve("geo/item")); Files.createDirectories(root.resolve("textures/item"));
        ImageIO.write(img, "png", root.resolve("textures/item/alamo.png").toFile());
        Files.writeString(root.resolve("geo/item/alamo.geo.json"), json());
        System.out.println("cubes " + all.size() + ", texture rows used " + bottom);
    }

    static void paint(BufferedImage img, Cube c) {
        int sx = (int)c.s[0], sy = (int)c.s[1], sz = (int)c.s[2];
        for (char f : "EWUDNS".toCharArray()) {
            int w = f=='E'||f=='W' ? sz : sx, h = f=='U'||f=='D' ? sz : sy;
            if (w == 0 || h == 0) continue;
            String[] rows = c.faces.get(f);
            if (rows == null) throw new IllegalStateException("face " + f + " missing at cube " + Arrays.toString(c.o));
            boolean ud = f=='U'||f=='D';
            int need = ud ? w : h, len = ud ? h : w;
            if (rows.length != need) throw new IllegalStateException("face " + f + " rows " + rows.length + " != " + need + " at " + Arrays.toString(c.o));
            for (int r = 0; r < need; r++) {
                if (rows[r].length() != len) throw new IllegalStateException("face " + f + " row " + r + " length " + rows[r].length() + " != " + len + " at " + Arrays.toString(c.o));
                for (int i = 0; i < len; i++) {
                    int col = PAL.get(rows[r].charAt(i)), x, y;
                    switch (f) {
                        case 'E' -> { x = c.u + sz - 1 - i; y = c.v + sz + r; }            // texture right = muzzle
                        case 'W' -> { x = c.u + sz + sx + i; y = c.v + sz + r; }           // texture left = muzzle
                        case 'N' -> { x = c.u + sz + i; y = c.v + sz + r; }
                        case 'S' -> { x = c.u + sz + sx + sz + i; y = c.v + sz + r; }
                        case 'U' -> { x = c.u + sz + r; y = c.v + sz - 1 - i; }
                        default  -> { x = c.u + sz + sx + r; y = c.v + sz - 1 - i; }
                    }
                    img.setRGB(x, y, col);
                }
            }
        }
    }

    static String n(double d) { return d == Math.rint(d) ? Long.toString((long)d) : Double.toString(d); }
    static String arr(double[] d) { return "[" + n(d[0]) + ", " + n(d[1]) + ", " + n(d[2]) + "]"; }
    static String json() {
        StringBuilder s = new StringBuilder("{\n\t\"format_version\": \"1.21.0\",\n\t\"minecraft:geometry\": [\n\t\t{\n\t\t\t\"description\": {\n"
            + "\t\t\t\t\"identifier\": \"geometry.alamo\",\n\t\t\t\t\"texture_width\": " + TEX + ",\n\t\t\t\t\"texture_height\": " + TEX + ",\n"
            + "\t\t\t\t\"visible_bounds_width\": 6,\n\t\t\t\t\"visible_bounds_height\": 3,\n\t\t\t\t\"visible_bounds_offset\": [0, 0.5, 0]\n\t\t\t},\n\t\t\t\"bones\": [\n");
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
                    if (c.inflate != 0) s.append(", \"inflate\": ").append(n(c.inflate));
                    if (c.rot != null) s.append(", \"pivot\": ").append(arr(c.pivot)).append(", \"rotation\": ").append(arr(c.rot));
                    s.append(", \"uv\": [").append(c.u).append(", ").append(c.v).append("]}").append(k + 1 < b.cubes.size() ? ",\n" : "\n");
                }
                s.append("\t\t\t\t\t]");
            }
            s.append("\n\t\t\t\t}").append(i + 1 < BONES.size() ? ",\n" : "\n");
        }
        return s.append("\t\t\t]\n\t\t}\n\t]\n}\n").toString();
    }
}
