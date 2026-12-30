import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/**
 * Generates geo + texture of the Dolch 96 (semi-automatic pistol with a fixed magazine in front of the trigger, loaded from above).
 * Reference: https://hunt.kamille.ovh/arsenal/weapon/Dolch_96 (left side); there 10.4 picture pixels are one unit.
 * Kept as simple as Iron's Blackpowder Revolver (few boxes, about one texture pixel per unit) and painted in its colours, no wear marks.
 * Usage (from _mod-src/cinder_arms): java tools/dolch_96/GenDolch.java src/main/resources/assets/cinder_arms
 *
 * Units: z runs from the muzzle to the grip, -x is the right side of the gun. Every painted face has its own piece of texture:
 * sides: a string runs from the muzzle end to the rear end, rows from top to bottom;
 * up/down: the same string direction, rows from the right to the left side of the gun;
 * front/back: strings run from the right to the left side, rows from top to bottom. Faces without paint do not exist.
 *
 * Moving bones: bolt (z +STROKE = open, STROKE is in GenDolchAnimations), hammer (x turned forward = fallen), trigger,
 * clip with clip_rounds (stripper clip, ten rounds) and cartridge (single round): only visible while the hand holds them (DolchClipAdjuster).
 */
public class GenDolch {
    static final Map<Character, Integer> PAL = new HashMap<>();
    static {
        // colours of Iron's Blackpowder Revolver
        String[] p = {
            // dark steel, 0 = bore
            "0080808", "1131316", "21c1c21", "326262d", "4313139",
            // brass
            "a5a4422", "b73582f", "c846b44", "dae8446", "ed79d46", "ff2c175", "gfae8cd",
            // dark wood
            "i2b150b", "j482816", "k5f351d",
            // bullet
            "w895037"};
        for (String s : p) PAL.put(s.charAt(0), 0xff000000 | Integer.parseInt(s.substring(1), 16));
        PAL.put('.', 0);
    }
    static final int TEX = 64;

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
    static Cube box(double x0, double x1, double y0, double y1, double z0, double z1) { return new Cube(x0, y0, z0, x1, y1, z1); }
    /** symmetric box */
    static Cube mid(double w, double y0, double y1, double z0, double z1) { return new Cube(-w / 2, y0, z0, w / 2, y1, z1); }
    /** Flat pixel drawing like on Iron's guns: exactly one pixel per unit, seen from both sides, '.' = transparent. */
    static Cube flat(double x, double y, double z, String... rows) { return new Cube(x - 0.001, y, z, x + 0.001, y + rows.length, z + rows[0].length()).p("EW", rows); }
    /** Beam whose upper edge runs from (z0, y0) to (z1, y1), thick downwards. */
    static Cube beam(double w, double thick, double z0, double y0, double z1, double y1) {
        return mid(w, y0 - thick, y0, z0, z0 + Math.hypot(z1 - z0, y1 - y0)).rot(0, y0, z0, Math.toDegrees(Math.atan2(y1 - y0, z1 - z0)), 0, 0);
    }
    /** Beam whose lower edge runs from (z0, y0) to (z1, y1), thick upwards. */
    static Cube under(double w, double thick, double z0, double y0, double z1, double y1) {
        return mid(w, y0, y0 + thick, z0, z0 + Math.hypot(z1 - z0, y1 - y0)).rot(0, y0, z0, Math.toDegrees(Math.atan2(y1 - y0, z1 - z0)), 0, 0);
    }
    /** Tube along z: a box turned by 45 degrees; shades from bright to dark: up right / up left, down left / right. */
    static Cube tube(double y, double d, double z0, double z1, String up, String down) {
        return mid(d, y - d / 2, y + d / 2, z0, z1).rot(0, y, 0, 0, 0, 45).p("E", up).p("U", up).p("W", down).p("D", down);
    }
    static Cube plain(Cube c, String side, String up, String down) { return c.p("EWNS", side).p("U", up).p("D", down); }

    record Bone(String name, String parent, double[] pivot, double[] rot, List<Cube> cubes) {}
    static final List<Bone> BONES = new ArrayList<>();
    static void bone(String n, String parent, double[] piv, double[] rot, Cube... c) { BONES.add(new Bone(n, parent, piv, rot, List.of(c))); }
    static double[] v(double a, double b, double c) { return new double[]{a,b,c}; }
    static Cube[] all(Object... parts) {
        List<Cube> l = new ArrayList<>();
        for (Object o : parts) if (o instanceof Cube c) l.add(c); else for (Cube c : (Cube[]) o) l.add(c);
        return l.toArray(new Cube[0]);
    }


