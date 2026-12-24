package local.cinderarms.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.redspace.irons_artifice.client.gun.GunGeoModel;
import io.redspace.irons_artifice.client.gun.GunInHandRenderer;
import io.redspace.irons_artifice.gun.ArmPoseKind;
import io.redspace.irons_artifice.item.FireDelayState;
import io.redspace.irons_artifice.item.GunItem;
import local.cinderarms.CinderArms;
import local.cinderarms.EmberSight;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.state.BoneSnapshot;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.renderer.GeoItemRenderer;

/**
 * Zielen durchs Ember Sight. Eine Bewegung für alle Waffen: aus Modell und Display-Transform wird berechnet, wo das Visier in
 * Ruhe sitzt, und die Waffe so verschoben und gedreht, dass das Glas gerade vor dem Auge steht. Sie kommt dabei etwas näher, die Kamera zoomt
 * nur leicht. Neue Waffen brauchen dafür nur den Bone attachment_optic. Dazu kommen gedämpftes Bobbing und ein federnder Nachlauf beim Schwenken.
 */
public final class ReflexAim {
    private static final float SECONDS_IN = 0.30F, SECONDS_OUT = 0.26F;
    /** Abstand Auge-Glas in Blöcken; in Ruhe sind es etwa 1,1. */
    private static final float EYE_RIFLE = 0.72F, EYE_PISTOL = 0.82F;
    /** Sichtfeld beim Zielen, 0,9 entspricht etwa 1,1-facher Vergrößerung. */
    private static final float ZOOM = 0.9F;
    /** Anteil der Rückstoß-Animation, der beim Zielen bleibt. */
    private static final float KICK = 0.5F;
    /** So viele Modell-Pixel tiefer spannt die linke Hand den Hahn einer Pistole, sonst schlägt sie vor dem Auge durchs Bild. */
    private static final float PISTOL_HAND_DROP = 14.0F;
    /** So viel vom Bobbing und vom Vanilla-Nachlauf bleibt beim Zielen übrig. */
    private static final float BOB = 0.18F, VANILLA_SWAY = 0.35F;
    /** Vanilla bremst beim Benutzen eines Items auf 20 %, hiermit bleiben 60 %. */
    private static final float MOVE_COMPENSATION = 3.0F;
    /** Nachlauf: Grad pro (Grad/s), Obergrenze in Grad, Federfrequenz und Dämpfung (unter 1 = schwingt leicht nach). */
    private static final float LAG = 0.013F, LAG_MAX = 2.4F, SPRING = 13.0F, DAMPING = 0.5F;

    private static float progress;
    private static long lastFrame;
    private static boolean fresh = true;
    private static float lastYaw, lastPitch, yawVelocity, pitchVelocity;
    private static float swayYaw, swayYawSpeed, swayPitch, swayPitchSpeed;

