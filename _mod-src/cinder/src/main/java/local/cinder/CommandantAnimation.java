package local.cinder;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Plays the animations baked by tools/bake.py (assets/cinder/commandant/animations.bin). Client only.
 * Standing and walking are mixed by speed; on top of that he aims, blows the horn or fires the flare.
 */
final class CommandantAnimation {
    /** Offset x y z and rotation x y z w of every part and frame; parts that never move have one frame. */
    private record Clip(float fps, int frames, float[][] parts) {
        float seconds() {
            return (frames - 1) / fps;
        }
    }

    private record Data(String[] names, String[] parents, Map<String, Clip> clips) {}

    private static final int VALUES = 7;
    private static final Data DATA = load();
    private static final Clip IDLE = DATA.clips.get("idle"), WALK = DATA.clips.get("walk"), AIM = DATA.clips.get("aim"), RECOIL = DATA.clips.get("recoil"),
            FLARE = DATA.clips.get("flare"), HORN = DATA.clips.get("horn");
    /** Ticks an action takes to get from and back to whatever he does with his body otherwise. */
    private static final float BLEND_TICKS = 5;

    /** In the aiming pose the barrel points this much too high for a level shot. */
    private static final float LEVEL = 0.21f;

    private final ModelPart[] parts = new ModelPart[DATA.names.length];
    private final float[][] pose = new float[DATA.names.length][VALUES], other = new float[DATA.names.length][VALUES];
    private final int head, body, rightArm, rightLeg, leftLeg;

    CommandantAnimation(ModelPart root) {
        Map<String, ModelPart> byName = new HashMap<>();
        byName.put("", root);
        for (int i = 0; i < parts.length; i++) {
            parts[i] = byName.get(DATA.parents[i]).getChild(DATA.names[i]);
            byName.put(DATA.names[i], parts[i]);
        }
        head = index("head");
        body = index("body");
        rightArm = index("right_arm");
        rightLeg = index("right_leg");
        leftLeg = index("left_leg");
    }

    private static int index(String name) {
        for (int i = 0; i < DATA.names.length; i++) if (DATA.names[i].equals(name)) return i;
        throw new IllegalStateException("No part " + name);
    }

    private static Data load() {
        try (InputStream raw = CommandantAnimation.class.getResourceAsStream("/assets/cinder/commandant/animations.bin")) {
            if (raw == null) throw new IllegalStateException("Commandant animations are missing");
            DataInputStream in = new DataInputStream(new BufferedInputStream(raw));
            int count = in.readShort();
            String[] names = new String[count], parents = new String[count];
            for (int i = 0; i < count; i++) {
                names[i] = in.readUTF();
                parents[i] = in.readUTF();
            }
            Map<String, Clip> clips = new LinkedHashMap<>();
            for (int c = in.readByte(); c > 0; c--) {
                String name = in.readUTF();
                float fps = in.readFloat();
                int frames = in.readShort();
                float[][] values = new float[count][];
                for (int i = 0; i < count; i++) {
                    values[i] = new float[(in.readBoolean() ? frames : 1) * VALUES];
                    for (int v = 0; v < values[i].length; v++) values[i][v] = in.readShort() / (v % VALUES < 3 ? 512f : 32767f);
                }
                clips.put(name, new Clip(fps, frames, values));
            }
            return new Data(names, parents, clips);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ---------------------------------------------------------------- mixing

    private static void sample(Clip clip, float seconds, float[][] out) {
        float frame = Mth.clamp(seconds * clip.fps, 0, clip.frames - 1);
        int first = Math.min((int) frame, Math.max(0, clip.frames - 2));
        for (int i = 0; i < out.length; i++) {
            float[] values = clip.parts[i];
            System.arraycopy(values, values.length > VALUES ? first * VALUES : 0, out[i], 0, VALUES);
            if (values.length > VALUES) mix(out[i], values, (first + 1) * VALUES, frame - first);
        }
    }

    /** Moves a part of the way to another pose; the rotation takes the short way round. */
    private static void mix(float[] to, float[] from, int at, float amount) {
        if (amount <= 0) return;
        for (int v = 0; v < 3; v++) to[v] += (from[at + v] - to[v]) * amount;
        float dot = 0, length = 0;
        for (int v = 3; v < VALUES; v++) dot += to[v] * from[at + v];
        float sign = dot < 0 ? -1 : 1;
        for (int v = 3; v < VALUES; v++) {
            to[v] += (from[at + v] * sign - to[v]) * amount;
            length += to[v] * to[v];
        }
        length = Mth.sqrt(length);
        for (int v = 3; v < VALUES; v++) to[v] /= length;
    }

    private void blend(Clip clip, float seconds, float amount, float legs) {
        if (amount <= 0) return;
        sample(clip, seconds, other);
        for (int i = 0; i < pose.length; i++) mix(pose[i], other[i], 0, i == rightLeg || i == leftLeg ? amount * legs : amount);
    }

    private static Quaternionf rotation(float[] part) {
        return new Quaternionf(part[3], part[4], part[5], part[6]);
    }

    private static void set(float[] part, Quaternionf rotation) {
        part[3] = rotation.x;
        part[4] = rotation.y;
        part[5] = rotation.z;
        part[6] = rotation.w;
    }

    void apply(CommandantEntity entity, float partial, float seconds, float limbSwing, float walking, float headYaw, float headPitch) {
        sample(IDLE, seconds % IDLE.seconds(), pose);
        blend(WALK, Mth.positiveModulo(limbSwing * 0.6662f / Mth.TWO_PI, 1) * WALK.seconds(), walking, 1);

        float aim = Mth.lerp(partial, entity.aimO, entity.aim);
        blend(AIM, aim * AIM.seconds(), Math.min(1, aim * 4), 1 - walking);
        blend(RECOIL, 0, aim * entity.recoil(partial), 1 - walking);

        float action = 0;
        Clip clip = entity.action() == CommandantEntity.ACTION_HORN ? HORN : entity.action() == CommandantEntity.ACTION_FLARE ? FLARE : null;
        if (clip != null) {
            float ticks = entity.actionTicks(partial);
            action = Mth.clamp(Math.min(ticks, clip.seconds() * 20 - ticks) / BLEND_TICKS, 0, 1);
            blend(clip, ticks / 20, action, 1);
        }

        // head and gun follow the look, only the horn has to stay at the mouth
        float free = 1 - action;
        Quaternionf turn = rotation(pose[body]);
        set(pose[head], new Quaternionf().rotationYXZ(headYaw * free, headPitch * free, 0).mul(rotation(pose[head])));
        Quaternionf look = new Quaternionf(turn).conjugate().mul(new Quaternionf().rotationYXZ(headYaw * aim * free, (headPitch + LEVEL) * free * aim, 0)).mul(turn);
        set(pose[rightArm], look.mul(rotation(pose[rightArm])));

        Vector3f angles = new Vector3f();
        Matrix3f matrix = new Matrix3f();
        for (int i = 0; i < parts.length; i++) {
            float[] values = pose[i];
            matrix.rotation(rotation(values)).getEulerAnglesZYX(angles);
            parts[i].setPos(values[0], values[1], values[2]);
            parts[i].setRotation(angles.x, angles.y, angles.z);
        }
    }
}
