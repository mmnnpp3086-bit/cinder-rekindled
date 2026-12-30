import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/**
 * Generates geo + texture of the Uppercut and the Chaincut: the Conversion and its chain version for long cartridges.
 * Chambers 2 px longer, frame stretched to match, thicker barrel, heavier frame. Based on tools/conversion/GenConversion.java.
 * Usage (from _mod-src/cinder_arms): java tools/uppercut/GenUppercut.java src/main/resources/assets/cinder_arms
 *
 * Every face is painted by hand with rows of palette characters:
 * E/W/U/D: a string runs from the muzzle end to the butt end; rows of E/W go from top to bottom,
 * rows of U/D from the right to the left side of the gun. N/S: columns right to left, rows top to bottom.
 * Geo +x is the left side of the gun. The hammer is modelled lowered, idle cocks it.
 */
public class GenUppercut {
    static final Map<Character, Integer> PAL = new HashMap<>();
    static {
        String[] p = {
            // colours of Iron's Blackpowder Revolver: dark wood
            "i2b150b", "j381f12", "k482816", "l482816", "m5f351d",
            // dark steel, 0 = bore
            "0080808", "2131316", "3131316", "41c1c21", "526262d", "6313139", "7313139",
            // brass, dark to light
            "a5a4422", "b73582f", "c846b44", "dae8446", "ed79d46", "ff2c175", "gfae8cd"};
        for (String s : p) PAL.put(s.charAt(0), 0xff000000 | Integer.parseInt(s.substring(1), 16));
        PAL.put('.', 0);
    }
    static final int TEX = 64;

    static class Cube {
        double[] o, s, pivot, rot; double inflate; int u, v; Cube share;
        Map<Character, String[]> faces = new LinkedHashMap<>();
        Cube(double x, double y, double z, double a, double b, double c) { o = new double[]{x,y,z}; s = new double[]{a,b,c}; }
        Cube inf(double i) { inflate = i; return this; }
        Cube rot(double px, double py, double pz, double rx, double ry, double rz) { pivot = new double[]{px,py,pz}; rot = new double[]{rx,ry,rz}; return this; }
        /** faces: letters out of E(right) W(left) U D N(front) S(back) */
        Cube p(String f, String... rows) { for (char c : f.toCharArray()) faces.put(c, rows); return this; }
        /** uses the texture of another cube of the same size */
        Cube like(Cube c) { share = c; return this; }
        int w() { return 2*((int)s[0]+(int)s[2]); }
        int h() { return (int)s[1]+(int)s[2]; }
    }
    record Bone(String name, String parent, double[] pivot, double[] rot, List<Cube> cubes) {}
    static final List<Bone> BONES = new ArrayList<>();
    static void bone(String n, String parent, double[] piv, double[] rot, Cube... c) { BONES.add(new Bone(n, parent, piv, rot, List.of(c))); }
    static double[] v(double a, double b, double c) { return new double[]{a,b,c}; }

    // --- chain path: half circle over the cylinder, two straight strands, half circle at the bottom ---
    static final int LINKS = 17;
    static final double R = 2, PITCH = 1.16, TOP = 4.5, STRAND = (LINKS*PITCH - 2*Math.PI*R)/2;
    /** link i (0 = in line with the barrel, then over the left side down): x, y, angle around z in degrees (outer face away from the loop) */
    static double[] link(double i) {
        double s = ((i % LINKS + LINKS) % LINKS)*PITCH, q = Math.PI*R/2, a;
        if (s <= q) { a = s/R; return new double[]{R*Math.sin(a), TOP-R+R*Math.cos(a), Math.toDegrees(a)}; }
        s -= q;
        if (s <= STRAND) return new double[]{R, TOP-R-s, 90};
        s -= STRAND;
        if (s <= 2*q) { a = Math.PI/2 + s/R; return new double[]{R*Math.sin(a), TOP-R-STRAND+R*Math.cos(a), Math.toDegrees(a)}; }
        s -= 2*q;
        if (s <= STRAND) return new double[]{-R, TOP-R-STRAND+s, 270};
        s -= STRAND;
        a = 1.5*Math.PI + s/R; return new double[]{R*Math.sin(a), TOP-R+R*Math.cos(a), Math.toDegrees(a)};
    }

    /** six sided prism out of three cubes; every side has a rib and a flute */
    static Cube[] hex(double cy, double z, double inflate, String rib, String flute, String back) {
        Cube a = new Cube(-1, cy-1.55, z, 2, 3.1, 5).inf(inflate).p("UD", rib, flute).p("EW", "ddddd", "ddddd", "ddddd").p("N", "bc", "ab", "bc").p("S", back, back, back);
        return new Cube[]{a,
            new Cube(-1, cy-1.55, z+0.012, 2, 3.1, 5).inf(inflate).rot(0, cy, 0, 0, 0, 60).like(a),
            new Cube(-1, cy-1.55, z-0.012, 2, 3.1, 5).inf(inflate).rot(0, cy, 0, 0, 0, 120).like(a)};
    }

    static double PORT_X, PORT_Y, SLOT_IN, SLOT_LOW;
    static String[] row(String s, int n) { String[] r = new String[n]; Arrays.fill(r, s); return r; }

