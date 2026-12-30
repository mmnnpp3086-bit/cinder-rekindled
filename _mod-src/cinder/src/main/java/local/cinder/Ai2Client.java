package local.cinder;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import strm.emfcompat.core.PoseManager;
import strm.emfcompat.core.PoseSnapshot;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Use animation of the {@link Ai2Item}, first and third person, and its sounds. One time line: up to
 * {@link #USE} it follows the item use, the rest (syringe back, lid shut, box thrown away) runs on its own
 * for every player who was seen finishing the use.
 *
 * <p>First person: everything is worked out for a right-handed player (the box starts in the right hand, the left hand
 * holds it, the right hand injects) and mirrored for the other side.
 */
public final class Ai2Client {
    private static final int USE = 44, END = 74;
    // time line
    private static final float HANDOVER = 9, OPEN = 10, OPENED = 16, GRAB = 21, LIFTED = 26, AIMED = 32, STUCK = 34, EMPTY = 41,
            OUT = USE + 3, STOWED = USE + 9, SHUT = USE + 14, THROW = USE + 20;
    private static final float LID_OPEN = 112;
    /** size of the box in first person, model units to blocks */
    private static final float SCALE = .62F, PX = SCALE / 16;
    /** the whole first person scene is laid out large and then shrunk towards a point in the middle of it */
    private static final float SCENE = .65F, SCENE_X = 0, SCENE_Y = -.30F, SCENE_Z = -.75F;
    /** undoes the shrinking for the arms, they are as large as the vanilla ones */
    private static final float ARM = 1 / SCENE;
    /** they are wide next to the box, so the hands hold everything at their edge instead of the middle */
    private static final float ASIDE = .11F;

    private static ModelResourceLocation part(String name) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "item/ai2/" + name));
    }

    /** base, lid */
    private static final ModelResourceLocation[] ORANGE = {part("orange_base"), part("orange_lid")}, BLUE = {part("blue_base"), part("blue_lid")};
    private static final ModelResourceLocation SYRINGE = part("syringe"), PLUNGER = part("plunger");

    private Ai2Client() {}

    static void init(IEventBus modBus) {
        modBus.addListener((ModelEvent.RegisterAdditional e) -> {
            for (ModelResourceLocation id : new ModelResourceLocation[]{ORANGE[0], ORANGE[1], BLUE[0], BLUE[1], SYRINGE, PLUNGER}) e.register(id);
        });
        modBus.addListener((EntityRenderersEvent.AddLayers e) -> {
            for (PlayerSkin.Model skin : e.getSkins()) {
                if (e.getSkin(skin) instanceof PlayerRenderer renderer) renderer.addLayer(new Layer(renderer));
            }
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick());
    }

    // ---------------------------------------------------------------- who is where on the time line

    private static final class Run {
        boolean blue, tail;
        /** time line units per tick */
        float speed;
        InteractionHand hand;
        /** place on the time line, and the last whole unit the sounds were played for */
        float time;
        int heard = -1;
        int slot;
    }

    private static final Map<Integer, Run> RUNS = new HashMap<>();

    private static boolean using(Player player) {
        return player.isUsingItem() && player.getUseItem().getItem() instanceof Ai2Item;
    }

    /** time line units per tick while he uses it, more with a {@link MedPouchItem} */
    private static float speed(Player player) {
        return (float) USE / player.getUseItem().getUseDuration(player);
    }

    private static float used(Player player, float partial) {
        return Mth.clamp((player.getTicksUsingItem() + partial) * speed(player), 0, USE);
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            RUNS.clear();
            return;
        }
        if (mc.isPaused()) return;
        RUNS.keySet().removeIf(id -> !(mc.level.getEntity(id) instanceof Player player) || !player.isAlive());
        for (AbstractClientPlayer player : mc.level.players()) {
            Run run = RUNS.get(player.getId());
            if (using(player)) {
                if (run == null || run.tail) RUNS.put(player.getId(), run = new Run());
                run.blue = player.getUseItem().is(CinderRegistry.AI2_BLUE.get());
                run.hand = player.getUsedItemHand();
                run.slot = player.getInventory().selected;
                run.speed = speed(player);
                run.time = used(player, 0);
            } else if (run != null) {
                // the two sides are a few ticks apart at most, anything earlier is a cancelled use
                if (!run.tail && run.time < USE - 4 * run.speed) {
                    RUNS.remove(player.getId());
                    continue;
                }
                run.tail = true;
                run.time = Math.max(run.time + run.speed, USE);
                boolean putAway = player == mc.player && (run.slot != player.getInventory().selected || player.isUsingItem());
                if (run.time >= END || putAway) {
                    RUNS.remove(player.getId());
                    // whatever is in the hand now comes up from below
                    if (player == mc.player) mc.gameRenderer.itemInHandRenderer.itemUsed(run.hand);
                    continue;
                }
            } else {
                continue;
            }
            for (int t = run.heard + 1; t <= run.time; t++) sound(player, t);
            run.heard = (int) run.time;
        }
    }

    private static void sound(Player player, int time) {
        int sound = switch (time) {
            case (int) OPEN -> 0;
            case (int) GRAB -> 1;
            case (int) STUCK -> 2;
            case (int) SHUT -> 3;
            case (int) THROW -> 4;
            case (int) THROW + 9 -> 5;
            default -> -1;
        };
        if (sound >= 0) {
            player.level().playLocalSound(player.getX(), player.getEyeY() - .3, player.getZ(), CinderRegistry.AI2_SOUNDS.get(sound).get(),
                    SoundSource.PLAYERS, sound == 5 ? .5F : .8F, .96F + player.getRandom().nextFloat() * .08F, false);
        }
    }

    /** Where the player is on the time line, or -1. */
    private static float time(Player player, float partial) {
        if (using(player)) return used(player, partial);
        Run run = RUNS.get(player.getId());
        if (run == null) return -1;
        // the use has just finished and the next tick is still to come, or it was cancelled
        if (!run.tail) return run.time < USE - 4 * run.speed ? -1 : USE;
        return Math.min(run.time + partial * run.speed, END);
    }

    /** Both hands are busy with it. */
    static boolean busy(Player player) {
        return time(player, 0) >= 0;
    }

    private static boolean blue(Player player) {
        return using(player) ? player.getUseItem().is(CinderRegistry.AI2_BLUE.get()) : RUNS.get(player.getId()).blue;
    }

    /** the arm that holds the box at first and injects */
    private static HumanoidArm arm(Player player) {
        InteractionHand hand = using(player) ? player.getUsedItemHand() : RUNS.get(player.getId()).hand;
        return hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
    }

    // ---------------------------------------------------------------- key frames

    private static float ease(float x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    private static float ramp(float t, float from, float to) {
        return ease((t - from) / (to - from));
    }

    /** keys: {time, values...}, eased between them; writes the values at t */
    private static float[] keys(float t, float[]... keys) {
        int i = 0;
        while (i < keys.length - 2 && t > keys[i + 1][0]) i++;
        float[] a = keys[i], b = keys[i + 1], out = new float[a.length - 1];
        float f = ramp(t, a[0], b[0]);
        for (int k = 0; k < out.length; k++) out[k] = Mth.lerp(f, a[k + 1], b[k + 1]);
        return out;
    }

    private static float[] key(float... values) {
        return values;
    }

    private static Vector3f vec(float[] v) {
        return new Vector3f(v[0], v[1], v[2]);
    }

    private static float lid(float t) {
        // opens softly, falls shut
        float shut = Mth.clamp((t - STOWED) / (SHUT - STOWED), 0, 1);
        return LID_OPEN * ramp(t, OPEN, OPENED) * (1 - shut * shut);
    }

    // ---------------------------------------------------------------- first person

    /** Called before the hands are drawn; true if this animation was drawn instead of both. */
    public static boolean renderInsteadOfHands(PoseStack pose, MultiBufferSource.BufferSource buffers, LocalPlayer player, int light, float partial) {
        float t = time(player, partial);
        if (t < 0) return false;
        int side = arm(player) == HumanoidArm.RIGHT ? 1 : -1;

        // box: position and rotation of its centre
        float[] b = keys(t,
                key(0, .77F, -.392F, -.704F, 20, -15, 0), key(HANDOVER, .02F, -.17F, -.72F, 42, 0, 0), key(LIFTED - 1, .02F, -.17F, -.72F, 42, 0, 0),
                key(AIMED, -.30F, .055F, -.90F, 30, 20, 8), key(OUT, -.30F, .055F, -.90F, 30, 20, 8),
                key(STOWED - 1, .02F, -.17F, -.72F, 42, 0, 0), key(SHUT, .02F, -.18F, -.72F, 40, 0, 0), key(THROW - 2, .20F, -.24F, -.62F, 30, -30, -14),
                key(THROW, .06F, -.14F, -.70F, 24, 0, 6));
        Vector3f box = vec(b);
        Quaternionf boxRot = new Quaternionf().rotationXYZ(b[3] * Mth.DEG_TO_RAD, b[4] * Mth.DEG_TO_RAD, b[5] * Mth.DEG_TO_RAD);

        // the hand under the box, and its elbow
        Vector3f left = new Vector3f(-.6F, -2.2F, 1.2F).mul(PX).add(0, -ASIDE, 0).rotate(boxRot).add(box).add(0, -.03F, 0);
        Vector3f away = new Vector3f(-.50F, -.95F, -.55F);
        left.lerp(away, 1 - ramp(t, 1, HANDOVER));
        float gone = t - THROW;
        if (gone > 0) {   // the box flies off to the left
            box.add(-.24F * gone, .055F * gone - .011F * gone * gone, -.10F * gone);
            boxRot.rotateLocalZ(gone * .28F).rotateLocalY(gone * .22F);
            left.add(new Vector3f(-.34F, .10F, -.06F).mul(ramp(gone, 0, 3))).lerp(away, ramp(gone, 2, 9));
        }
        Vector3f leftElbow = vec(keys(t, key(0, -.55F, -1.0F, -.15F), key(LIFTED - 1, -.55F, -1.0F, -.15F), key(AIMED, -.54F, -.60F, -.40F),
                key(OUT, -.54F, -.60F, -.40F), key(STOWED, -.55F, -1.0F, -.15F)));
        Matrix3f leftArm = armRotation(left, leftElbow);

        // syringe: in the box, then along the needle into the inner side of the forearm
        Vector3f slot = new Vector3f(-3.65F * side, -.35F, -1.6F).mul(PX).rotate(boxRot).add(box);
        Vector3f inner = leftArm.getColumn(0, new Vector3f());
        Vector3f skin = leftArm.getColumn(1, new Vector3f()).mul(-.21F).add(left).add(new Vector3f(inner).mul(ARM / 8));
        Vector3f aim = new Vector3f(inner).negate().add(0, -.45F, -.25F).normalize();
        float depth = ramp(t, AIMED, STUCK) * (1 - ramp(t, USE, OUT));
        Vector3f stuck = new Vector3f(skin).sub(new Vector3f(aim).mul(5.1F * PX + .10F - depth * (.10F + 1.7F * PX)));
        float held = ramp(t, GRAB, LIFTED) * (1 - ramp(t, OUT + 2, STOWED));
        float moved = ramp(t, GRAB + 2, AIMED) * (1 - ramp(t, OUT, STOWED - 2));
        Vector3f syringe = new Vector3f(slot).add(.02F * held * (1 - moved), .10F * held * (1 - moved), .04F * held * (1 - moved)).lerp(stuck, moved);
        syringe.add(.05F * Mth.sin(moved * Mth.PI), .06F * Mth.sin(moved * Mth.PI), .06F * Mth.sin(moved * Mth.PI));
        Quaternionf syringeRot = new Quaternionf(boxRot).slerp(new Quaternionf().rotationTo(new Vector3f(0, 0, 1), aim), moved);
        float press = ramp(t, STUCK + 1, EMPTY);

        // the working hand: beside the box, at the lid, at the syringe, back at the lid, away
        float angle = lid(t) * Mth.DEG_TO_RAD;
        Vector3f edge = new Vector3f(0, .9F, 11).rotateX(-angle).add(4.6F, .2F, -5.5F).mul(PX).rotate(boxRot).add(box).add(ASIDE, -.05F, .03F);
        Vector3f right = new Vector3f(4.6F, -1.8F, 2).mul(PX).add(0, -ASIDE, 0).rotate(boxRot).add(box);
        right.lerp(edge, ramp(t, HANDOVER - 3, OPEN));
        // the thumb stays on the plunger
        Vector3f grip = new Vector3f(0, 0, (-3.6F + 1.2F * press) * PX).rotate(syringeRot).mul(moved).add(syringe)
                .add(Mth.lerp(moved, .12F, .07F) - .07F * Mth.sin(moved * Mth.PI) + .075F * depth, Mth.lerp(moved, -.13F, -.08F) + .05F * Mth.sin(moved * Mth.PI) - .05F * depth, .02F * (1 - moved));
        right.lerp(grip, ramp(t, OPENED - 2, GRAB));
        right.lerp(edge, ramp(t, STOWED - 1, STOWED + 2));
        right.lerp(new Vector3f(.60F, -.95F, -.55F), ramp(t, SHUT, SHUT + 6));
        Vector3f rightElbow = vec(keys(t, key(0, .75F, -.95F, -.15F), key(LIFTED, .75F, -.95F, -.15F), key(AIMED, .78F, -.50F, .02F),
                key(OUT, .78F, -.50F, .02F), key(STOWED, .75F, -.95F, -.15F)));

        Minecraft mc = Minecraft.getInstance();
        pose.pushPose();
        pose.translate(SCENE_X, SCENE_Y, SCENE_Z);
        pose.scale(SCENE, SCENE, SCENE);
        pose.translate(-SCENE_X, -SCENE_Y, -SCENE_Z);
        if (!player.isInvisible()) {
            arm(mc, pose, buffers, light, player, right, armRotation(right, rightElbow), side, 1);
            arm(mc, pose, buffers, light, player, left, leftArm, side, -1);
        }
        pose.pushPose();
        place(pose, box, boxRot, side);
        pose.scale(SCALE, SCALE, SCALE);
        box(pose, buffers, light, blue(player), lid(t));
        pose.popPose();
        pose.pushPose();
        place(pose, syringe, syringeRot, side);
        pose.scale(SCALE, SCALE, SCALE);
        if (t > OPEN && t < SHUT) syringe(pose, buffers, light, press);
        pose.popPose();
        pose.popPose();
        buffers.endBatch();
        return true;
    }

    private static void place(PoseStack pose, Vector3f at, Quaternionf rotation, int side) {
        pose.translate(at.x * side, at.y, at.z);
        pose.mulPose(new Quaternionf(rotation.x, rotation.y * side, rotation.z * side, rotation.w));
    }

    /** Rotation of an arm model whose hand is at the given place: model -y runs to the elbow, one flat side (+z) faces up. */
    private static Matrix3f armRotation(Vector3f hand, Vector3f elbow) {
        Vector3f y = new Vector3f(hand).sub(elbow).normalize();
        Vector3f z = new Vector3f(0, 1, .25F);
        z.sub(new Vector3f(y).mul(z.dot(y))).normalize();
        return new Matrix3f(new Vector3f(y).cross(z), y, z);
    }

    private static void arm(Minecraft mc, PoseStack pose, MultiBufferSource buffers, int light, LocalPlayer player, Vector3f hand,
                            Matrix3f rotation, int side, int which) {
        PlayerRenderer renderer = (PlayerRenderer) mc.getEntityRenderDispatcher().getRenderer(player);
        pose.pushPose();
        place(pose, hand, rotation.getNormalizedRotation(new Quaternionf()), side);
        boolean right = side * which > 0;
        pose.scale(ARM, ARM, ARM);
        // the end of the hand in the arm model, see PlayerModel
        pose.translate((right ? 6 : -6) / 16F, -12 / 16F, 0);
        if (right) renderer.renderRightHand(pose, buffers, light, player);
        else renderer.renderLeftHand(pose, buffers, light, player);
        pose.popPose();
    }

    // ---------------------------------------------------------------- models, all centred on the origin like an item

    private static void model(PoseStack pose, MultiBufferSource buffers, int light, ModelResourceLocation id) {
        Minecraft mc = Minecraft.getInstance();
        mc.getItemRenderer().renderModelLists(mc.getModelManager().getModel(id), ItemStack.EMPTY, light, OverlayTexture.NO_OVERLAY, pose,
                buffers.getBuffer(Sheets.cutoutBlockSheet()));
    }

    private static void box(PoseStack pose, MultiBufferSource buffers, int light, boolean blue, float lid) {
        ModelResourceLocation[] parts = blue ? BLUE : ORANGE;
        pose.pushPose();
        pose.translate(-.5F, -.5F, -.5F);
        model(pose, buffers, light, parts[0]);
        // hinge: upper back edge of the base
        pose.rotateAround(Axis.XP.rotationDegrees(-lid), 0, 8.2F / 16, 2.5F / 16);
        model(pose, buffers, light, parts[1]);
        pose.popPose();
    }

    private static void syringe(PoseStack pose, MultiBufferSource buffers, int light, float press) {
        pose.pushPose();
        pose.translate(-.5F, -.5F, -.5F);
        model(pose, buffers, light, SYRINGE);
        pose.translate(0, 0, 1.4F / 16 * press);
        model(pose, buffers, light, PLUNGER);
        pose.popPose();
    }

    // ---------------------------------------------------------------- third person

    private static float partial() {
        return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
    }

    /** True while the animation draws the box itself, for the vanilla held item layer. */
    public static boolean hidesHeldItem(LivingEntity entity, HumanoidArm arm) {
        return entity instanceof AbstractClientPlayer player && time(player, partial()) >= 0 && arm(player) == arm;
    }

    /** After the vanilla arm pose. Not for the first person arms, those are set up with an age of 0. */
    public static void poseArms(LivingEntity entity, HumanoidModel<?> model, float age) {
        if (age == 0 || !(entity instanceof AbstractClientPlayer player)) return;
        float t = time(player, partial());
        if (t < 0) {
            if (POSED.remove(player.getUUID())) EmfCompat.clear(player);
            return;
        }
        boolean right = arm(player) == HumanoidArm.RIGHT;
        int side = right ? 1 : -1;
        ModelPart works = right ? model.rightArm : model.leftArm, holds = right ? model.leftArm : model.rightArm;
        float in = ramp(t, 0, HANDOVER);
        // degrees: pitch and inward yaw
        pose(works, in * (1 - ramp(t, SHUT, SHUT + 6)), side, keys(t, key(0, -50, 35), key(OPENED, -62, 38), key(GRAB, -48, 40), key(LIFTED, -66, 34),
                key(AIMED, -72, 58), key(STUCK, -58, 58), key(OUT, -66, 54), key(STOWED, -48, 40), key(SHUT, -56, 40)));
        pose(holds, in * (1 - ramp(t, THROW + 3, END)), -side, keys(t, key(0, -58, 26), key(LIFTED, -58, 26), key(AIMED, -52, 40), key(OUT, -52, 40),
                key(SHUT, -58, 26), key(THROW - 2, -40, 44), key(THROW + 2, -88, -30)));
        if (EMF_COMPAT) {
            POSED.add(player.getUUID());
            EmfCompat.save(player, model);
        }
    }

    private static final boolean EMF_COMPAT = ModList.get().isLoaded("emf_compat_core");
    private static final Set<UUID> POSED = new HashSet<>();

    /** Player animation packs (Fresh Animations with EMF) set the arms again after this; the EMF compat core then restores ours. */
    private static final class EmfCompat {
        private static final String SOURCE = "cinder_ai2";

        static {
            PoseManager.setSourcePriority(SOURCE, 400);
        }

        static void save(Player player, HumanoidModel<?> model) {
            PoseManager.savePoses(player.getUUID(), SOURCE, new PoseSnapshot(model.leftArm), new PoseSnapshot(model.rightArm));
        }

        static void clear(Player player) {
            PoseManager.clearPoses(player.getUUID(), SOURCE);
        }
    }

    private static void pose(ModelPart arm, float weight, int side, float[] degrees) {
        arm.xRot = Mth.lerp(weight, arm.xRot, degrees[0] * Mth.DEG_TO_RAD);
        arm.yRot = Mth.lerp(weight, arm.yRot, -side * degrees[1] * Mth.DEG_TO_RAD);
        arm.zRot = Mth.lerp(weight, arm.zRot, 0);
    }

    /** Box and syringe in the hands of a player in third person. */
    private static final class Layer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        private static final float SIZE = .45F;

        Layer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                           float partial, float age, float headYaw, float headPitch) {
            float t = time(player, partial);
            if (t < 0 || player.isInvisible()) return;
            HumanoidArm works = arm(player), holds = works.getOpposite();
            float gone = Math.max(0, t - THROW);
            pose.pushPose();
            hand(pose, t < HANDOVER - 2 ? works : holds);
            pose.translate(0, .02F, -.03F);
            // thrown forward: with the arm raised, -z leads away from the player and y up
            pose.translate(0, .08F * gone - .020F * gone * gone, -.24F * gone);
            // level the box: the arm points forward and down
            pose.mulPose(Axis.XP.rotationDegrees(30));
            pose.mulPose(Axis.XP.rotationDegrees(45 * gone));
            pose.scale(SIZE, SIZE, SIZE);
            Ai2Client.box(pose, buffers, light, blue(player), lid(t));
            if (t <= GRAB || t >= STOWED && t < SHUT) {
                pose.translate(-3.65F / 16, -.35F / 16, -1.6F / 16);
                syringe(pose, buffers, light, t > USE ? 1 : 0);
            }
            pose.popPose();
            if (t > GRAB && t < STOWED) {
                pose.pushPose();
                hand(pose, works);
                pose.scale(SIZE, SIZE, SIZE);
                // needle down, towards the other arm
                pose.mulPose(Axis.XP.rotationDegrees(90));
                syringe(pose, buffers, light, ramp(t, STUCK + 1, EMPTY));
                pose.popPose();
            }
        }

        /** The space of vanilla's ItemInHandLayer: origin in the hand, -z out of its end. */
        private void hand(PoseStack pose, HumanoidArm arm) {
            getParentModel().translateToHand(arm, pose);
            pose.mulPose(Axis.XP.rotationDegrees(-90));
            pose.mulPose(Axis.YP.rotationDegrees(180));
            pose.translate((arm == HumanoidArm.LEFT ? -1 : 1) / 16F, .125F, -.625F);
        }
    }
}
