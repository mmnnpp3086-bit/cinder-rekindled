import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/**
 * Generates geo + texture of the Vetterli Cyclone (short Vetterli with gas tube, own model).
 * Usage (from _mod-src/cinder_arms): java tools/vetterli_71_cyclone/GenCyclone.java src/main/resources/assets/cinder_arms
 *
 * Every face is painted by hand with rows of palette characters:
 * E/W/U/D: a string runs from the muzzle end to the butt end; rows of E/W go from top to bottom,
 * rows of U/D from the right to the left side of the gun. N/S: columns right to left, rows top to bottom.
 */
public class GenCyclone {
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
            // short barrel, turned by 45 degrees
            new Cube(-1, 0.75, -25.5, 2, 2, 16).inf(-0.25).rot(0, 1.75, 0, 0, 0, 45)
                .p("UE", "5555566655555443",
                         "4445555554444433")
                .p("WD", "4444555544444332",
                         "3333444433333322")
                .p("N", "00", "00").p("S", "00", "00"),
            // checkered forestock
            new Cube(-1, -0.25, -22, 2, 2, 4).inf(0.1)
                .p("EW", "klkl", "jkjk").p("U", "iiii", "iiii").p("D", "hiij", "hiji").p("NS", "ii", "hh"),
            new Cube(-1, -0.35, -18, 2, 2, 8).inf(0.18)
                .p("EW", "klklklkk", "jkjkjkjj").p("U", "iiiiiiii", "iiiiiiii").p("D", "hiijjiih", "hijjiiih").p("NS", "ii", "hh"),
            // steel nose with the magazine nut below the muzzle
            new Cube(-1, -0.25, -24, 2, 2, 2).inf(0.12)
                .p("EW", "54", "43").p("U", "44", "44").p("D", "22", "22").p("NS", "44", "33"),
            new Cube(-1, -0.25, -25, 2, 2, 1).inf(-0.12)
                .p("EW", "6", "4").p("U", "6", "6").p("D", "3", "3").p("NS", "65", "54"),
            // rusty front band
            new Cube(-1, -0.35, -22.5, 2, 2, 1).inf(0.26)
                .p("EW", "s", "r").p("U", "r", "r").p("D", "q", "q").p("NS", "rr", "qq"),
            new Cube(-1, 0.75, -22.5, 2, 2, 1).inf(-0.12).rot(0, 1.75, 0, 0, 0, 45)
                .p("UE", "s", "r").p("WD", "r", "q").p("NS", "rr", "rr"),
            new Cube(0, 2.4, -24.6, 0, 1, 2).inf(0.001).p("EW", "44"),
            // gas block: arm from the muzzle to the gas tube on the right side
            new Cube(-3.5, 0.75, -24.7, 3, 2, 2).inf(0.02)
                .p("E", "6s", "5r").p("W", "43", "33").p("U", "7s", "6s", "54").p("D", "33", "33", "22").p("N", "665", "554").p("S", "ssr", "rrq"),
            new Cube(-3.55, 0.75, -25.4, 2, 2, 1).inf(-0.3).rot(-2.55, 1.75, 0, 0, 0, 45)
                .p("UE", "7", "6").p("WD", "5", "5").p("NS", "76", "65"),
            // gas tube
            new Cube(-3.55, 0.75, -24, 2, 2, 14).inf(-0.35).rot(-2.55, 1.75, 0, 0, 0, 45)
                .p("UE", "rs677565556554",
                         "qr566454445443")
                .p("WD", "qr455444444433",
                         "qq344333333332")
                .p("N", "33", "33").p("S", "00", "00"),
            new Cube(-3.55, 0.75, -11, 2, 2, 1).inf(-0.2).rot(-2.55, 1.75, 0, 0, 0, 45)
                .p("UE", "s", "s").p("WD", "r", "q").p("N", "rr", "rr").p("S", "21", "12"),
            // clamp: steel around barrel and stock, brass around the tube
            new Cube(-1, -0.35, -13, 2, 2, 1).inf(0.28)
                .p("EW", "6", "4").p("U", "5", "5").p("D", "2", "2").p("NS", "44", "33"),
            new Cube(-1, 0.75, -13, 2, 2, 1).inf(-0.1).rot(0, 1.75, 0, 0, 0, 45)
                .p("UE", "6", "5").p("WD", "5", "4").p("NS", "44", "44"),
            new Cube(-2, 1.25, -13, 1, 1, 1).inf(-0.12).p("EW", "5").p("U", "6").p("D", "3").p("NS", "4"),
            new Cube(-3.55, 0.75, -13, 2, 2, 1).inf(-0.22).rot(-2.55, 1.75, 0, 0, 0, 45)
                .p("UE", "z", "y").p("WD", "y", "x").p("NS", "yy", "xx"),
            // low rear sight on the barrel
            new Cube(-0.5, 2.1, -17, 1, 1, 3).inf(-0.05)
                .p("EW", "544").p("U", "665").p("D", "222").p("N", "4").p("S", "3"),
            // receiver housing: flat side plates
            new Cube(-1, -1, -10, 2, 2, 6).inf(0.3)
                .p("E", "s54444", "r43333").p("W", "s54444", "r43333").p("U", "333333", "333333").p("D", "222222", "222222").p("N", "rr", "qq").p("S", "43", "32"),
            // receiver tube around the bolt: front ring, open port, rear bridge
            new Cube(-1, 1.25, -10, 2, 1, 1).inf(0.25).p("EW", "s").p("U", "s", "s").p("D", "2", "2").p("NS", "rr"),
            new Cube(-0.5, 0.75, -10, 1, 2, 1).inf(0.25).p("EW", "s", "r").p("U", "s").p("D", "2").p("NS", "s", "r"),
            new Cube(-1, 0.75, -9, 2, 1, 3).inf(0.24).p("EW", "444").p("U", "101", "101").p("D", "222", "222").p("NS", "33"),
            new Cube(-1, 1.25, -6, 2, 1, 2).inf(0.25).p("EW", "44").p("U", "55", "55").p("D", "22", "22").p("NS", "44"),
            new Cube(-0.5, 0.75, -6, 1, 2, 2).inf(0.25).p("EW", "55", "44").p("U", "66").p("D", "22").p("NS", "5", "4"),
            // cord around the rear bridge
            new Cube(-1, -1, -7, 2, 3, 3).inf(0.36)
                .p("E", ".b.", ".a.", ".b.").p("W", ".b.", ".a.", ".b.").p("U", ".a.", ".a.").p("D", ".a.", ".a.").p("NS", "..", "..", ".."),
            new Cube(-0.5, 0.75, -7, 1, 2, 3).inf(0.36)
                .p("EW", ".b.", ".a.").p("U", ".b.").p("D", "...").p("NS", ".", "."),
            // wood under the bolt
            new Cube(-1, -1.5, -4, 2, 2, 4).inf(0.12)
                .p("EW", "kkkk", "jjjk").p("U", "hhhh", "hhhh").p("D", "hiih", "hiih").p("NS", "ii", "hh"),
            // trigger guard with the finger hook at the rear, trigger
            new Cube(0, -4.6, -3.5, 0, 3, 6).inf(0.001)
                .p("EW", "5...4.",
                         "5...5.",
                         ".55445"),
            new Cube(0.03, -3.4, -0.6, 0, 2, 1).inf(0.001).rot(0, -1.6, -0.1, 24, 0, 0).p("EW", "5", "6"));

        // wrist, slopes down from the bolt; steel tang on its top
        bone("stock", "gun", v(0, 0.5, -1), v(-16, 0, 0),
            new Cube(-1, -1.5, -1, 2, 2, 8).inf(0.1)
                .p("EW", "kkllllkk", "jjkkkkjj")
                .p("U", "44433iij", "44433iij")
                .p("D", "hiijjiih", "hijjiiih").p("NS", "ii", "ii"));
        // butt: comb nearly level, underside covered by the sloping belly
        bone("stockbutt", "gun", v(0, -0.8, 5), v(-8, 0, 0),
            new Cube(-1, -5.8, 5, 2, 5, 10).inf(0.05)
                .p("EW", "kkklllllkk", "kkkkllmmll", "...kkkllll", ".......kkk", "..........")
                .p("U", "jkkkkkkkkj", "jkkkkkkkkj").p("D", "..........", "..........")
                .p("N", "jj", "ii", "..", "..", "..").p("S", "jj", "jj", "ii", "ii", "hh"),
            new Cube(-1, -5.8, 15, 2, 5, 1).inf(0.08)
                .p("EW", "6", "5", "5", "4", "3").p("U", "6", "5").p("D", "2", "2").p("NS", "56", "45", "44", "54", "33"));
        bone("belly", "gun", v(0, -3.4, 5), v(-21, 0, 0),
            new Cube(-1, -3.4, 4, 2, 2, 11).inf(0.02)
                .p("EW", "kkkkkkkkkkk", "jjjjjjjjjjj").p("U", "...........", "...........").p("D", "hiiiiiiiiih", "hiiiiiiiiih").p("NS", "ii", "hh"));

        // loading gate: covers a dark opening in the right side plate
        bone("gate", "gun", v(-1.33, 0.5, -7), null,
            new Cube(-1.34, 0.05, -8, 0, 1, 2).inf(0.001).p("EW", "66"));

        // bolt with the piston rod and the linkage: slides straight back 4.5 units, the rod stays inside the tube
        bone("bolt", "gun", v(0, 1.75, -3), null,
            new Cube(-1, 1.25, -3, 2, 1, 3).inf(0.2).p("EW", "444").p("U", "554", "443").p("D", "222", "222").p("NS", "33"),
            new Cube(-0.5, 0.75, -3, 1, 2, 3).inf(0.2).p("EW", "554", "333").p("U", "665").p("D", "222").p("NS", "5", "3"),
            // ring with the lug for the linkage
            new Cube(-1, 1.25, -4, 2, 1, 1).inf(0.32).p("EW", "6").p("U", "6", "6").p("D", "3", "3").p("NS", "55"),
            new Cube(-0.5, 0.75, -4, 1, 2, 1).inf(0.32).p("EW", "6", "5").p("U", "7").p("D", "3").p("NS", "6", "4"),
            new Cube(-3, 0.75, -4, 2, 1, 1).inf(-0.12).p("EW", "6").p("U", "7", "6").p("D", "3", "3").p("NS", "65"),
            // striker cap
            new Cube(-0.5, 1.25, 0, 1, 1, 1).inf(0.2).p("EW", "6").p("U", "7").p("D", "3").p("NS", "7"),
            // bolt body, seen in the port and when the bolt is open
            new Cube(-0.5, 1.25, -9, 1, 1, 6).inf(0.15)
                .p("EW", "766656").p("U", "787776").p("D", "333333").p("N", "2").p("S", "3"),
            // piston rod
            new Cube(-3.05, 1.25, -16, 1, 1, 6).inf(-0.2)
                .p("EW", "667766").p("U", "778877").p("D", "444444").p("N", "4").p("S", "6"),
            // linkage: two rising straps and a straight one below
            new Cube(-3.05, 1.35, -10.4, 1, 1, 4).inf(-0.28).rot(-2.55, 1.85, -10.3, 20, 0, 0)
                .p("EW", "65s5").p("U", "76s6").p("D", "3333").p("N", "5").p("S", "5"),
            new Cube(-3.05, 2.5, -7.25, 1, 1, 4).inf(-0.28).rot(-2.55, 3, -6.95, -27, 0, 0)
                .p("EW", "5s56").p("U", "6s67").p("D", "3333").p("N", "5").p("S", "5"),
            new Cube(-3.05, 1.15, -10.4, 1, 1, 7).inf(-0.28).rot(-2.55, 1.65, -10.3, -4, 0, 0)
                .p("EW", "555s556").p("U", "666s667").p("D", "3333333").p("N", "5").p("S", "5"));

        // scope mount like the Vetterli: 40 degrees to the left around the bore axis
        bone("attachment_optic", "gun", v(0.8, 2.71, -8), v(0, 0, 40));
        bone("attachment_bayonet", "gun", v(0, 0.5, -22.5), null);
        bone("attachment_muzzle", "gun", v(0, 1.75, -25.2), null);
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
        ImageIO.write(img, "png", root.resolve("textures/item/vetterli_71_cyclone.png").toFile());
        Files.writeString(root.resolve("geo/item/vetterli_71_cyclone.geo.json"), json());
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
            + "\t\t\t\t\"identifier\": \"geometry.vetterli_71_cyclone\",\n\t\t\t\t\"texture_width\": " + TEX + ",\n\t\t\t\t\"texture_height\": " + TEX + ",\n"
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