    static void model(boolean chain) {
        // chamber next to the barrel on the right: the rod pushes the case out here and the new cartridge goes in here
        PORT_X = chain ? link(-1)[0] : -0.7; PORT_Y = chain ? link(-1)[1] : 3.76;
        SLOT_IN = PORT_X + 0.4; SLOT_LOW = PORT_Y - 0.42;
        BONES.clear();
        bone("root", null, v(0, 1.4, 2.5), null);
        bone("right_arm", "root", v(0,0,0), null);
        bone("left_arm", "root", v(0,0,0), null);
        bone("gun", "root", v(0, 1.4, 2.5), null,
            // frame below the cylinder, underside rises towards the muzzle
            new Cube(-1, 1.4, -6, 2, 1, 7).inf(0.12)
                .p("EW", "4555565").p("U", "3333344", "3333344").p("D", "3333333", "3333333").p("N", "44").p("S", "44"),
            new Cube(-1, 0.9, -5, 2, 1, 6).inf(0.1).rot(0, 0.9, 1, -7, 0, 0)
                .p("EW", "444555").p("U", "333333", "333333").p("D", "333344", "333344").p("N", "44").p("S", "33"),
            // back of the frame with the hammer slot
            new Cube(-1, 0.9, 0, 2, 2, 1).inf(0.13)
                .p("EW", "5", "4").p("U", "6", "6").p("D", "4", "4").p("N", "33", "33").p("S", "54", "44"),
            // recoil shield with an open loading slot on the right side, see the bone gate
            new Cube(SLOT_IN+0.3, 2.55, -0.15, 1.05-SLOT_IN-0.3, 2.1, 1.1).inf(0.3)
                .p("EW", "7", "5").p("U", row("7", chain ? 1 : 1)).p("D", row("4", 1)).p("N", "4", "4").p("S", "6", "5"),
            new Cube(-1.35, 2.25, -0.45, SLOT_IN+1.35, SLOT_LOW-2.25, 1.7)
                .p("EW", "5").p("U", "3").p("D", "4").p("N", "4").p("S", "5"),
            // barrel, turned by 45 degrees, thicker in front of the cylinder
            new Cube(-0.5, 4, -16.4, 1, 1, 11).inf(0.17).rot(0, 4.5, 0, 0, 0, 45)
                .p("UE", "65544454445").p("WD", "44333343333").p("N", "0").p("S", "2"),
            new Cube(-0.5, 4, -7.7, 1, 1, 2).inf(0.36).rot(0, 4.5, 0, 0, 0, 45)
                .p("UE", "66").p("WD", "54").p("N", "5").p("S", "4"),
            // front of the frame that carries the barrel
            new Cube(-1, 2.2, -6.7, 2, 2, 1).inf(0.0)
                .p("EW", "5", "4").p("U", "5", "5").p("D", "3", "3").p("N", "44", "33").p("S", "33", "33"),
            new Cube(-0.5, 2.75, -9.4, 1, 1, 3).inf(0.28).rot(0, 2.6, -6.4, -12, 0, 0)
                .p("EW", "445").p("U", "444").p("D", "333").p("N", "4").p("S", "3"),
            // trigger guard, trigger
            new Cube(0, -0.9, -2.9, 0, 3, 4).inf(0.001)
                .p("EW", "eeef", "d..e", ".cd."),
            new Cube(0.03, -0.1, -1, 0, 2, 1).inf(0.001).rot(0, 1.4, -0.5, 18, 0, 0).p("EW", "d", "e"),
            // grip: slopes down from the frame, gets wider at the bottom; wood on all sides
            new Cube(-1, -0.5, 0.9, 2, 3, 4).inf(-0.03).rot(0, 2.5, 0.9, -24, 0, 0)
                .p("EW", "lmmm", "klll", "kkll").p("U", "mlmm", "mmlm").p("D", "jjjj", "jjjj").p("N", "ll", "kk", "jj").p("S", "ml", "lm", "ll"),
            new Cube(-1, -2.95, 1.55, 2, 4, 3).inf(0.02).rot(0, 1.05, 4.55, 15, 0, 0)
                .p("EW", "llm", "kml", "klm", "kkl").p("U", "kkm", "kkl").p("D", "iij", "iij")
                .p("N", "ll", "kk", "kk", "jj").p("S", "ml", "lm", "ll", "lk"),
            new Cube(-1, -3.8, 1.55, 2, 1, 3).inf(0.14).rot(0, 1.05, 4.55, 15, 0, 0)
                .p("EW", "jkk").p("U", "jkk", "jkk").p("D", "iij", "iij").p("N", "jj").p("S", "kj"));

        // ejector rod on the right side, slides back through the cylinder during the reload
        bone("ejector", "gun", v(PORT_X, PORT_Y, -9), null,
            new Cube(PORT_X-0.5, PORT_Y-0.5, -12.6, 1, 1, 7).inf(-0.17).rot(PORT_X, PORT_Y, 0, 0, 0, 45)
                .p("UE", "feeddde").p("WD", "dcccbbc").p("N", "e").p("S", "c"));
        bone("hammer", "gun", v(0, 2.6, 0.7), null,
            new Cube(-0.5, 2.3, 0.35, 1, 3, 1).inf(-0.15).rot(0, 2.6, 0.7, -6, 0, 0)
                .p("EW", "e", "d", "c").p("U", "f").p("D", "b").p("N", "d", "c", "c").p("S", "f", "e", "d"),
            new Cube(-0.5, 4.35, 0.9, 1, 1, 2).inf(-0.17).rot(0, 4.85, 0.9, 20, 0, 0)
                .p("EW", "ef").p("U", "fg").p("D", "cc").p("N", "e").p("S", "g"));

        if (!chain) {
            bone("cylinder_spin", "gun", v(0, 3.75, -1.8), null, hex(3.75, -5.35, -0.12, "feefg", "bccbe", "cd"));
        } else {
            bone("cylinder_spin", "gun", v(0, TOP-R, -1.8), null, hex(TOP-R, -5.3, -0.25, "56666", "34445", "44"));
            Cube[] first = null;
            for (int i = 0; i < LINKS; i++) {
                double[] l = link(i);
                // six sided chamber out of three cubes, flat side outwards; brass with an iron ring near the muzzle end
                Cube[] c = new Cube[3];
                for (int k = 0; k < 3; k++) {
                    c[k] = new Cube(l[0]-0.5, l[1]-0.707, -5.65 + 0.012*k, 1, 1.414, 5.4).inf(-0.217).rot(l[0], l[1], 0, 0, 0, 60*k);
                    if (i > 0) c[k].like(first[k]);
                    else c[k].p("U", k == 0 ? "f6eef" : k == 1 ? "d5dde" : "b4bbc").p("D", k == 2 ? "d5dde" : "b4bbc").p("EW", "c4ccc").p("N", "a").p("S", "b");
                }
                if (i == 0) first = c;
                bone("link" + i, "gun", v(l[0], l[1], -3), v(0, 0, l[2]), c);
            }
        }
        // loading gate, swings out to the right during the reload
        bone("gate", "gun", v(-1.35, SLOT_LOW, 0.8), null,
            new Cube(-1.4, SLOT_LOW, 0.3, SLOT_IN+1.4, 1, 1).inf(-0.02).p("EW", "7").p("U", "7").p("D", "5").p("N", "4").p("S", "6"));
        // long cartridge in the left hand, modelled pushed in; only visible during the reload (LongCartridgeAdjuster)
        bone("cartridge", "gun", v(PORT_X, PORT_Y, 1.2), null,
            new Cube(PORT_X-0.5, PORT_Y-0.5, -1.8, 1, 1, 3).inf(-0.12).p("UE", "fee").p("WD", "dcc").p("N", "c").p("S", "f"),
            new Cube(PORT_X-0.5, PORT_Y-0.5, -2.55, 1, 1, 1).inf(-0.22).p("UE", "4").p("WD", "3").p("N", "5").p("S", "3"));
        bone("attachment_optic", "gun", v(0, 5.6, -7), null);
        bone("attachment_bayonet", "gun", v(0, 3.4, -12.6), null);
        bone("attachment_muzzle", "gun", v(0, 4.5, -16.6), null);
    }

