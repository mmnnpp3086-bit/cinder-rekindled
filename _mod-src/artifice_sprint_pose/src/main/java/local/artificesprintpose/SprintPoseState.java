package local.artificesprintpose;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.slf4j.Logger;

/** Tracks the smoothed sprint-pose progress per hand and applies it to the first-person pose stack. */
public final class SprintPoseState {
    private static final Logger LOGGER = LogUtils.getLogger();

    // index 0 = main hand, 1 = off hand
    private static final float[] prev = new float[2];
    private static final float[] cur = new float[2];

    private static final Class<?> GUN_CLASS;
    private static final MethodHandle IS_SCOPING;
    private static final MethodHandle IS_CHARGING_BAYONET;
    private static final MethodHandle IS_RELOADING;

    static {
        Class<?> gun = null;
        MethodHandle scoping = null, bayonet = null, reloading = null;
        try {
            gun = Class.forName("io.redspace.irons_artifice.item.GunItem");
            MethodHandles.Lookup l = MethodHandles.publicLookup();
            scoping = l.findStatic(gun, "isScoping", MethodType.methodType(boolean.class, LivingEntity.class));
            bayonet = l.findStatic(gun, "isChargingBayonet", MethodType.methodType(boolean.class, Entity.class));
            reloading = l.findStatic(gun, "isReloading", MethodType.methodType(boolean.class, ItemStack.class));
        } catch (Throwable t) {
            LOGGER.error("[artifice_sprint_pose] Could not hook into Iron's Arms and Artifice GunItem", t);
        }
        GUN_CLASS = gun;
        IS_SCOPING = scoping;
        IS_CHARGING_BAYONET = bayonet;
        IS_RELOADING = reloading;
    }

    private SprintPoseState() {}

    public static boolean isGun(ItemStack stack) {
        return GUN_CLASS != null && !stack.isEmpty() && GUN_CLASS.isInstance(stack.getItem());
    }

    /** True while the local player is in a world with no screen open and a gun in the main hand. */
    public static boolean isPlayingWithGun() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.screen == null && isGun(mc.player.getMainHandItem());
    }

    private static boolean call(MethodHandle h, Object arg) {
        if (h == null) return false;
        try {
            return (boolean) h.invoke(arg);
        } catch (Throwable t) {
            return false;
        }
    }

    /** Scope, or any other sight that aims by holding right click with the gun (e.g. Ember Sight in cinder_arms). */
    static boolean isAiming(LivingEntity entity) {
        return call(IS_SCOPING, entity) || entity.isUsingItem() && isGun(entity.getUseItem()) && !call(IS_CHARGING_BAYONET, entity);
    }

    private static boolean wantsPose(LocalPlayer player, ItemStack stack) {
        if (!isGun(stack)) return false;
        boolean sprint = SprintPoseConfig.ENABLED.get() && player.isSprinting();
        if (!sprint && !WeaponLower.isLowered()) return false;
        if (isAiming(player) || call(IS_CHARGING_BAYONET, player)) return false;
        if (!SprintPoseConfig.WHILE_RELOADING.get() && call(IS_RELOADING, stack)) return false;
        return true;
    }

    /**
     * True while the local player must not fire: sprinting, gun manually lowered (attachment key),
     * or the gun is still mostly in the lowered pose.
     */
    public static boolean shouldBlockFire() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return false;
        if (WeaponLower.isLowered()) return true;
        boolean sprintBlock = SprintPoseConfig.BLOCK_FIRE_WHILE_SPRINTING.get();
        if (sprintBlock && player.isSprinting()) return true;
        return (sprintBlock || WeaponLower.enabled()) && cur[0] > 0.35f;
    }

    /** Same rules as {@link #shouldBlockFire()}, for the off-hand gun (Q's Arms Addon dual wielding). */
    public static boolean shouldBlockOffhandFire() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return false;
        if (WeaponLower.isLowered()) return true;
        boolean sprintBlock = SprintPoseConfig.BLOCK_FIRE_WHILE_SPRINTING.get();
        if (sprintBlock && player.isSprinting()) return true;
        return (sprintBlock || WeaponLower.enabled()) && cur[1] > 0.35f;
    }

    /** True while the player is reloading a gun in either hand and sprinting should be prevented. */
    public static boolean shouldBlockSprint(LocalPlayer player) {
        if (JumpPenalty.isSprintLocked(player)) return true;
        if (!SprintPoseConfig.BLOCK_SPRINT_WHILE_RELOADING.get()) return false;
        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        return (isGun(main) && call(IS_RELOADING, main)) || (isGun(off) && call(IS_RELOADING, off));
    }

    static void onClientTick(ClientTickEvent.Post event) {
        InventoryLower.tick();
        WeaponLower.tick();
        WeaponLower.sync();
        LocalPlayer player = Minecraft.getInstance().player;
        float speed = SprintPoseConfig.TRANSITION_SPEED.get().floatValue();
        for (int i = 0; i < 2; i++) {
            prev[i] = cur[i];
            boolean target = player != null
                    && wantsPose(player, player.getItemInHand(i == 0 ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND));
            cur[i] = target ? Math.min(1f, cur[i] + speed) : Math.max(0f, cur[i] - speed);
        }
        ThirdPersonSprintPose.tick();
    }

    /** Called right after the pose stack is pushed in ItemInHandRenderer#renderArmWithItem. */
    public static void apply(Player player, InteractionHand hand, ItemStack stack, float partialTick, PoseStack poseStack) {
        if (!isGun(stack)) return;
        int idx = hand == InteractionHand.MAIN_HAND ? 0 : 1;
        float p = Mth.lerp(partialTick, prev[idx], cur[idx]);
        if (p <= 0.0001f) return;
        float e = p * p * (3f - 2f * p); // smoothstep

        HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        float side = arm == HumanoidArm.RIGHT ? 1f : -1f;
        SprintPoseConfig.Pose pose = SprintPoseConfig.poseFor(stack);

        // pivot around the vanilla hand position so the weapon rotates in place
        float px = side * 0.56f, py = -0.52f, pz = -0.72f;
        poseStack.translate(px, py, pz);
        poseStack.translate(-side * pose.inward() * e, -pose.lower() * e, pose.back() * e);
        poseStack.mulPose(Axis.YP.rotationDegrees(side * pose.yaw() * e));
        poseStack.mulPose(Axis.XP.rotationDegrees(-pose.pitch() * e));
        poseStack.mulPose(Axis.ZP.rotationDegrees(side * pose.roll() * e));
        poseStack.translate(-px, -py, -pz);
    }
}
