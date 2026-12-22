import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/**
 * Generates geo + texture of the Trapdoor Rifle (based on the skeleton, proportions and palette of Iron's musket).
 * Usage (from _mod-src/cinder_arms): java tools/trapdoor_rifle/GenTrapdoorRifle.java src/main/resources/assets/cinder_arms
 *
 * Every face is painted by hand with rows of palette characters:
 * E/W/U/D: a string runs from the muzzle end to the butt end; rows of E/W go from top to bottom,
 * rows of U/D from the right to the left side of the gun. N/S: columns right to left, rows top to bottom.
 */
public class GenTrapdoorRifle {
    static final Map<Character, Integer> PAL = new HashMap<>();
    static {
        String[] p = {
            // wood (musket)
            "a180a00", "b210e05", "c2b150b", "d381f12", "e482816", "f5f351d",
            // steel (musket), 0 = bore
            "0130811", "1282629", "23b3a3b", "3504f50", "4595d5f", "56e7174", "6868b90", "7a3a8ad",
            // brass (clockwork rifle)
            "x73582f", "yae8446", "zd79d46"};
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
            // barrel, 45 degrees like the musket
            new Cube(-1, 0.75, -31.75, 2, 2, 25).inf(-0.1).rot(0, 1.75, 0, 0, 0, 45)
                .p("UE", "2345545555455555455454322",
                         "2334544554545545445343221")
                .p("WD", "2344544554454454344332221",
                         "2333433443433443333322211")
                .p("N", "00", "00").p("S", "00", "00"),
            // forestock: slim front half, fuller rear half
            new Cube(-1, 0.25, -27, 2, 1, 10).inf(0.1)
                .p("EW", "bdeefeedec").p("U", "bcccdcccbb", "bcccdcccbb").p("D", "bccdccdccb", "bbcccdccbb").p("NS", "bb"),
            new Cube(-1, -0.25, -17, 2, 2, 10).inf(0.15)
                .p("EW", "bceffeefed", "bbcdeedcdc").p("U", "bcccccccbb", "bcccccccbb").p("D", "bbcddcdccb", "bbccdcccbb").p("NS", "bb", "ab"),
            // wood around the lock
            new Cube(-1, -0.25, -7, 2, 1, 7).inf(0.15)
                .p("E", "cdcbbbb").p("W", "deedecc").p("U", "bbbbbbb", "bbbbbbb").p("D", "bccccbb", "bbccbbb").p("NS", "bb"),
            // barrel bands and nose cap
            new Cube(-1, 0, -27, 2, 3, 1).inf(0.32)
                .p("E", "6", "4", "3").p("W", "5", "3", "2").p("U", "6", "5").p("D", "2", "2").p("NS", "54", "33", "22"),
            new Cube(-1, 0, -17.5, 2, 3, 1).inf(0.37)
                .p("E", "6", "4", "3").p("W", "5", "3", "2").p("U", "6", "5").p("D", "2", "2").p("NS", "54", "33", "22"),
            // receiver: open tray under the breechblock, raised rear part, hinge knuckle at the front
            new Cube(-1, 1, -7, 2, 1, 7).inf(0.2)
                .p("E", "5434433").p("W", "5443443").p("U", "2100123", "2100123").p("D", "2222222", "2222222").p("NS", "33"),
            new Cube(-1, 2, -2, 2, 1, 2).inf(0.12)
                .p("EW", "54").p("U", "65", "54").p("D", "22", "22").p("NS", "43"),
            new Cube(-1, 2, -8, 2, 1, 1).inf(0.27)
                .p("E", "3").p("W", "3").p("U", "5", "4").p("D", "2", "2").p("NS", "43"),
            // sights
            new Cube(0, 3, -30.5, 0, 1, 2).inf(0.001).p("EW", "35"),
            // trigger guard and trigger
            new Cube(0, -3.2, -5.5, 0, 3, 8).inf(0.001)
                .p("EW", "43....34",
                         ".4....3.",
                         "..5454.."),
            new Cube(0, -2.1, -2.2, 0, 2, 1).inf(0.001).rot(0, -0.1, -1.7, 12, 0, 0).p("EW", "5", "6"),
            // lock plate on the right, two screws on the left
            new Cube(-1.27, -0.35, -6.2, 0, 3, 7).inf(0.001)
                .p("EW", ".23....",
                         "3544332",
                         ".232421"),
            new Cube(1.22, -0.1, -5.5, 0, 1, 5).inf(0.001).p("EW", "5...4"));

