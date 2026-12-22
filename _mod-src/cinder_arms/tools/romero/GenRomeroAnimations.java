import com.google.gson.*;
import java.nio.file.*;
import java.util.*;

/**
 * Writes all animations of the Romero (idle, fire, reload, equip).
 * Usage: java -cp gson.jar GenRomeroAnimations.java src/main/resources/assets/cinder_arms/animations/item/romero.animation.json
 *
 * Same conventions as tools/alamo/GenAlamoAnimations.java: the left hand works the gun, break_action rotation x +28 = open.
 * Reload (2.3 s, cues in CinderGuns.ROMERO): break open 0.20-0.38, pull the empty shell 0.60-0.72, insert the new one 1.16-1.28, snap shut 1.62-1.77.
 */
public class GenRomeroAnimations {
    static final String GRIP = "-0.5 -1 0", GRIP_ROT = "-100 0 0";
    /** Right hand while the gun is turned to the side: forearm lower, clear of the stock. */
    static final String GRIP_VIEW = "-0.5 -1.6 0", GRIP_VIEW_ROT = "-142 -8 0";
    /** Left hand: under the forestock with the barrel closed / open. */
    static final String LEFT = "0 -0.6 -11", LEFT_ROT = "-62.4998 17.4999 90.0001";
    static final String LEFT_OPEN = "0 -2.8 -10.8", LEFT_OPEN_ROT = "-72 17.5 80";
    /** Left hand away from the gun / behind the open barrel / fingers at the chamber. */
    static final String HAND = "8 -5 0", HAND_ROT = "-135 20 0", BEHIND = "2.4 4.6 -1.6", CHAMBER = "1.8 3.6 -3.9", CHAMBER_ROT = "-138 38 0";
    static final String VIEW = "4 -26 -14", VIEW_POS = "-1.5 2.2 -4";

    static final JsonObject ANIMS = new JsonObject();

