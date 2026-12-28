package local.cinder;

import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Quaternionf;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;

/**
 * Draws and animates the Owl Princess from assets/cinder/owl_princess/model.json, written by tools/gen.py. Client only.
 * The Doppler shares one entity between all its NPCs and only copies their age, movement and look onto it, so the pose is
 * worked out from those alone and nothing is remembered between frames.
 */
public class OwlPrincessModel extends EntityModel<OwlPrincessEntity> implements ArmedModel {
    /** Quads: x y z u v for four corners, then the normal. Sprites are faces that hide inside the head until they are scaled up. */
    private record Bone(String name, int parent, float[] pivot, float[] rot, boolean sprite, float[][] quads) {}

    /** Keys: time x y z, eased with half a cosine or straight. */
    private record Track(int bone, int channel, boolean sine, float[] keys) {}

    private record Clip(float length, Track[] tracks) {}

    private record Data(Bone[] bones, Map<String, Clip> clips) {}

    private static final int ROTATION = 0, POSITION = 1, SCALE = 2;
    private static final Data DATA = load();
    private static final Clip IDLE = clip("idle"), WALK = clip("walk");
    /** What she does while standing, over and over. Every clip starts and ends in the same pose. */
    private static final Clip[] PROGRAM = {IDLE, clip("head_tilt"), IDLE, clip("wave"), IDLE, IDLE, clip("hand_sway"), IDLE, clip("head_tilt"), IDLE, IDLE};
    private static final float PROGRAM_LENGTH = (float) Arrays.stream(PROGRAM).mapToDouble(Clip::length).sum();

    private final float[][][] pose = new float[3][DATA.bones.length][3];
    private final Quaternionf[] rotations = new Quaternionf[DATA.bones.length];
    private final int head = index("head");

    public OwlPrincessModel() {
        Arrays.setAll(rotations, i -> new Quaternionf());
    }

    private static Data load() {
        try (InputStream in = OwlPrincessModel.class.getResourceAsStream("/assets/cinder/owl_princess/model.json")) {
            if (in == null) throw new IllegalStateException("Owl Princess model is missing");
            return new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), Data.class);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Clip clip(String name) {
        Clip clip = DATA.clips.get(name);
        if (clip == null) throw new IllegalStateException("No animation " + name);
        return clip;
    }

    private static int index(String name) {
        for (int i = 0; i < DATA.bones.length; i++) if (DATA.bones[i].name.equals(name)) return i;
        throw new IllegalStateException("No bone " + name);
    }

    // ---------------------------------------------------------------- pose

    /** Adds a part of a clip to the pose. Sprites are either shown or not, so they are never mixed. */
    private void add(Clip clip, float seconds, float amount, boolean sprites) {
        for (Track track : clip.tracks) {
            if (track.channel == SCALE ? !sprites : amount <= 0) continue;
            float[] keys = track.keys, out = pose[track.channel][track.bone];
            int at = 0;
            while (at + 8 < keys.length && keys[at + 4] <= seconds) at += 4;
            float part = Mth.clamp((seconds - keys[at]) / (keys[at + 4] - keys[at]), 0, 1);
            if (track.sine) part = 0.5f - 0.5f * Mth.cos(Mth.PI * part);
            for (int i = 0; i < 3; i++) {
                float value = Mth.lerp(part, keys[at + 1 + i], keys[at + 5 + i]);
                if (track.channel == SCALE) out[i] = value;
                else out[i] += value * amount;
            }
        }
    }

