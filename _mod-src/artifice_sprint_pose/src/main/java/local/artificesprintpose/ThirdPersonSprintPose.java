package local.artificesprintpose;

import io.redspace.irons_artifice.gun.ArmPoseKind;
import io.redspace.irons_artifice.item.GunItem;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Third-person sprint pose: lowers the gun arm(s) of every player model while that player sprints
 * or has manually lowered the gun. Uses the synced sprint flag and the state shared by LoweredSync.
 */
public final class ThirdPersonSprintPose {
    /** entityId -> {prev, cur} */
    private static final Int2ObjectOpenHashMap<float[]> PROGRESS = new Int2ObjectOpenHashMap<>();

    /** Depth counter; > 0 while PlayerRenderer renders a first-person hand. */
    private static int firstPersonHandDepth = 0;

    private ThirdPersonSprintPose() {}

    public static void beginFirstPersonHand() { firstPersonHandDepth++; }

    public static void endFirstPersonHand() { if (firstPersonHandDepth > 0) firstPersonHandDepth--; }

    private static boolean gunWantsPose(Player player, ItemStack stack) {
        if (!(stack.getItem() instanceof GunItem)) return false;
        return SprintPoseConfig.WHILE_RELOADING.get() || !GunItem.isReloading(stack);
    }

    private static boolean wantsPose(Player player) {
        // manual lowering (attachment key): own state directly, other players via LoweredSync
        boolean lowered = player == Minecraft.getInstance().player
                ? WeaponLower.isLowered()
                : LoweredSync.isOtherLowered(player.getId());
        if (!(player.isSprinting() || lowered) || player.isSpectator() || player.isSwimming() || player.isFallFlying()) return false;
        if (SprintPoseState.isAiming(player) || GunItem.isChargingBayonet(player)) return false;
        return gunWantsPose(player, player.getMainHandItem()) || gunWantsPose(player, player.getOffhandItem());
    }

    static void tick() {
        // safety net: if another mod cancelled renderHand after our HEAD hook, the RETURN hook never ran
        firstPersonHandDepth = 0;
        var level = Minecraft.getInstance().level;
        if (level == null || !SprintPoseConfig.TP_ENABLED.get()) {
            PROGRESS.clear();
            return;
        }
        float speed = SprintPoseConfig.TRANSITION_SPEED.get().floatValue();
        IntOpenHashSet seen = new IntOpenHashSet();
        for (Player player : level.players()) {
            int id = player.getId();
            seen.add(id);
            boolean target = wantsPose(player);
            float[] p = PROGRESS.get(id);
            if (p == null) {
                if (!target) continue;
                p = new float[2];
                PROGRESS.put(id, p);
            }
            p[0] = p[1];
            p[1] = target ? Math.min(1f, p[1] + speed) : Math.max(0f, p[1] - speed);
            if (p[0] <= 0f && p[1] <= 0f) PROGRESS.remove(id);
        }
        PROGRESS.keySet().removeIf(id -> !seen.contains(id));
    }

    /** Applies the lowering to an already posed humanoid model. Safe to call for any entity. */
    public static void apply(HumanoidModel<?> model, LivingEntity entity) {
        if (firstPersonHandDepth > 0 || !(entity instanceof Player player)) return;
        if (!SprintPoseConfig.TP_ENABLED.get()) return;
        float[] prog = PROGRESS.get(player.getId());
        if (prog == null) return;
        float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        float p = Mth.lerp(partial, prog[0], prog[1]);
        if (p <= 0.0001f) return;
        float e = p * p * (3f - 2f * p); // smoothstep

        HumanoidArm mainArm = player.getMainArm();
        boolean lowerRight = false, lowerLeft = false;
        float pitchRight = 0f, pitchLeft = 0f;

        ItemStack[] stacks = {player.getMainHandItem(), player.getOffhandItem()};
        HumanoidArm[] arms = {mainArm, mainArm.getOpposite()};
        for (int i = 0; i < 2; i++) {
            ItemStack stack = stacks[i];
            if (!(stack.getItem() instanceof GunItem gun)) continue;
            if (!SprintPoseConfig.WHILE_RELOADING.get() && GunItem.isReloading(stack)) continue;
            boolean rifle = gun.getGun().armPoseKind() == ArmPoseKind.RIFLE;
            float pitch = (float) Math.toRadians(rifle
                    ? SprintPoseConfig.TP_RIFLE_PITCH.get()
                    : SprintPoseConfig.TP_PISTOL_PITCH.get());
            boolean right = arms[i] == HumanoidArm.RIGHT;
            if (rifle || right) { lowerRight = true; pitchRight = Math.max(pitchRight, pitch); }
            if (rifle || !right) { lowerLeft = true; pitchLeft = Math.max(pitchLeft, pitch); }
        }

        float yaw = (float) Math.toRadians(SprintPoseConfig.TP_INWARD_YAW.get()) * e;
        if (lowerRight) lower(model.rightArm, pitchRight * e, -yaw);
        if (lowerLeft) lower(model.leftArm, pitchLeft * e, yaw);
    }

    private static void lower(ModelPart arm, float pitch, float yaw) {
        // positive xRot swings the arm back down towards the body; never past hanging straight down
        arm.xRot = Math.min(arm.xRot + pitch, Math.max(arm.xRot, 0f));
        arm.yRot += yaw;
    }
}
