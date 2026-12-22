import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/**
 * Generates geo + texture of the Mosin-Nagant (skeleton and hand positions of Iron's musket, own model).
 * Usage (from _mod-src/cinder_arms): java tools/mosin_nagant/GenMosin.java src/main/resources/assets/cinder_arms
 *
 * Every face is painted by hand with rows of palette characters:
 * E/W/U/D: a string runs from the muzzle end to the butt end; rows of E/W go from top to bottom,
 * rows of U/D from the right to the left side of the gun. N/S: columns right to left, rows top to bottom.
 */
public class GenMosin {
    static final Map<Character, Integer> PAL = new HashMap<>();
    static {
        String[] p = {
            // wood, orange-brown
            "h2c160d", "i3f2114", "j53301d", "k683d25", "l7a4a2e", "m885638",
            // steel (musket), 0 = bore
            "0130811", "1282629", "23b3a3b", "3504f50", "4595d5f", "56e7174", "6868b90", "7a3a8ad", "8bcc0c3",
            // brass (clockwork rifle), copper
            "x73582f", "yae8446", "zd79d46", "c9a5636"};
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
            // blued barrel in front of the wood, turned by 45 degrees like the other rifles
            new Cube(-1, 0.75, -36, 2, 2, 7).inf(-0.3).rot(0, 1.75, 0, 0, 0, 45)
                .p("UE", "7544444", "6433333").p("WD", "6433333", "5322222").p("N", "00", "00").p("S", "00", "00"),
            new Cube(0, 2.45, -35, 0, 1, 2).inf(0.001).p("EW", "56"),
            // cleaning rod
            new Cube(-0.5, -0.3, -34, 1, 1, 4).inf(-0.25)
                .p("EW", "6544").p("U", "6655").p("D", "4333").p("N", "5").p("S", "3"),
            // steel nose cap, front band
            new Cube(-1, -0.25, -31, 2, 2, 1).inf(0.02).p("EW", "4", "3").p("U", "4", "4").p("D", "2", "2").p("NS", "44", "33"),
            new Cube(-1, -0.25, -29, 2, 2, 1).inf(0.24).p("EW", "6", "4").p("U", "5", "5").p("D", "3", "3").p("NS", "55", "33"),
            new Cube(-1, 0.75, -29, 2, 2, 1).inf(0.02).rot(0, 1.75, 0, 0, 0, 45).p("UE", "7", "6").p("WD", "5", "4").p("NS", "55", "44"),
            // full length forestock in three steps
            new Cube(-1, -0.25, -30, 2, 2, 7).inf(0.1)
                .p("EW", "klllllm", "jkkkkkk").p("U", "jjjjjjj", "jjjjjjj").p("D", "ijjjjji", "ijjjjii").p("NS", "jj", "ii"),
            new Cube(-1, -0.35, -23, 2, 2, 8).inf(0.16)
                .p("EW", "mmmlllll", "kkkkkkkk").p("U", "jjjjjjjj", "jjjjjjjj").p("D", "ijjjjjji", "iijjjjji").p("NS", "jj", "ii"),
            new Cube(-1, -0.6, -15, 2, 2, 6).inf(0.24)
                .p("EW", "lllmmm", "kkkkkk").p("U", "jjjjjj", "jjjjjj").p("D", "ijjjji", "ijjjji").p("NS", "jj", "ii"),
            // handguard over the barrel
            new Cube(-1, 0.75, -28, 2, 2, 12).inf(-0.08).rot(0, 1.75, 0, 0, 0, 45)
                .p("UE", "mmmmmmlllmmm", "llllllllllll").p("WD", "lllllkkkklll", "kkkkkkkkkkkk").p("NS", "kk", "kk"),
            // rear band
            new Cube(-1, -0.35, -16, 2, 2, 1).inf(0.32).p("EW", "6", "4").p("U", "5", "5").p("D", "3", "3").p("NS", "55", "33"),
            new Cube(-1, 0.75, -16, 2, 2, 1).inf(0.04).rot(0, 1.75, 0, 0, 0, 45).p("UE", "7", "6").p("WD", "5", "4").p("NS", "55", "44"),
            // barrel under the rear sight, sight base and leaf
            new Cube(-1, 0.75, -15, 2, 2, 5).inf(-0.2).rot(0, 1.75, 0, 0, 0, 45)
                .p("UE", "44444", "33333").p("WD", "33333", "22222").p("NS", "33", "33"),
            new Cube(-0.5, 2.05, -14.5, 1, 1, 4).inf(0.1)
                .p("EW", "6765").p("U", "7776").p("D", "3333").p("N", "6").p("S", "4"),
            // stock around the receiver with the finger groove
            new Cube(-1, -1, -9, 2, 2, 9).inf(0.3)
                .p("EW", "mmllllmml", "kjjjjkkkk").p("U", "jjjjjjjjj", "jjjjjjjjj").p("D", "ijjjjjjji", "ijjjjjjji").p("NS", "kk", "jj"),
            // receiver: front ring, open port with the magazine well, rear bridge with the clip guide
            new Cube(-1, 1.25, -10, 2, 1, 3).inf(0.25).p("EW", "443").p("U", "444", "443").p("D", "222", "222").p("NS", "44"),
            new Cube(-0.5, 0.75, -10, 1, 2, 3).inf(0.25).p("EW", "554", "333").p("U", "655").p("D", "222").p("NS", "5", "3"),
            new Cube(-1, 0.75, -7, 2, 1, 4).inf(0.24).p("EW", "5554").p("U", "1111", "1111").p("D", "2222", "2222").p("NS", "33"),
            new Cube(-1, 1.25, -2.5, 2, 1, 2).inf(0.25).p("EW", "65").p("U", "55", "54").p("D", "22", "22").p("NS", "55"),
            new Cube(-0.5, 0.75, -2.5, 1, 2, 2).inf(0.25).p("EW", "76", "44").p("U", "76").p("D", "22").p("NS", "6", "4"),
            // magazine, deeper towards the trigger guard
            new Cube(-1, -3.6, -6.3, 2, 3, 5).inf(-0.12).rot(0, -3.6, -1.3, -12, 0, 0)
                .p("E", "55667", "55667", "44556").p("W", "55667", "55667", "44556").p("U", "33333", "33333").p("D", "34443", "34443").p("NS", "55", "55", "44"),
            // trigger guard, trigger
            new Cube(0, -3.85, -1.5, 0, 3, 4).inf(0.001).p("EW", "...5", "...6", "6655"),
            new Cube(0.03, -2.95, -0.2, 0, 2, 1).inf(0.001).rot(0, -1.0, 0.3, 24, 0, 0).p("EW", "5", "6"));