    static String t(double d) { return new java.math.BigDecimal(d).setScale(4, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(); }

    static JsonArray vec(String[] p, int from) {
        JsonArray v = new JsonArray();
        for (int j = from; j < from + 3; j++) v.add(new java.math.BigDecimal(p[j]));
        return v;
    }
    /** keys: bone, channel, then either one constant "x y z" or keyframes "time x y z [easing]" */
    static void anim(String name, double length, boolean loop, List<String[]> keys) {
        JsonObject a = new JsonObject(), bones = new JsonObject();
        if (loop) a.addProperty("loop", true); else a.addProperty("animation_length", length);
        for (String[] k : keys) {
            if (!bones.has(k[0])) bones.add(k[0], new JsonObject());
            JsonObject ch = new JsonObject();
            if (k.length == 3) ch.add("vector", vec(k[2].split(" "), 0));
            else for (int i = 2; i < k.length; i++) {
                String[] p = k[i].split(" ");
                JsonObject key = new JsonObject();
                key.add("vector", vec(p, 1));
                if (i > 2) key.addProperty("easing", p.length > 4 ? p[4] : "easeInOutSine");
                ch.add(p[0].contains(".") ? p[0] : p[0] + ".0", key);
            }
            bones.getAsJsonObject(k[0]).add(k[1], ch);
        }
        a.add("bones", bones);
        ANIMS.add(name, a);
    }
    static String[] k(String... s) { return s; }

    /** in / out: start of the turn to the side, start of the turn back (0.3 s each); out 0 = hand does not move */
    static void right(List<String[]> l, double in, double out) {
        if (out == 0) { l.add(k("right_arm", "rotation", GRIP_ROT)); l.add(k("right_arm", "position", GRIP)); return; }
        l.add(k("right_arm", "rotation", "0.0 " + GRIP_ROT, t(in) + " " + GRIP_ROT, t(in + 0.25) + " " + GRIP_VIEW_ROT, t(out) + " " + GRIP_VIEW_ROT, t(out + 0.25) + " " + GRIP_ROT));
        l.add(k("right_arm", "position", "0.0 " + GRIP, t(in) + " " + GRIP, t(in + 0.25) + " " + GRIP_VIEW, t(out) + " " + GRIP_VIEW, t(out + 0.25) + " " + GRIP));
    }

    public static void main(String[] a) throws Exception {
        anim("idle", 0, true, List.of(k("right_arm", "rotation", GRIP_ROT), k("right_arm", "position", GRIP),
            k("left_arm", "rotation", LEFT_ROT), k("left_arm", "position", LEFT)));

        // single shot: recoil only, same kick as the Alamo
        List<String[]> fire = new ArrayList<>(List.of(
            k("root", "rotation", "0.0 0 0 0", "0.08 -12 1.2 4 easeOutSine", "0.26 2 -0.6 -1.5", "0.42 -1 0.2 0.5", "0.6 0 0 0"),
            k("root", "position", "0.0 0 0 0", "0.08 0 -0.6 6 easeOutSine", "0.26 0 0.15 -0.6", "0.42 0 0 0.2", "0.6 0 0 0"),
            k("left_arm", "rotation", LEFT_ROT), k("left_arm", "position", LEFT)));
        right(fire, 0, 0);
        anim("fire", 0.65, false, fire);

        List<String[]> reload = new ArrayList<>(List.of(
            k("root", "rotation", "0.0 0 0 0", "0.16 -3 0 0", "0.4 9 -8 -4", "0.6 " + VIEW, "0.72 1 -26 -15", "0.92 " + VIEW, "1.16 " + VIEW, "1.28 6 -24 -13", "1.42 " + VIEW, "1.62 5 -10 -5", "1.77 -6 -2 1 easeInSine", "2.02 1 0 0", "2.25 0 0 0"),
            k("root", "position", "0.0 0 0 0", "0.16 0 0.3 0", "0.4 0 -0.6 0", "0.6 " + VIEW_POS, "0.72 -1.5 2.2 -3.6", "0.92 " + VIEW_POS, "1.16 " + VIEW_POS, "1.28 -1.5 2.1 -4.4", "1.42 " + VIEW_POS, "1.62 0 0.2 0.3", "1.77 0 0.6 0", "2.02 0 -0.1 0", "2.25 0 0 0"),
            k("break_action", "rotation", "0.0 0 0 0", "0.2 0 0 0", "0.38 31 0 0 easeInSine", "0.48 28 0 0", "1.62 28 0 0", "1.77 0 0 0 easeInSine"),
            k("left_arm", "position", "0.0 " + LEFT, "0.2 " + LEFT, "0.38 " + LEFT_OPEN + " easeInSine", "0.42 " + LEFT_OPEN, "0.51 4.5 0 -6", "0.6 " + CHAMBER, "0.63 " + CHAMBER, "0.72 " + BEHIND + " easeInSine", "0.9 " + HAND, "0.96 " + HAND, "1.14 " + BEHIND, "1.28 " + CHAMBER + " easeInSine", "1.34 " + CHAMBER, "1.46 4.5 0 -7", "1.58 " + LEFT_OPEN, "1.62 " + LEFT_OPEN, "1.77 " + LEFT + " easeInSine"),
            k("left_arm", "rotation", "0.0 " + LEFT_ROT, "0.2 " + LEFT_ROT, "0.38 " + LEFT_OPEN_ROT + " easeInSine", "0.42 " + LEFT_OPEN_ROT, "0.6 " + CHAMBER_ROT, "0.72 " + CHAMBER_ROT, "0.9 " + HAND_ROT, "0.96 " + HAND_ROT, "1.14 " + CHAMBER_ROT, "1.34 " + CHAMBER_ROT, "1.58 " + LEFT_OPEN_ROT, "1.62 " + LEFT_OPEN_ROT, "1.77 " + LEFT_ROT + " easeInSine")));
        right(reload, 0.22, 1.42);
        anim("reload", 2.3, false, reload);

        // raised from the hip with the barrel open, snapped shut on the way (like the Alamo)
        List<String[]> equip = new ArrayList<>(List.of(
            k("root", "rotation", "0.0 -40 -12 14", "0.4 6 -8 -4 easeOutSine", "0.55 -5 -2 1", "0.8 0 0 0"),
            k("root", "position", "0.0 -1 -13 6", "0.4 0 -0.6 0.4 easeOutSine", "0.55 0 0.6 0", "0.8 0 0 0"),
            k("break_action", "rotation", "0.0 28 0 0", "0.38 28 0 0", "0.52 0 0 0 easeInSine"),
            k("left_arm", "position", "0.0 " + LEFT_OPEN, "0.38 " + LEFT_OPEN, "0.52 " + LEFT + " easeInSine"),
            k("left_arm", "rotation", "0.0 " + LEFT_OPEN_ROT, "0.38 " + LEFT_OPEN_ROT, "0.52 " + LEFT_ROT + " easeInSine")));
        right(equip, 0, 0);
        anim("equip", 0.85, false, equip);

        JsonObject root = new JsonObject();
        root.addProperty("format_version", "1.8.0");
        root.add("animations", ANIMS);
        Files.writeString(Path.of(a[0]), new GsonBuilder().setPrettyPrinting().create().toJson(root) + "\n");
    }
}