    /** The whole gun sits this much lower than it is drawn here, so that the hand holds the grip right below the frame (also in GenDolchAnimations). */
    static final double DROP = 1.6;
    static final double BORE = 5.3, GRIP_TILT = 9;

    static Cube grip(Cube c) { return c.rot(0, 1.7, 2.6, GRIP_TILT, 0, 0); }
    /** One round, tip forward, lying along z around (x, y); z0 = base. */
    static Cube round(double x, double y, double z0) {
        return box(x - 0.23, x + 0.23, y - 0.23, y + 0.23, z0 - 2.2, z0).p("EW", "wfed").p("U", "wffe").p("D", "wddc").p("N", "w").p("S", "d");
    }

    static void model() {
        bone("root", null, v(0, 2.2, 2.5), null);
        bone("right_arm", "root", v(0,0,0), null);
        bone("left_arm", "root", v(0,0,0), null);

        bone("gun", "root", v(0, 2.2, 2.5), null,
            // ---- barrel: one tube with a collar, front sight ----
            tube(BORE, 1.15, -15.6, -7, "234322123", "123211112").p("N", "0"),
            mid(1.4, 4.6, 6, -7.4, -6.7).p("EW", "3", "2").p("U", "4").p("D", "1").p("N", "3", "2"),
            mid(0.4, BORE + 0.5, BORE + 1.35, -15.3, -14).p("EW", "32").p("U", "43").p("N", "3").p("S", "1"),

            // ---- receiver: the front half is open above the magazine, the bolt closes it ----
            mid(1.5, 4.3, 5.35, -6.7, 2.4).p("EW", "232211232").p("U", "111111111").p("D", "1").p("N", "2").p("S", "2"),
            box(-0.75, -0.5, 5.35, 6, -6.7, -2).p("E", "34433").p("W", "1111").p("U", "44334").p("N", "3").p("S", "2"),
            box(0.5, 0.75, 5.35, 6, -6.7, -2).p("W", "34433").p("E", "1111").p("U", "44334").p("N", "3").p("S", "2"),
            mid(1, 5.35, 6, -6.7, -5.35).p("U", "4").p("N", "3").p("S", "1"),
            // taller rear half around the bolt, rear sight on it
            mid(1.5, 5.35, 6.3, -2, 2.4).p("EW", "3432").p("U", "4343", "3433").p("N", "3").p("S", "2"),
            mid(0.7, 6.3, 6.6, -1.9, -1.2).p("EW", "2").p("U", "3").p("N", "2").p("S", "1"),
            // brass rail between receiver and frame
            mid(1.7, 4.05, 4.5, -6, 2.4).p("EW", "edccbccd").p("U", "eeddccde").p("D", "b").p("N", "e").p("S", "d"),

            // ---- frame with the magazine in front of the trigger, brass floor plate ----
            mid(1.6, 2.6, 4.35, -5.5, 3.6).p("EW", "323221123", "212111112").p("U", "3").p("D", "1").p("N", "3", "2").p("S", "3", "2"),
            mid(1.55, 0.8, 2.6, -5.5, -2.45).p("EW", "322", "211").p("N", "3", "2").p("S", "2", "1"),
            mid(1.75, 0.35, 0.85, -5.65, -2.35).p("EW", "edc").p("U", "e").p("D", "bbb").p("N", "f").p("S", "c"),
            mid(1.58, 1.6, 2.6, 0.9, 3.5).p("EW", "211").p("D", "1").p("N", "2").p("S", "2"),

            // ---- trigger guard ----
            mid(0.6, 0.4, 0.85, -2.35, 1.3).p("EW", "dccb").p("U", "e").p("D", "b").p("S", "c"),
            mid(0.6, 0.85, 1.6, 0.9, 1.3).p("EW", "b").p("N", "d").p("S", "c"),

            // ---- grip: dark wood, brass butt plate ----
            grip(mid(1.6, -0.9, 1.9, 1.5, 3.5)).p("EW", "jkk", "kkj", "jkj").p("N", "j", "k", "j").p("S", "k", "j", "j"),
            grip(mid(1.8, -3.6, -0.9, 1.4, 3.75)).p("EW", "kkj", "jkj", "iji").p("N", "k", "j", "i").p("S", "k", "j", "i").p("U", "j"),
            grip(mid(1.85, -4.3, -3.6, 1.35, 3.8)).p("EW", "edc").p("N", "e").p("S", "c").p("D", "bbb").p("U", "d"));

        bone("trigger", "gun", v(0, 2.5, -0.9), null,
            new Cube(-0.17, 1.1, -1.05, 0.17, 2.65, -0.65).rot(0, 2.5, -0.9, -8, 0, 0).p("EW", "a", "c").p("N", "b", "d").p("S", "a").p("D", "b"));

        // ---- brass hammer with its hole, cocked; turned around the pin in the frame ----
        bone("hammer", "gun", v(0, 3.7, 3.3), null,
            hammer(3.6, 4.2, 3.2, 4.3, "d", "e", "b"), hammer(4.6, 5, 4.3, 5.6, "gf", "f", "d"), hammer(3.4, 3.8, 4.3, 5.6, "dc", "d", "b"),
            hammer(3.8, 4.6, 4.3, 4.65, "e", "e", "b"), hammer(3.8, 4.6, 5.25, 5.6, "d", "d", "b"));

        // ---- bolt: closes the opening, its end sticks out behind the receiver ----
        bone("bolt", "gun", v(0, 5.6, 2.5), null,
            mid(0.98, 5.36, 5.92, -5.35, 2.5).p("EW", "2").p("U", "21122112").p("N", "2").p("S", "1"),
            mid(1.3, 4.9, 6.15, 2.45, 3).p("EW", "4", "2").p("U", "4").p("D", "1").p("N", "1").p("S", "4", "2"));

        bone("attachment_bayonet", "gun", v(0, 4.75, -11.6), null);
        bone("attachment_muzzle", "gun", v(0, BORE, -15.5), null);
        // 40 degrees to the left like on the other guns, so that the clip can come from above (Ember Sight: straight on top, see EmberSightRenderer)
        bone("attachment_optic", "gun", v(0.84, 6.3, -0.6), v(0, 0, 40));

        // ---- stripper clip above the opening: ten rounds on a steel strip behind them; rest = clip foot sits in the receiver ----
        Cube[] rounds = new Cube[10];
        for (int i = 0; i < 10; i++) rounds[i] = round(0, 6.3 + 0.47 * i, -2.75);
        bone("clip", "gun", v(0, 6.1, -2.7), null,
            mid(0.7, 5.75, 10.95, -2.76, -2.55).p("EW", "4", "3", "4", "3", "4").p("N", "2").p("S", "4", "3", "4", "3", "4").p("U", "4").p("D", "2"));
        bone("clip_rounds", "clip", v(0, 6.1, -2.7), null, rounds);
        bone("cartridge", "gun", v(0, 6.3, -3.8), null, round(0, 6.3, -2.75));
    }
    static Cube hammer(double y0, double y1, double z0, double z1, String side, String up, String down) {
        return mid(0.5, y0, y1, z0, z1).rot(0, 3.7, 3.3, 25, 0, 0).p("EW", side).p("UN", up).p("DS", down);
    }