        // wrist, slopes down from the receiver; steel tang under the cocking piece
        bone("stock", "gun", v(0, 0.8, -1), v(-16, 0, 0),
            new Cube(-1, -1.15, -1, 2, 2, 8).inf(0.13)
                .p("EW", "lllmmmll", "kkkkllkk").p("U", "544jkkkk", "544jkkkk").p("D", "ijjjjjji", "ijjjjjji").p("NS", "kk", "jj"));
        // butt: comb nearly level, underside covered by the sloping belly
        bone("stockbutt", "gun", v(0, -0.8, 5), v(-8, 0, 0),
            new Cube(-1, -5.8, 5, 2, 5, 10).inf(0.05)
                .p("EW", "llmmmmmmml", "klllllllll", "..kkklllll", ".......kkk", "..........")
                .p("U", "kllllllllk", "kllllllllk").p("D", "..........", "..........")
                .p("N", "kk", "jj", "..", "..", "..").p("S", "jj", "jj", "ii", "ii", "hh"),
            new Cube(-1, -5.8, 15, 2, 5, 1).inf(0.08)
                .p("EW", "6", "5", "5", "4", "4").p("U", "6", "5").p("D", "3", "3").p("NS", "56", "45", "45", "54", "44"));
        bone("belly", "gun", v(0, -3.4, 5), v(-21, 0, 0),
            new Cube(-1, -3.4, 4, 2, 2, 11).inf(0.02)
                .p("EW", "lllllllllll", "kkkkkkkkkkk").p("U", "...........", "...........").p("D", "ijjjjjjjjji", "ijjjjjjjjji").p("NS", "jj", "ii"));

