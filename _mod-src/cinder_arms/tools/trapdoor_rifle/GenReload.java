import com.google.gson.*;
import java.nio.file.*;

/**
 * Writes the breech reload of the Trapdoor Rifle into its animation file (idle/fire/equip stay the musket's).
 * Usage: java -cp gson.jar GenReload.java src/main/resources/assets/cinder_arms/animations/item/trapdoor_rifle.animation.json
 *
 * right_arm.position is the finger tip in model units (x negative = right side of the gun, z negative = muzzle),
 * right_arm.rotation turns the forearm, which points away from the finger tips.
 * Keyframe: time x y z [easing]
 */
public class GenReload {
    static final double LENGTH = 3.0; // = 60 ticks reload time of the musket
    static final String[][] KEYS = {
        // turn the breech towards the player, small knocks when something is hit
        {"root", "rotation",
            "0.0 0 0 0", "0.45 -14 -10 14", "0.66 -14 -10 14", "0.8 -10.5 -10 15", "0.95 -14 -10 14",
            "1.5 -14 -10 14", "1.6 -12 -10 14", "1.72 -14 -10 14", "1.92 -14 -10 14", "2.02 -18 -10 13", "2.15 -14 -10 14",
            "2.28 -14 -10 14", "2.42 -10 -9 16", "2.8 1.5 0 0", "3.0 0 0 0"},
        {"root", "position",
            "0.0 0 0 0", "0.45 1 0 -0.5", "0.66 1 0 -0.5", "0.8 1 -0.3 -0.1", "0.95 1 0 -0.5",
            "1.5 1 0 -0.5", "1.6 1 0 -1", "1.72 1 0 -0.5", "1.92 1 0 -0.5", "2.02 1 -0.8 -0.5", "2.15 1 0 -0.5",
            "2.28 1 0 -0.5", "2.42 1 -0.2 0.2", "2.8 0 -0.25 0.75", "3.0 0 0 0"},
        // trapdoor: thumb latch, flips open against its stop, thrown shut
        {"latch", "rotation", "0.0 0 0 0", "0.55 0 0 0", "0.63 -35 0 0", "0.8 0 0 0"},
        {"trapdoor", "rotation",
            "0.0 0 0 0", "0.62 0 0 0", "0.8 108 0 0 easeInSine", "0.88 98 0 0", "0.96 102 0 0",
            "1.82 102 0 0", "1.98 0 0 0 easeInSine"},
        {"hammer", "rotation", "0.0 0 0 0", "2.25 0 0 0", "2.4 -46 0 0", "2.47 -40 0 0"},
        {"right_arm", "position",
            "0.0 -0.5 -1 0", "0.18 -3.5 -0.5 1", "0.45 -3.2 2.4 -3", "0.62 -3 2.8 -3.2", "0.8 -3.4 6.8 -6.6", "0.95 -5 4 -2",
            "1.2 -7 -11 8 easeInOutSine", "1.42 -3 5.4 -2 easeOutSine", "1.6 -1.9 4 -4.4", "1.7 -3 6 -3.6",
            "1.82 -2.4 8 -9", "1.98 -2.2 4.4 -5 easeInSine", "2.06 -2.2 4.4 -5",
            "2.25 -2.4 6.6 0.6", "2.4 -1.6 5 3.2", "2.47 -1.8 5.5 3.2", "2.75 -0.5 -1 0", "3.0 -0.5 -1 0"},
        {"right_arm", "rotation",
            "0.0 -100 0 0", "0.18 -100 -8 0", "0.45 -108 -30 0", "0.8 -112 -42 0", "0.95 -108 -30 0",
            "1.2 -100 -10 0", "1.42 -118 -48 0", "1.7 -118 -50 0", "1.82 -108 -36 0", "2.06 -115 -50 0",
            "2.25 -112 -25 0", "2.47 -108 -18 0", "2.75 -100 0 0"},
        {"left_arm", "rotation", "0.0 -62.4998 17.4999 90.0001"},
        {"left_arm", "position", "0.0 0 0 -16"},
    };

    public static void main(String[] a) throws Exception {
        Path f = Path.of(a[0]);
        JsonObject root = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
        JsonObject anims = root.getAsJsonObject("animations"), reload = new JsonObject(), bones = new JsonObject();
        reload.addProperty("animation_length", LENGTH);
        for (String[] k : KEYS) {
            if (!bones.has(k[0])) bones.add(k[0], new JsonObject());
            JsonObject ch = new JsonObject();
            for (int i = 2; i < k.length; i++) {
                String[] p = k[i].split(" ");
                JsonObject key = new JsonObject(); JsonArray v = new JsonArray();
                for (int j = 1; j < 4; j++) v.add(new java.math.BigDecimal(p[j]));
                key.add("vector", v);
                if (i > 2) key.addProperty("easing", p.length > 4 ? p[4] : "easeInOutSine");
                ch.add(p[0], key);
            }
            bones.getAsJsonObject(k[0]).add(k[1], ch);
        }
        reload.add("bones", bones);
        anims.add("reload", reload);
        anims.remove("reload2"); // unused musket leftover
        Files.writeString(f, new GsonBuilder().setPrettyPrinting().create().toJson(root) + "\n");
    }
}