    private ReflexAim() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(ReflexAim::onFrame);
        NeoForge.EVENT_BUS.addListener(ReflexAim::onMove);
        NeoForge.EVENT_BUS.addListener(ReflexAim::onFov);
    }

    /** Weich an beiden Enden (Smootherstep); bleibt beim Umkehren mitten in der Bewegung stetig. */
    private static float eased() {
        float p = progress;
        return p * p * p * (p * (p * 6.0F - 15.0F) + 10.0F);
    }

    public static float bobScale() {
        return Mth.lerp(eased(), 1.0F, BOB);
    }

    public static boolean hidesCrosshair() {
        return progress > 0.5F && Minecraft.getInstance().options.getCameraType().isFirstPerson();
    }

    private static void onFrame(RenderFrameEvent.Pre event) {
        long now = System.nanoTime();
        float dt = Math.min((now - lastFrame) / 1.0E9F, 0.1F);
        lastFrame = now;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) {
            progress = 0.0F;
            fresh = true;
            return;
        }
        if (mc.isPaused()) return;
        boolean aiming = EmberSight.isAiming(player) && !GunItem.isReloading(player.getMainHandItem()) && !breaksOpen(player);
        if (!EmberSight.canAim(player.getMainHandItem())) progress = 0.0F;
        progress = Mth.clamp(progress + (aiming ? dt / SECONDS_IN : -dt / SECONDS_OUT), 0.0F, 1.0F);

        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        float yaw = player.getViewYRot(partial), pitch = player.getViewXRot(partial);
        if (fresh || dt <= 0.0F) {
            fresh = false;
        } else {
            float smooth = 1.0F - (float) Math.exp(-dt * 25.0F);
            yawVelocity += (Mth.wrapDegrees(yaw - lastYaw) / dt - yawVelocity) * smooth;
            pitchVelocity += ((pitch - lastPitch) / dt - pitchVelocity) * smooth;
            // kleine Schritte, damit die Feder auch bei wenig FPS stabil bleibt
            int steps = Math.max(1, Mth.ceil(dt / 0.008F));
            for (int i = 0; i < steps; i++) step(dt / steps);
        }
        lastYaw = yaw;
        lastPitch = pitch;
    }

    /** Alamo: klappt nach jedem Schuss auf und lädt nach, dabei füllte der Lader sonst das ganze Bild; solange aus dem Anschlag. */
    private static boolean breaksOpen(LocalPlayer player) {
        ItemStack gun = player.getMainHandItem();
        if (!gun.is(CinderArms.ALAMO.get()) || !FireDelayState.isActive(player, gun)) return false;
        FireDelayState delay = FireDelayState.get(player);
        float cycle = (float) delay.progress() / delay.duration();
        return cycle > 0.15F && cycle < 0.83F;
    }

    private static void step(float dt) {
        float yawTarget = Mth.clamp(yawVelocity * LAG, -LAG_MAX, LAG_MAX);
        float pitchTarget = Mth.clamp(pitchVelocity * LAG, -LAG_MAX, LAG_MAX);
        swayYawSpeed += ((yawTarget - swayYaw) * SPRING * SPRING - 2.0F * DAMPING * SPRING * swayYawSpeed) * dt;
        swayYaw += swayYawSpeed * dt;
        swayPitchSpeed += ((pitchTarget - swayPitch) * SPRING * SPRING - 2.0F * DAMPING * SPRING * swayPitchSpeed) * dt;
        swayPitch += swayPitchSpeed * dt;
    }

    private static void onFov(ViewportEvent.ComputeFov event) {
        if (progress > 0.0F && event.usedConfiguredFov() && Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
            event.setFOV(event.getFOV() * Mth.lerp(eased(), 1.0F, ZOOM));
        }
    }

    private static void onMove(MovementInputUpdateEvent event) {
        if (event.getEntity() instanceof LocalPlayer player && EmberSight.isAiming(player)) {
            player.setSprinting(false);
            if (!player.isPassenger()) {
                event.getInput().leftImpulse *= MOVE_COMPENSATION;
                event.getInput().forwardImpulse *= MOVE_COMPENSATION;
            }
        }
    }

    public static void apply(AbstractClientPlayer player, ItemStack stack, float partial, PoseStack poseStack) {
        float e = eased();
        if (e <= 1.0E-4F || !(stack.getItem() instanceof GunItem gun) || !(player instanceof LocalPlayer local)) return;
        boolean left = player.getMainArm() == HumanoidArm.LEFT;
        Matrix4f rest = restPose(local, stack, gun, left);
        if (rest == null) return;

        // Vanilla dreht die Hand beim Schwenken schon um 10 % nach, davon beim Zielen das meiste zurücknehmen
        float undo = (1.0F - VANILLA_SWAY) * e * 0.1F;
        poseStack.mulPose(Axis.YP.rotationDegrees(-undo * (local.getViewYRot(partial) - Mth.lerp(partial, local.yBobO, local.yBob))));
        poseStack.mulPose(Axis.XP.rotationDegrees(-undo * (local.getViewXRot(partial) - Mth.lerp(partial, local.xBobO, local.xBob))));

        Vector3f from = rest.transformPosition(new Vector3f(0.0F, EmberSightRenderer.CENTER_Y, EmberSightRenderer.GLASS_Z));
        float eye = gun.getGun().armPoseKind() == ArmPoseKind.PISTOL ? EYE_PISTOL : EYE_RIFLE;
        float arc = Mth.sin(progress * Mth.PI);
        float side = left ? -1.0F : 1.0F;
        poseStack.translate(Mth.lerp(e, from.x, 0.0F), Mth.lerp(e, from.y, 0.0F) - 0.035F * arc, Mth.lerp(e, from.z, -eye) + 0.02F * arc);

        // Nachlauf um das Glas: der Punkt zeigt weiter entlang der Visierachse und wandert dadurch im Glas mit
        float time = (float) (System.nanoTime() / 1.0E9 % 3600.0);
        poseStack.mulPose(Axis.YP.rotationDegrees(e * (swayYaw + 0.10F * Mth.sin(time * 0.9F))));
        poseStack.mulPose(Axis.XP.rotationDegrees(e * (swayPitch + 0.12F * Mth.sin(time * 1.4F))));
        poseStack.mulPose(Axis.ZP.rotationDegrees(e * swayYaw * 0.8F - side * 5.0F * arc));

        // Drehung, die das Visier gerade stellt (bei schräg montierten Aufsätzen kippt dadurch die Waffe)
        Matrix3f basis = new Matrix3f(rest);
        if (left) basis.scale(-1.0F, 1.0F, 1.0F);
        Quaternionf upright = basis.getNormalizedRotation(new Quaternionf()).conjugate();
        poseStack.mulPose(new Quaternionf().slerp(upright, e));
        poseStack.translate(-from.x, -from.y, -from.z);
    }

    /** Dämpft beim Zielen die Bewegung der ganzen Waffe beim Schießen und Repetieren; Verschluss, Hahn usw. laufen normal. */
    public static void steady(GunGeoModel model, AnimationState<GunItem> state) {
        float e = eased();
        if (e <= 1.0E-4F || !GunInHandRenderer.isFirstPersonPerspective(state.getData(DataTickets.ITEM_RENDER_PERSPECTIVE))
                || !EmberSight.canAim(state.getData(DataTickets.ITEMSTACK))) return;
        float keep = Mth.lerp(e, 1.0F, KICK);
        for (String name : new String[] {"root", "gun"}) {
            model.getBone(name).ifPresent(bone -> {
                BoneSnapshot rest = bone.getInitialSnapshot();
                bone.updateRotation(Mth.lerp(keep, rest.getRotX(), bone.getRotX()), Mth.lerp(keep, rest.getRotY(), bone.getRotY()), Mth.lerp(keep, rest.getRotZ(), bone.getRotZ()));
                bone.updatePosition(Mth.lerp(keep, rest.getOffsetX(), bone.getPosX()), Mth.lerp(keep, rest.getOffsetY(), bone.getPosY()), Mth.lerp(keep, rest.getOffsetZ(), bone.getPosZ()));
                bone.resetStateChanges();
            });
        }
        if (((GunItem) state.getData(DataTickets.ITEMSTACK).getItem()).getGun().armPoseKind() == ArmPoseKind.PISTOL) {
            model.getBone("left_arm").ifPresent(arm -> {
                arm.setPosY(arm.getPosY() - PISTOL_HAND_DROP * e);
                arm.resetStateChanges();
            });
        }
    }

    /** Lage des Visiers in der Ansicht, wenn die Waffe ohne Animation in der Hand liegt. */
    private static Matrix4f restPose(LocalPlayer player, ItemStack stack, GunItem gun, boolean left) {
        if (!(GeoRenderProvider.of(gun).getGeoItemRenderer() instanceof GeoItemRenderer<?> renderer)) return null;
        GeoBone optic = opticBone(renderer, gun);
        if (optic == null) return null;
        PoseStack pose = new PoseStack();
        pose.translate(left ? -0.56F : 0.56F, -0.52F, -0.72F);
        Minecraft.getInstance().getItemRenderer().getModel(stack, player.level(), player, 0).getTransforms()
                .getTransform(left ? ItemDisplayContext.FIRST_PERSON_LEFT_HAND : ItemDisplayContext.FIRST_PERSON_RIGHT_HAND)
                .apply(left, pose);
        pose.translate(0.0F, 0.01F, 0.0F);
        Matrix4f matrix = pose.last().pose();
        if (left) matrix.scale(-1.0F, 1.0F, 1.0F);
        if (!applyRest(matrix, optic)) return null;
        return matrix.translate(optic.getPivotX() / 16.0F, optic.getPivotY() / 16.0F, optic.getPivotZ() / 16.0F).mul(EmberSightRenderer.mountPose(stack));
    }

    @SuppressWarnings("unchecked")
    private static GeoBone opticBone(GeoItemRenderer<?> renderer, GunItem gun) {
        GeoItemRenderer<GunItem> typed = (GeoItemRenderer<GunItem>) renderer;
        BakedGeoModel model = typed.getGeoModel().getBakedModel(typed.getGeoModel().getModelResource(gun, typed));
        return model.getBone(EmberSight.BONE).orElse(null);
    }

    private static boolean applyRest(Matrix4f matrix, GeoBone bone) {
        if (bone.getParent() != null && !applyRest(matrix, bone.getParent())) return false;
        BoneSnapshot rest = bone.getInitialSnapshot();
        if (rest == null) return false; // Modell noch nie gezeichnet
        float x = bone.getPivotX() / 16.0F, y = bone.getPivotY() / 16.0F, z = bone.getPivotZ() / 16.0F;
        matrix.translate(x, y, z).rotateZ(rest.getRotZ()).rotateY(rest.getRotY()).rotateX(rest.getRotX()).translate(-x, -y, -z);
        return true;
    }
}