    public static void main(String[] a) throws Exception {
        write(Path.of(a[0]), "uppercut", false);
        write(Path.of(a[0]), "chaincut", true);
    }

    static void write(Path root, String name, boolean chain) throws Exception {
        model(chain);
        // shelf packing of the box UV footprints, tallest first
        List<Cube> all = new ArrayList<>();
        for (Bone b : BONES) for (Cube c : b.cubes) if (c.share == null) all.add(c);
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
        for (Bone b : BONES) for (Cube c : b.cubes) if (c.share != null) { c.u = c.share.u; c.v = c.share.v; }
        ImageIO.write(img, "png", root.resolve("textures/item/" + name + ".png").toFile());
        Files.writeString(root.resolve("geo/item/" + name + ".geo.json"), json(name));
        System.out.println(name + ": cubes " + all.size() + ", texture rows used " + bottom);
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

    static String n(double d) { d = Math.round(d*10000)/10000.0; return d == Math.rint(d) ? Long.toString((long)d) : Double.toString(d); }
    static String arr(double[] d) { return "[" + n(d[0]) + ", " + n(d[1]) + ", " + n(d[2]) + "]"; }
    static String json(String name) {
        StringBuilder s = new StringBuilder("{\n\t\"format_version\": \"1.21.0\",\n\t\"minecraft:geometry\": [\n\t\t{\n\t\t\t\"description\": {\n"
            + "\t\t\t\t\"identifier\": \"geometry." + name + "\",\n\t\t\t\t\"texture_width\": " + TEX + ",\n\t\t\t\t\"texture_height\": " + TEX + ",\n"
            + "\t\t\t\t\"visible_bounds_width\": 3,\n\t\t\t\t\"visible_bounds_height\": 2.5,\n\t\t\t\t\"visible_bounds_offset\": [0, 0.75, 0]\n\t\t\t},\n\t\t\t\"bones\": [\n");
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
