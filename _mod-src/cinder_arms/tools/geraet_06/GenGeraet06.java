import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/**
 * Generates geo + texture of the Gerät 06 (Mauser prototype of the 1940s) with a retractable stock and vents in the metal handguard,
 * drawn in the style of the Falli: few boxes, about one pixel per unit. Vents, charge and blast: client/VentAir.
 * Usage (from _mod-src/cinder_arms): java tools/geraet_06/GenGeraet06.java src/main/resources/assets/cinder_arms
 *
 * Units: z runs from the muzzle (-27) to the shoulder plate (17), -x is the right side of the gun, the bore lies at y BORE.
 * Every face has its own piece of texture, painted with rows of palette characters:
 * sides: a string runs from the muzzle end to the butt end, rows from top to bottom;
 * up/down: the same string direction, rows from the right to the left side of the gun;
 * front/back: strings run from the right to the left side, rows from top to bottom. Faces without paint do not exist.
 */
public class GenGeraet06 {
    static final Map<Character, Integer> PAL = new HashMap<>();
    static {
        String[] p = {
            // handguard, red-brown
            "a1c0c09", "b29120e", "c361914", "d45211a", "e552a20", "f653327",
            // pistol grip, nearly black
            "g121315", "h1b1d20", "i272a2e", "j33373c",
            // dark blued steel, 0 = holes
            "0070707", "1151617", "21c1d1e", "3262728", "4303133", "53a3c3f", "6484b4e", "75b5f63",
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
        for (Object o : parts) if (o instanceof Cube c) l.add(c); else if (o instanceof Cube[] m) l.addAll(List.of(m)); else for (Object c : (List<?>) o) l.add((Cube) c);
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

    /** Upper and lower side of the metal handguard, where the vents sit. */
    static final double TOP = 2.85, BOTTOM = 0.35;
    static final double[] VENTS = {-20.5, -18.4, -16.3, -14.2};

    /** One louvre: hinged at its front edge, the rear edge opens, so the shooter sees the glow in the slot (bone rotation about x, client/VentAir). */
    static void vent(int i) {
        double z = VENTS[i];
        bone("vent_top_" + (i + 1), "gun", v(0, TOP + 0.03, z + 0.05), null,
            mid(1.7, TOP + 0.03, TOP + 0.2, z + 0.05, z + 1.2).p("U", "7", "6", "6", "5").p("D", "3").p("N", "6").p("S", "3").p("EW", "5"));
        bone("vent_bottom_" + (i + 1), "gun", v(0, BOTTOM - 0.03, z + 0.05), null,
            mid(1.7, BOTTOM - 0.2, BOTTOM - 0.03, z + 0.05, z + 1.2).p("D", "5", "4", "4", "4").p("U", "3").p("N", "5").p("S", "2").p("EW", "4"));
    }
    static Cube slotTop(int i) { return mid(1.9, TOP, TOP + 0.01, VENTS[i], VENTS[i] + 1.55).p("U", "00", "00"); }
    static Cube slotBottom(int i) { return mid(1.9, BOTTOM - 0.01, BOTTOM, VENTS[i], VENTS[i] + 1.55).p("D", "00", "00"); }

    /** Piece i of both stock rods, from the guides (0) to the shoulder plate (2). */
    static Cube[] rods(int i, String side, String top) {
        double z = 7.3 + 2.8 * i;
        return new Cube[]{box(-1.95, -1.45, 1.1, 1.6, z, z + 2.8).p("EW", side).p("U", top).p("D", "333".substring(0, top.length())),
            box(1.45, 1.95, 1.1, 1.6, z, z + 2.8).p("EW", side).p("U", top).p("D", "333".substring(0, top.length()))};
    }

    /** Curved magazine: pieces of the given length, each leaning a bit further forward. */
    static Cube[] magazine() {
        double y = -1.2, z = -6.1;
        double[] len = {4.0, 3.1, 3.1}, lean = {7, 15, 23};
        List<Cube> l = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            Cube c = new Cube(-0.8, y - len[i], z, 0.8, y + (i == 0 ? 0.8 : 0.45), z + 3.05).rot(0, y, z, -lean[i], 0, 0)
                .p("EW", "43534", "43534", "43534", i == 2 ? "33433" : "43534").p("N", "44", "44", "44", "43").p("S", "33", "33", "33", "32");
            if (i == 0) c.p("U", "2yz2", "2yz2");
            l.add(c);
            double a = Math.toRadians(lean[i]);
            y -= len[i] * Math.cos(a); z -= len[i] * Math.sin(a);
        }
        // floor plate, a bit wider
        l.add(new Cube(-0.95, y - 0.35, z - 0.2, 0.95, y + 0.1, z + 3.3).rot(0, y, z, -lean[2], 0, 0).p("EW", "55455").p("N", "5").p("S", "4").p("D", "3333", "3343").p("U", "4444"));
        return l.toArray(new Cube[0]);
    }

    static void model() {
        bone("root", null, v(0, 2.45, 1.075), null);
        bone("right_arm", "root", v(0,0,0), null);
        bone("left_arm", "root", v(0,0,0), null);

        bone("gun", "root", v(0, 1.5, 1), null, all(
            // ---- thin barrel, front sight on a high base ----
            tube(BORE, 0.95, -27, -22.6, s("54544"), s("44543"), s("33333"), s("32332")).p("N", "0"),
            mid(1.35, 0.92, 2.28, -26.3, -25).p("EW", "5", "4").p("U", "6").p("D", "2").p("N", "5", "4").p("S", "4", "3"),
            mid(0.7, 2.28, 4.2, -26.2, -25.1).p("EW", "55", "60", "54").p("N", "6", "5", "5").p("S", "5", "4", "4").p("U", "66"),
            mid(0.4, 4.2, 4.7, -25.9, -25.4).p("EWNS", "6").p("U", "7"),

            // ---- long metal handguard: smooth box with a pressed panel along the side, chamfered cap in front ----
            mid(1.4, 0.9, 2.3, -23.1, -22.4).p("EW", "5", "4").p("U", "6").p("D", "2").p("N", "44", "33"),
            mid(2, 0.6, 2.6, -22.4, -21.5).p("EW", "6", "5", "3").p("U", "6").p("D", "2").p("N", "55", "44", "33"),
            mid(2.3, BOTTOM, TOP, -21.5, -11.7).p("E", "5555655555", "4444444444", "3333333333").p("W", "5555556555", "4444444444", "3333333333").p("U", "6555565555", "5565555655").p("D", "3223322232", "2232223223").p("N", "55", "44", "33"),
            mid(2.56, 0.95, 2.1, -20.4, -12.9).p("E", "55565555", "44444344").p("W", "55555655", "44344444").p("U", "66666666").p("D", "22222222").p("N", "44").p("S", "33"),
            slotTop(0), slotTop(1), slotTop(2), slotTop(3), slotBottom(0), slotBottom(1), slotBottom(2), slotBottom(3),

            // ---- short wooden handguard, round ----
            mid(2.8, 0.75, 2.45, -11.9, -6.3).p("E", "deedee", "cddcdd").p("W", "eedeed", "ddcddc").p("U", "eeefee").p("D", "babbab").p("N", "cc", "bb").p("S", "bb"),
            mid(1.9, 0.15, 3.05, -11.9, -6.3).p("EW", "efeefe", "deddee", "bcbbcb").p("U", "effeef", "feeffe").p("D", "abaaba", "baabaa").p("N", "dd", "cc", "bb").p("S", "bb"),

            // ---- sight block over the wood, a trapezoid. The leaf is hinged at the front and rises a little to the notch, its lower edge is sunk
            // into the block over the whole length. The notch (bottom 4.45, top 4.8) stands on the block, the front sight (top 4.7) shows inside it ----
            mid(1.3, 2.9, 3.35, -11.2, -6.6).p("EW", "4444").p("U", "5555").p("N", "4").p("S", "3"),
            mid(1.28, 3.35, 3.75, -11, -7).p("EW", "4554").p("U", "5555").p("N", "5").p("S", "4"),
            mid(1.26, 3.75, 4.1, -10.8, -7.4).p("EW", "565").p("U", "666").p("N", "6").p("S", "4"),
            mid(1.1, 4, 4.25, -10.6, -10.1).p("EW", "7").p("U", "7").p("N", "6").p("S", "5"),
            under(0.9, 0.35, -10.3, 3.8, -7.9, 4.06).p("EW", "6656").p("U", "7667").p("N", "6"),
            mid(1.5, 4, 4.45, -7.95, -7.42).p("NS", "676").p("EW", "6").p("U", "777").p("D", "4"),
            box(-0.75, -0.25, 4.45, 4.8, -7.95, -7.42).p("EWNSU", "7"),
            box(0.25, 0.75, 4.45, 4.8, -7.95, -7.42).p("EWNSU", "7"),

            // ---- long round receiver tube, slot of the charging handle on the left ----
            mid(2.5, 0.75, 2.45, -6.3, 3.3).p("E", "4444455444", "3333333443").p("W", "4000000444", "3344333333").p("U", "5565556555").p("D", "2222222222").p("N", "33").p("S", "33"),
            mid(1.6, 0.3, 2.95, -6.3, 3.3).p("EW", "5555665555", "4444444444", "3333333333").p("U", "6666656666", "5666666566").p("N", "4", "3").p("S", "3"),

            // ---- square end block with two holes, a ring in front of it ----
            mid(2.7, 0.2, 3.05, 2.7, 3.4).p("EW", "6", "5", "3").p("U", "7").p("D", "2").p("N", "55", "44", "33").p("S", "3"),
            mid(2.6, -0.5, 3.05, 3.4, 7.5).p("EW", "5565", "4444", "4404", "3433", "3303").p("U", "6656", "5666").p("D", "2222").p("N", "4", "3").p("S", "445", "434", "333"),

            // ---- stamped lower: wide magazine well, grip frame ----
            mid(2.4, -1.9, 0.8, -6.4, -2.7).p("EW", "4544", "4434", "5555").p("U", "3").p("D", "22").p("N", "54", "43", "54").p("S", "33", "32", "43"),
            mid(2, -1, 0.8, -2.7, 2.9).p("EW", "444544", "334333").p("D", "223222").p("S", "3"),

            // ---- trigger guard and trigger, flat ----
            flat(0, -3, -3, "4...", ".444"),
            flat(0, -2.4, -1.5, "5", "5").rot(0, -1, -1, -8, 0, 0),

            // ---- pistol grip: dark, ribbed, leans back ----
            mid(1.8, -6.6, -0.6, -0.6, 1.9).rot(0, -0.8, 0.6, 28, 0, 0).p("EW", "ijj", "ghi", "ijj", "ghi", "ijj", "ghi", "ijj", "ghh").p("N", "j", "h", "j", "h", "j", "h", "j", "h").p("S", "i", "g", "i", "g", "i", "g", "i", "g").p("D", "ggg"),

            // ---- guides of the retractable stock beside the end block ----
            box(-2.1, -1.3, 0.8, 1.9, 3.7, 7.3).p("E", "6656", "4444").p("U", "6666").p("D", "2222").p("N", "5").p("S", "4"),
            box(1.3, 2.1, 0.8, 1.9, 3.7, 7.3).p("W", "6566", "4444").p("U", "6666").p("D", "2222").p("N", "5").p("S", "4")));


        // ---- retractable stock, pulled out in rest pose: shoulder plate on two rods. The rods are three pieces each that slide into one another
        // inside the guides, pushed in completely (equip animation) nothing sticks out at the front of the guides ----
        bone("stock", "gun", v(0, 1.35, 15.7), null, all(rods(2, "55", "67"),
            mid(4.1, 0.85, 1.85, 15.7, 16.6).p("EW", "5").p("U", "6666").p("D", "3333").p("N", "4554").p("S", "4444"),
            mid(2.2, -4.6, 2.2, 16.1, 17).p("EW", "5", "4", "4", "4", "4", "4", "3").p("U", "66").p("D", "22").p("N", "55", "44", "34", "44", "43", "44", "33").p("S", "55", "35", "53", "35", "53", "35", "44")));
        bone("stock_rods_2", "gun", v(0, 1.35, 12.9), null, rods(1, "655", "676"));
        bone("stock_rods_1", "gun", v(0, 1.35, 10.1), null, rods(0, "566", "677"));

        for (int i = 0; i < VENTS.length; i++) vent(i);

        // charging handle on the left side, z +5 = locked back
        bone("charging_handle", "gun", v(1.2, 2.0, -5), null,
            new Cube(1.2, 1.7, -5.45, 2.3, 2.4, -4.6).p("EW", "7").p("U", "7").p("D", "4").p("N", "6").p("S", "5"));

        bone("magazine", "gun", v(0, -1.2, -4.5), null, magazine());

        // scope leaning 40 degrees to the left like on the Vetterli (client/VetterliScope), struts on the shoulder of the receiver tube
        bone("attachment_optic", "gun", v(1.0, 2.95, -3.5), v(0, 0, 40));
        bone("attachment_bayonet", "gun", v(0, 0.7, -24), null);
        bone("attachment_muzzle", "gun", v(0, BORE, -26.9), null);
        // air streaks and glow while charging, drawn after everything else (client/VentAir, which has the slot positions relative to this)
        bone("air", "gun", v(0, BORE, -16.9), null);
    }

    public static void main(String[] a) throws Exception { write(a[0], "geraet_06"); }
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