    public static void main(String[] a) throws Exception { model(); write(a[0], "dolch_96"); }
    static void write(String dir, String name) throws Exception {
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
        BONES.clear();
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
    static double[] low(double[] d) { return v(d[0], d[1] - DROP, d[2]); }
    static String json(String name) {
        StringBuilder s = new StringBuilder("{\n\t\"format_version\": \"1.12.0\",\n\t\"minecraft:geometry\": [\n\t\t{\n\t\t\t\"description\": {\n"
            + "\t\t\t\t\"identifier\": \"geometry." + name + "\",\n\t\t\t\t\"texture_width\": " + TEX + ",\n\t\t\t\t\"texture_height\": " + TEX + ",\n"
            + "\t\t\t\t\"visible_bounds_width\": 6,\n\t\t\t\t\"visible_bounds_height\": 3,\n\t\t\t\t\"visible_bounds_offset\": [0, 0.5, 0]\n\t\t\t},\n\t\t\t\"bones\": [\n");
        String names = "EWUDNS"; String[] full = {"east", "west", "up", "down", "north", "south"};
        for (int i = 0; i < BONES.size(); i++) {
            Bone b = BONES.get(i);
            s.append("\t\t\t\t{\n\t\t\t\t\t\"name\": \"").append(b.name).append("\"");
            if (b.parent != null) s.append(",\n\t\t\t\t\t\"parent\": \"").append(b.parent).append("\"");
            s.append(",\n\t\t\t\t\t\"pivot\": ").append(arr(b.name.endsWith("_arm") ? b.pivot : low(b.pivot)));
            if (b.rot != null) s.append(",\n\t\t\t\t\t\"rotation\": ").append(arr(b.rot));
            if (!b.cubes.isEmpty()) {
                s.append(",\n\t\t\t\t\t\"cubes\": [\n");
                for (int k = 0; k < b.cubes.size(); k++) {
                    Cube c = b.cubes.get(k);
                    s.append("\t\t\t\t\t\t{\"origin\": ").append(arr(low(c.o))).append(", \"size\": ").append(arr(c.s));
                    if (c.rot != null) s.append(", \"pivot\": ").append(arr(low(c.pivot))).append(", \"rotation\": ").append(arr(c.rot));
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