        // bolt: turns around the bore axis, slides back 4 units
        bone("bolt", "gun", v(0, 1.75, -3), null,
            new Cube(-0.5, 1.25, -7, 1, 1, 6).inf(0.3)
                .p("EW", "766656").p("U", "787776").p("D", "444444").p("N", "3").p("S", "4"),
            // handle collar
            new Cube(-1, 1.25, -3.5, 2, 1, 1).inf(0.22).p("EW", "6").p("U", "7", "6").p("D", "3", "3").p("NS", "56"),
            new Cube(-0.5, 0.75, -3.5, 1, 2, 1).inf(0.22).p("EW", "7", "5").p("U", "8").p("D", "3").p("NS", "6", "5"),
            // cocking piece with its knob
            new Cube(-0.5, 1.25, -0.6, 1, 1, 2).inf(0.22).p("EW", "66").p("U", "77").p("D", "44").p("NS", "5"),
            new Cube(-0.5, 1.25, 1.1, 1, 1, 1).inf(0.3).p("EW", "7").p("U", "8").p("D", "4").p("N", "5").p("S", "7"));
        bone("bolt_handle", "bolt", v(-1.2, 1.75, -3), v(0, 0, 0),
            new Cube(-2, -0.6, -3.5, 1, 3, 1).inf(-0.25)
                .p("EW", "7", "6", "6").p("U", "7").p("D", "4").p("NS", "6", "6", "5"),
            new Cube(-2.1, -1.35, -3.5, 1, 1, 1).inf(0.14)
                .p("EW", "7").p("U", "8").p("D", "5").p("NS", "6"));

        // stripper clip standing in the clip guide with five rounds; hidden unless a clip is being loaded (MosinClipAdjuster)
        bone("clip", "gun", v(0, 2.2, -4), null,
            new Cube(-0.5, 1.8, -4.5, 1, 4, 1).inf(-0.28)
                .p("EW", "7", "6", "6", "5").p("U", "7").p("D", "4").p("NS", "7", "6", "6", "5"));
        Cube[] r = new Cube[5];
        for (int i = 0; i < 5; i++) r[i] = round(1.9 + 0.58 * i);
        bone("clip_rounds", "clip", v(0, 2.2, -5.5), null, r);
        // single round between the fingers, hidden unless rounds are loaded one by one
        bone("cartridge", "gun", v(0, 2.4, -5.5), null, round(1.9));

        // scope mount, turned 40 degrees to the left around the bore axis (y 1.75) like on the Vetterli: the clip needs the space above the port
        bone("attachment_optic", "gun", v(0.8, 2.71, -8), v(0, 0, 40));
        bone("attachment_bayonet", "gun", v(0, 0.5, -33), null);
        bone("attachment_muzzle", "gun", v(0, 1.75, -35.7), null);
    }
    /** brass case, copper bullet at the front */
    static Cube round(double y) {
        return new Cube(-0.5, y, -7, 1, 1, 3).inf(-0.22).p("EW", "cyz").p("U", "czz").p("D", "cxx").p("N", "c").p("S", "y");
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
        ImageIO.write(img, "png", root.resolve("textures/item/mosin_nagant.png").toFile());
        Files.writeString(root.resolve("geo/item/mosin_nagant.geo.json"), json());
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
            + "\t\t\t\t\"identifier\": \"geometry.mosin_nagant\",\n\t\t\t\t\"texture_width\": " + TEX + ",\n\t\t\t\t\"texture_height\": " + TEX + ",\n"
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