        bone("stock", "gun", v(0, 2.75, 0), v(-17.5, 0, 0),
            new Cube(-1, 0.75, 0, 2, 2, 16).inf(0.01)
                .p("EW", "bcdeffeedddccbcb", "bbccdeddccccbbbb")
                .p("U", "5bcccdccbbbbbbbb", "4bccdcccbbbbbbbb")
                .p("D", "bccdccdcbccdccbb", "bbccdccbbbcdcbbb").p("NS", "bb", "bb"));
        bone("stockbutt", "stock", v(0, 0.75, 16), v(17.5, 0, 0),
            new Cube(-1, 0.75, 6.75, 2, 5, 9)
                .p("EW", "ccddddccb", "..defffed", "....efedc", "......dcb", "........b")
                .p("U", "bcccdccdc", "bccddccdb").p("D", ".........", "........b").p("N", "..", "..", "..", "..", "..").p("S", "bb", "bb", "bb", "bb", "bb"),
            // steel buttplate
            new Cube(-1, 0.75, 15.75, 2, 5, 1).inf(0.02)
                .p("EW", "5", "4", "4", "3", "2").p("U", "6", "5").p("D", "2", "2").p("N", "..", "..", "..", "..", "..").p("S", "65", "54", "43", "54", "32"));

        // breechblock, hinged at its front upper edge: a positive x rotation (about +100) opens it forward and up
        bone("trapdoor", "gun", v(0, 3, -7), null,
            new Cube(-1, 2, -7, 2, 1, 5).inf(0.15)
                .p("E", "56766").p("W", "45655").p("U", "57665", "46554").p("D", "23332", "23432").p("N", "33").p("S", "64"));
        // thumb latch at the rear right of the block
        bone("latch", "trapdoor", v(-1, 2.5, -3.5), null,
            new Cube(-2, 2, -4, 1, 1, 1).inf(-0.12)
                .p("E", "7").p("U", "7").p("NS", "5").p("W", "4").p("D", "3"));
        bone("hammer", "gun", v(-1.4, 1, -1), null,
            new Cube(-1.45, 0.5, -3, 0, 5, 4).inf(0.001)
                .p("EW", "..57",
                         ".66.",
                         "766.",
                         ".65.",
                         ".54."));
        bone("ramrod", "gun", v(0, 0.1, -30), null,
            new Cube(-0.5, -0.4, -30.5, 1, 1, 24).inf(-0.25)
                .p("EW", "645454454445444444444444").p("U", "655555555555555555555555").p("D", "433333333333333333333333").p("N", "6").p("S", "3"));

        bone("attachment_optic", "gun", v(0, 3, -13.5), null);
        bone("attachment_bayonet", "gun", v(0, 0.5, -28.75), null);
        bone("attachment_muzzle", "gun", v(0, 1.75, -31.65), null);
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
        ImageIO.write(img, "png", root.resolve("textures/item/trapdoor_rifle.png").toFile());
        Files.writeString(root.resolve("geo/item/trapdoor_rifle.geo.json"), json());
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
            + "\t\t\t\t\"identifier\": \"geometry.trapdoor_rifle\",\n\t\t\t\t\"texture_width\": " + TEX + ",\n\t\t\t\t\"texture_height\": " + TEX + ",\n"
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