    @Override
    public void setupAnim(OwlPrincessEntity entity, float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch) {
        for (float[] v : pose[ROTATION]) Arrays.fill(v, 0);
        for (float[] v : pose[POSITION]) Arrays.fill(v, 0);
        for (float[] v : pose[SCALE]) Arrays.fill(v, 1);

        float walking = Mth.clamp(limbSwingAmount * 1.6f, 0, 1);
        float seconds = Mth.positiveModulo(age / 20, PROGRAM_LENGTH);
        int current = 0;
        while (current < PROGRAM.length - 1 && seconds >= PROGRAM[current].length) seconds -= PROGRAM[current++].length;
        boolean busy = walking > 0.4f;      // no gestures on the move, only the calm face
        add(PROGRAM[current], seconds, 1 - walking, !busy);
        if (busy) add(IDLE, Mth.positiveModulo(age / 20, IDLE.length), 0, true);
        add(WALK, Mth.positiveModulo(limbSwing * 0.6662f / Mth.TWO_PI, 1) * WALK.length, walking, false);

        for (int i = 0; i < rotations.length; i++) {
            float[] rest = DATA.bones[i].rot, turn = pose[ROTATION][i];
            rotations[i].rotationZYX((rest[2] + turn[2]) * Mth.DEG_TO_RAD, (rest[1] + turn[1]) * Mth.DEG_TO_RAD, (rest[0] + turn[0]) * Mth.DEG_TO_RAD);
        }
        rotations[head].premul(new Quaternionf().rotationYXZ(-headYaw * Mth.DEG_TO_RAD, -headPitch * Mth.DEG_TO_RAD, 0));
    }

    // ---------------------------------------------------------------- drawing

    /** From vanilla's model space (y down) into the one of the file (y up, sixteenths of a block, feet at 0). */
    private static void toFile(PoseStack stack) {
        stack.translate(0, 1.5f, 0);
        stack.mulPose(Axis.ZP.rotationDegrees(180));
    }

    private void transform(PoseStack stack, int bone) {
        float[] pivot = DATA.bones[bone].pivot, move = pose[POSITION][bone], scale = pose[SCALE][bone];
        stack.translate((pivot[0] + move[0]) / 16, (pivot[1] + move[1]) / 16, (pivot[2] + move[2]) / 16);
        stack.mulPose(rotations[bone]);
        if (scale[0] != 1) stack.scale(scale[0], scale[1], scale[2]);
        stack.translate(-pivot[0] / 16, -pivot[1] / 16, -pivot[2] / 16);
    }

    @Override
    public void renderToBuffer(PoseStack stack, VertexConsumer buffer, int light, int overlay, int color) {
        stack.pushPose();
        toFile(stack);
        draw(stack, buffer, light, overlay, color, -1);
        stack.popPose();
    }

    private void draw(PoseStack stack, VertexConsumer buffer, int light, int overlay, int color, int parent) {
        for (int i = 0; i < DATA.bones.length; i++) {
            Bone bone = DATA.bones[i];
            if (bone.parent != parent || bone.sprite && pose[SCALE][i][0] <= 1) continue;
            stack.pushPose();
            transform(stack, i);
            PoseStack.Pose last = stack.last();
            for (float[] q : bone.quads) {
                for (int c = 0; c < 20; c += 5) {
                    buffer.addVertex(last, q[c] / 16, q[c + 1] / 16, q[c + 2] / 16).setColor(color).setUv(q[c + 3], q[c + 4])
                            .setOverlay(overlay).setLight(light).setNormal(last, q[20], q[21], q[22]);
                }
            }
            draw(stack, buffer, light, overlay, color, i);
            stack.popPose();
        }
    }

    /** Vanilla's item layer expects the shoulder of an arm that hangs straight down, its fist ten pixels below. */
    @Override
    public void translateToHand(HumanoidArm side, PoseStack stack) {
        boolean right = side == HumanoidArm.RIGHT;
        int[] chain = new int[DATA.bones.length];
        int count = 0;
        for (int i = index(right ? "hand_r" : "hand_l"); i >= 0; i = DATA.bones[i].parent) chain[count++] = i;
        toFile(stack);
        while (count > 0) transform(stack, chain[--count]);
        stack.translate((right ? 5 : -5) / 16f, 22 / 16f, 0);
        stack.mulPose(Axis.ZP.rotationDegrees(180));
    }
}
