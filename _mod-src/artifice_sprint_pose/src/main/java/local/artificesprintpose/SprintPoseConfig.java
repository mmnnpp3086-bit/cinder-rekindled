package local.artificesprintpose;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class SprintPoseConfig {
    /**
     * Pose applied at full sprint.
     * lower   = blocks the weapon moves down
     * pitch   = degrees the muzzle tilts down
     * yaw     = degrees the muzzle turns toward the screen center
     * roll    = degrees the weapon cants inward
     * inward  = blocks the weapon moves toward the screen center
     * back    = blocks the weapon moves toward the camera
     */
    public record Pose(float lower, float pitch, float yaw, float roll, float inward, float back) {}

    private static final String FORMAT_HELP =
            "Format: \"<item id or 'default'> = lower, pitch, yaw, roll, inward, back\"\n"
          + "lower/inward/back in blocks, pitch/yaw/roll in degrees.\n"
          + "'default' applies to every gun without its own entry (e.g. guns from addons).";

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue ENABLED;
    public static final ModConfigSpec.DoubleValue TRANSITION_SPEED;
    public static final ModConfigSpec.BooleanValue WHILE_RELOADING;
    public static final ModConfigSpec.BooleanValue BLOCK_FIRE_WHILE_SPRINTING;
    public static final ModConfigSpec.BooleanValue BLOCK_SPRINT_WHILE_RELOADING;
    public static final ModConfigSpec.BooleanValue NO_BOBBING_IN_SCREENS;
    public static final ModConfigSpec.BooleanValue RELEASE_SPATIAL_GUI_LOCK_ON_CLOSE;
    public static final ModConfigSpec.BooleanValue BLOCK_JUST_ZOOM_WITH_GUNS;
    public static final ModConfigSpec.BooleanValue NO_GUN_SWING;
    public static final ModConfigSpec.BooleanValue GUN_KEY_PRIORITY;
    public static final ModConfigSpec.BooleanValue JUMP_PENALTY_ENABLED;
    public static final ModConfigSpec.DoubleValue JUMP_PENALTY_PER_JUMP;
    public static final ModConfigSpec.DoubleValue JUMP_PENALTY_MIN_MULTIPLIER;
    public static final ModConfigSpec.DoubleValue JUMP_PENALTY_RESET_SECONDS;
    public static final ModConfigSpec.DoubleValue SPEED_PENALTY_PER_JUMP;
    public static final ModConfigSpec.DoubleValue SPEED_PENALTY_MIN_MULTIPLIER;
    public static final ModConfigSpec.IntValue STOP_SPRINT_AFTER_JUMPS;
    public static final ModConfigSpec.BooleanValue TP_ENABLED;
    public static final ModConfigSpec.DoubleValue TP_PISTOL_PITCH;
    public static final ModConfigSpec.DoubleValue TP_RIFLE_PITCH;
    public static final ModConfigSpec.DoubleValue TP_INWARD_YAW;
    public static final ModConfigSpec.BooleanValue LOWER_KEY_ENABLED;
    public static final ModConfigSpec.IntValue LOWER_KEY_HOLD_TICKS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> WEAPONS;

    private static final Pose FALLBACK = new Pose(0.10f, 22f, 15f, 12f, 0.03f, 0.0f);
    private static volatile Map<ResourceLocation, Pose> poses = Map.of();
    private static volatile Pose defaultPose = FALLBACK;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("general");
        ENABLED = b.comment("Enable lowering/tilting guns while sprinting.")
                .define("enabled", true);
        TRANSITION_SPEED = b.comment("How fast the weapon moves into/out of the sprint pose (fraction per tick, 0.05 = slow, 1.0 = instant).")
                .defineInRange("transitionSpeed", 0.2, 0.01, 1.0);
        WHILE_RELOADING = b.comment("Also apply the sprint pose while reloading.")
                .define("whileReloading", false);
        BLOCK_FIRE_WHILE_SPRINTING = b.comment("Prevent firing guns while sprinting (and while the gun is still mostly lowered).")
                .define("blockFireWhileSprinting", true);
        BLOCK_SPRINT_WHILE_RELOADING = b.comment("Prevent sprinting while a gun is being reloaded.")
                .define("blockSprintWhileReloading", true);
        NO_BOBBING_IN_SCREENS = b.comment("Disable view bobbing while any GUI/inventory screen is open (e.g. when moving with InvMove).")
                .define("noBobbingInScreens", true);
        RELEASE_SPATIAL_GUI_LOCK_ON_CLOSE = b.comment("Spatial GUI: release the camera target lock as soon as the GUI is closed, instead of after the close animation.")
                .define("releaseSpatialGuiLockOnClose", true);
        BLOCK_JUST_ZOOM_WITH_GUNS = b.comment("Just Zoom: disable the zoom key while holding a gun.")
                .define("blockJustZoomWithGuns", true);
        NO_GUN_SWING = b.comment("Disable the vanilla hand swing (the gun being flung around) when right-clicking blocks/entities with a gun.")
                .define("noGunSwing", true);
        GUN_KEY_PRIORITY = b.comment("While holding a gun, a key shared with other mods' keybinds only triggers the gun keybinds (attachments, reload).",
                        "Vanilla keybinds are never suppressed.")
                .define("gunKeyPriority", true);
        b.pop();
        b.push("jumpPenalty");
        JUMP_PENALTY_ENABLED = b.comment("CS-style jump penalty: each jump in quick succession is lower than the last.")
                .define("enabled", true);
        JUMP_PENALTY_PER_JUMP = b.comment("How much jump power is lost per consecutive jump (0.1 = 10%).")
                .defineInRange("penaltyPerJump", 0.1, 0.0, 1.0);
        JUMP_PENALTY_MIN_MULTIPLIER = b.comment("Lowest jump power multiplier the penalty can reach (0.6 = 60% of a normal jump).")
                .defineInRange("minMultiplier", 0.6, 0.0, 1.0);
        JUMP_PENALTY_RESET_SECONDS = b.comment("Seconds without jumping until the penalty is fully reset.")
                .defineInRange("resetSeconds", 1.5, 0.05, 60.0);
        SPEED_PENALTY_PER_JUMP = b.comment("How much horizontal jump speed is lost per consecutive jump (0.1 = 10%). 0 disables the speed penalty.")
                .defineInRange("speedPenaltyPerJump", 0.1, 0.0, 1.0);
        SPEED_PENALTY_MIN_MULTIPLIER = b.comment("Lowest horizontal speed multiplier the speed penalty can reach (0.6 = 60%).")
                .defineInRange("minSpeedMultiplier", 0.6, 0.0, 1.0);
        STOP_SPRINT_AFTER_JUMPS = b.comment("Stop sprinting after this many consecutive jumps; sprinting stays blocked until the penalty resets. 0 disables.")
                .defineInRange("stopSprintAfterJumps", 3, 0, 100);
        b.pop();
        b.push("thirdPerson");
        TP_ENABLED = b.comment("Lower the gun arm(s) of every player model in third person while that player sprints (client side only).")
                .define("enabled", true);
        TP_PISTOL_PITCH = b.comment("Degrees the holding arm is lowered for one-handed (pistol pose) guns.")
                .defineInRange("pistolPitch", 50.0, 0.0, 120.0);
        TP_RIFLE_PITCH = b.comment("Degrees both arms are lowered for two-handed (rifle pose) guns.")
                .defineInRange("riflePitch", 40.0, 0.0, 120.0);
        TP_INWARD_YAW = b.comment("Degrees the lowered arm(s) turn toward the body center.")
                .defineInRange("inwardYaw", 15.0, -90.0, 90.0);
        b.pop();
        b.push("lowerKey");
        LOWER_KEY_ENABLED = b.comment("Iron's attachment key (default G): tap = lower/raise the gun (sprint pose, no firing while lowered),",
                        "hold = lower the gun and open the attachment screen (gun stays lowered until you fire).")
                .define("enabled", true);
        LOWER_KEY_HOLD_TICKS = b.comment("How long the key must be held to open the attachment screen (ticks, 20 = 1 second).")
                .defineInRange("holdTicks", 6, 1, 100);
        b.pop();
        b.push("general");
        WEAPONS = b.comment("Per-weapon sprint pose.", FORMAT_HELP)
                .defineListAllowEmpty("weapons", List.of(
                        "default = 0.10, 22, 15, 12, 0.03, 0.0",
                        "irons_artifice:flintlock = 0.14, 38, 8, 10, 0.0, 0.0",
                        "irons_artifice:six_shooter = 0.14, 38, 8, 10, 0.0, 0.0",
                        "irons_artifice:blackpowder_revolver = 0.14, 38, 8, 10, 0.0, 0.0",
                        "irons_artifice:musket = 0.10, 20, 25, 22, 0.08, 0.05",
                        "irons_artifice:arquebus = 0.10, 20, 25, 22, 0.08, 0.05",
                        "irons_artifice:clockwork_rifle = 0.10, 20, 25, 22, 0.08, 0.05",
                        "irons_artifice:blunderbuss = 0.12, 26, 20, 16, 0.05, 0.03"
                ), () -> "irons_artifice:example = 0.1, 20, 15, 10, 0, 0", SprintPoseConfig::isValidEntry);
        b.pop();
        SPEC = b.build();
    }

    private SprintPoseConfig() {}

    private static boolean isValidEntry(Object o) {
        return o instanceof String s && parse(s) != null;
    }

    private record Entry(String key, Pose pose) {}

    private static Entry parse(String line) {
        int eq = line.indexOf('=');
        if (eq < 0) return null;
        String key = line.substring(0, eq).trim();
        String[] parts = line.substring(eq + 1).split(",");
        if (key.isEmpty() || parts.length != 6) return null;
        float[] v = new float[6];
        try {
            for (int i = 0; i < 6; i++) v[i] = Float.parseFloat(parts[i].trim());
        } catch (NumberFormatException e) {
            return null;
        }
        if (!key.equals("default") && ResourceLocation.tryParse(key) == null) return null;
        return new Entry(key, new Pose(v[0], v[1], v[2], v[3], v[4], v[5]));
    }

    private static void rebuild() {
        Map<ResourceLocation, Pose> map = new HashMap<>();
        Pose def = FALLBACK;
        for (String line : WEAPONS.get()) {
            Entry e = parse(line);
            if (e == null) continue;
            if (e.key().equals("default")) def = e.pose();
            else map.put(ResourceLocation.parse(e.key()), e.pose());
        }
        poses = Map.copyOf(map);
        defaultPose = def;
    }

    static void onLoad(ModConfigEvent.Loading event) {
        if (event.getConfig().getSpec() == SPEC) rebuild();
    }

    static void onReload(ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() == SPEC) rebuild();
    }

    public static Pose poseFor(ItemStack stack) {
        Pose p = poses.get(BuiltInRegistries.ITEM.getKey(stack.getItem()));
        return p != null ? p : defaultPose;
    }
}
