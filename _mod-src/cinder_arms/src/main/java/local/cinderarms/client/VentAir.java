package local.cinderarms.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.redspace.irons_artifice.client.HeldItemRenderContext;
import io.redspace.irons_artifice.item.GunItem;
import local.cinderarms.CinderArms;
import local.cinderarms.Geraet06Item;
import local.cinderarms.GunSounds;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.util.RenderUtil;

/**
 * Gerät 06 beim Aufladen: die Lamellen oben und unten im Handschutz öffnen sich von vorne nach hinten, dünne Luftfäden ziehen in die
 * Schlitze und dahinter glimmt es immer heller. Beim Schuss schlagen alle auf und blasen den Druck nach außen, je voller, desto länger;
 * aus der Mündung kommt statt Feuer derselbe Luftstoß nach vorne (Iron's Mündungsfeuer schaltet ChargeShot für diese Waffe ab).
 * Alles hängt direkt an ChargeVisuals, für jeden Träger einzeln.
 * Maße in Modell-Einheiten um den Knochen "air", passend zu tools/geraet_06/GenGeraet06.java.
 */
public final class VentAir {
    private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath(CinderArms.MODID, "textures/effect/air.png");
    private static final String BONE = "air";
    private static final int VENTS = 4, STREAKS = 4, SEGMENTS = 8;
    /** Mitte der Schlitze entlang des Laufs und Höhe der Oberfläche über bzw. unter der Mitte. */
    private static final float[] SLOT_Z = {-2.82f, -0.72f, 1.38f, 3.48f};
    private static final float SURFACE = 1.25f;
    private static final float OPEN = 42 * Mth.DEG_TO_RAD, SLAM = 62 * Mth.DEG_TO_RAD;
    private static final int JETS = 4, PUFFS = 3;
    /** Mündung vom Knochen "air" aus, mit Schalldämpfer an dessen Ende (Iron's MUZZLE_OFFSET 0,6875 Blöcke). */
    private static final float MUZZLE_Z = -10.1f, SUPPRESSOR = 11;
    private static final int MUZZLE_JETS = 11, MUZZLE_PUFFS = 9;

    private VentAir() {}

    /** Eine Klappe nach der anderen, alle offen kurz vor voll. */
    private static float open(int vent, float charge) {
        float t = Mth.clamp((charge - 0.02f - vent * 0.2f) / 0.3f, 0, 1);
        return t * t * (3 - 2 * t);
    }

    public static void moveLouvres(AnimationState<GunItem> state, GeoModel<GunItem> model) {
        ItemStack stack = state.getData(DataTickets.ITEMSTACK);
        LivingEntity holder = HeldItemRenderContext.holder();
        ChargeVisuals.Charge charge = stack == null ? null : ChargeVisuals.get(holder, GeoItem.getId(stack));
        ChargeVisuals.Blast blast = stack == null ? null : ChargeVisuals.blast(holder, GeoItem.getId(stack));
        float level = charge == null ? 0 : charge.level(), slam = blast == null ? 0 : slam(blast);
        for (int i = 0; i < VENTS; i++) {
            float angle = OPEN * open(i, level);
            // im Sog zittern sie ein wenig
            if (angle > 0) angle *= 1 + 0.07f * level * Mth.sin(charge.elapsed() * 0.055f + i * 1.9f);
            angle = Math.max(angle, slam);
            rotate(model, "vent_top_" + (i + 1), -angle);
            rotate(model, "vent_bottom_" + (i + 1), angle);
        }
    }

    /** Schlägt sofort auf, bleibt kurz offen und fällt wieder zu. */
    private static float slam(ChargeVisuals.Blast blast) {
        float t = blast.progress(), shut = Mth.clamp((t - 0.45f) / 0.5f, 0, 1);
        return SLAM * (0.65f + 0.35f * blast.power) * Mth.clamp(t * blast.duration / 25, 0, 1) * (1 - shut * shut);
    }

    private static void rotate(GeoModel<GunItem> model, String name, float angle) {
        GeoBone bone = model.getBone(name).orElse(null);
        if (bone != null) bone.setRotX(angle);
    }

    /** Nach jedem Knochen der Waffe (mixin/VentAirMixin). */
    public static void render(ItemStack stack, GeoBone bone, PoseStack pose, MultiBufferSource buffers, int light) {
        if (!BONE.equals(bone.getName()) || stack == null || !Geraet06Item.isGeraet(stack)) return;
        LivingEntity holder = HeldItemRenderContext.holder();
        ChargeVisuals.Charge charge = ChargeVisuals.get(holder, GeoItem.getId(stack));
        ChargeVisuals.Blast blast = ChargeVisuals.blast(holder, GeoItem.getId(stack));
        float level = charge == null ? 0 : charge.level();
        if (level <= 0.01f && blast == null) return;
        pose.pushPose();
        RenderUtil.prepMatrixForBone(pose, bone);
        RenderUtil.translateToPivotPoint(pose, bone);
        pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
        Matrix4f matrix = pose.last().pose();
        if (level > 0.01f) {
            float seconds = charge.elapsed() / 1000f;
            glow(matrix, buffers.getBuffer(RenderType.entityTranslucentEmissive(WHITE)), level, seconds);
            streaks(matrix, buffers.getBuffer(RenderType.entityTranslucent(WHITE)), light, level, seconds);
        }
        if (blast != null) {
            blow(matrix, buffers.getBuffer(RenderType.entityTranslucent(WHITE)), light, blast);
            muzzle(matrix, buffers.getBuffer(RenderType.entityTranslucent(WHITE)), light, blast, GunSounds.hasSuppressor(stack));
        }
        pose.popPose();
    }

    private static void glow(Matrix4f matrix, VertexConsumer buffer, float level, float seconds) {
        float pulse = level >= 1 ? 0.9f + 0.1f * Mth.sin(seconds * 9) : 1;
        for (int i = 0; i < VENTS; i++) {
            float alpha = open(i, level) * (0.25f + 0.75f * level) * pulse;
            if (alpha < 0.02f) continue;
            for (int side = -1; side <= 1; side += 2) {
                float y = side * (SURFACE + 0.02f), z = SLOT_Z[i];
                float[][] corners = {{-0.8f, -0.7f}, {0.8f, -0.7f}, {0.8f, 0.7f}, {-0.8f, 0.7f}};
                for (float[] c : corners) vertex(buffer, matrix.transformPosition(new Vector3f(c[0], y, z + c[1])), 0.68f, 0.88f, 1, alpha, LightTexture.FULL_BRIGHT);
            }
        }
    }

    private static void streaks(Matrix4f matrix, VertexConsumer buffer, int light, float level, float seconds) {
        // wird schneller, bis die Ladung voll ist
        float full = Math.min(seconds, 3), travelled = 1.1f * seconds + 0.25f * full * full + 1.5f * (seconds - full);
        for (int i = 0; i < VENTS; i++) {
            float open = open(i, level);
            if (open <= 0.05f) continue;
            for (int side = -1; side <= 1; side += 2) {
                for (int k = 0; k < STREAKS; k++) {
                    int id = i * 7 + k * 3 + (side > 0 ? 0 : 2);
                    float run = travelled + random(id, 0), phase = run - Mth.floor(run);
                    int round = id * 31 + Mth.floor(run) * 17;
                    // außen quer und etwas nach vorne versetzt, dann im Bogen in den Schlitz
                    float x = (k - 1.5f) * 2.8f + (random(round, 1) - 0.5f) * 2.2f, up = 2.2f + 1.8f * random(round, 2), z = SLOT_Z[i] - 1.2f - 3.2f * random(round, 3);
                    streak(matrix, buffer, light, phase, 0.85f * open * (0.55f + 0.45f * level),
                            new Vector3f(x, side * (SURFACE + up), z),
                            new Vector3f(x * 0.25f, side * (SURFACE + up * 0.85f), SLOT_Z[i] - 0.4f),
                            new Vector3f(x * 0.1f, side * SURFACE, SLOT_Z[i] - 0.1f));
                }
            }
        }
    }

    /** Schuss: Strahlen schießen aus jedem Schlitz nach außen und vorne, dahinter quellen Dampfwolken auf und verblassen. */
    private static void blow(Matrix4f matrix, VertexConsumer buffer, int light, ChargeVisuals.Blast blast) {
        float t = blast.progress(), out = 1 - (1 - t) * (1 - t), strength = 0.45f + 0.55f * blast.power;
        int shot = (int) blast.start;
        for (int i = 0; i < VENTS; i++) {
            for (int side = -1; side <= 1; side += 2) {
                int id = shot + i * 7 + side * 3;
                for (int k = 0; k < JETS; k++) {
                    float x = (k - 1.5f) * 1.5f * strength + (random(id, k) - 0.5f) * 1.2f, up = (3.5f + 3 * random(id, k + 9)) * (0.6f + 0.7f * strength), z = SLOT_Z[i] - 1.5f - 2.5f * random(id, k + 17);
                    streak(matrix, buffer, light, Math.min(1, t * 1.9f), 0.85f * strength * Mth.clamp(1.6f - 2.2f * t, 0, 1),
                            new Vector3f(x * 0.1f, side * SURFACE, SLOT_Z[i]),
                            new Vector3f(x * 0.4f, side * (SURFACE + up * 0.6f), SLOT_Z[i] - 0.5f),
                            new Vector3f(x, side * (SURFACE + up), z));
                }
                for (int k = 0; k < PUFFS; k++) {
                    float reach = (1 + 4.2f * random(id, k + 30)) * strength * out;
                    puff(matrix, buffer, light, new Vector3f((random(id, k + 40) - 0.5f) * 5 * strength * out, side * (SURFACE + 0.3f + reach), SLOT_Z[i] - 1.6f * out * random(id, k + 50)),
                            (0.45f + 1.5f * out) * (0.6f + 0.5f * strength), 0.5f * strength * (1 - t) * (1 - t) * Mth.clamp(t * 8, 0, 1), random(id, k + 60) * Mth.TWO_PI);
                }
            }
        }
    }

/** Schuss: ein Fächer aus Luftfäden schießt aus der Mündung nach vorne, dazwischen rollen Wölkchen, die langsamer werden und verblassen. */
private static void muzzle(Matrix4f matrix, VertexConsumer buffer, int light, ChargeVisuals.Blast blast, boolean suppressed) {
    float t = blast.progress(), out = 1 - (1 - t) * (1 - t) * (1 - t), strength = (0.5f + 0.5f * blast.power) * (suppressed ? 0.5f : 1);
    float reach = 7 + 17 * strength, z = MUZZLE_Z - (suppressed ? SUPPRESSOR : 0);
    int id = (int) blast.start * 3 + 101, jets = suppressed ? MUZZLE_JETS / 2 : MUZZLE_JETS;
    for (int k = 0; k < jets; k++) {
        // rundherum verteilt, abwechselnd steil nach vorne und weiter außen
        float angle = (k + 0.7f * random(id, k)) * Mth.TWO_PI / jets, wide = reach * (k % 2 == 0 ? 0.24f : 0.56f) * (0.8f + 0.5f * random(id, k + 20));
        float far = reach * (k % 2 == 0 ? 1 : 0.72f) * (0.75f + 0.35f * random(id, k + 40)), x = Mth.cos(angle), y = Mth.sin(angle);
        streak(matrix, buffer, light, Math.min(1, t * 2.1f), 0.9f * strength * Mth.clamp(1.7f - 2.3f * t, 0, 1),
                new Vector3f(x * 0.3f, y * 0.3f, z),
                new Vector3f(x * wide * 0.25f, y * wide * 0.25f, z - far * 0.5f),
                new Vector3f(x * wide, y * wide, z - far));
    }
    int puffs = suppressed ? MUZZLE_PUFFS / 2 : MUZZLE_PUFFS;
    for (int k = 0; k < puffs; k++) {
        float along = (k + 0.5f) / puffs, angle = random(id, k + 60) * Mth.TWO_PI, side = reach * 0.3f * along * out * (0.4f + random(id, k + 80));
        puff(matrix, buffer, light, new Vector3f(Mth.cos(angle) * side, Mth.sin(angle) * side, z - 0.4f - reach * 0.8f * along * out),
                (0.6f + (1.2f + 1.8f * along) * out) * (0.55f + 0.6f * strength), 0.5f * strength * (1 - t) * (1 - t) * Mth.clamp(t * 8, 0, 1), random(id, k + 100) * Mth.TWO_PI);
    }
}

/** Kantiges Wölkchen, zur Kamera gedreht. */
    private static void puff(Matrix4f matrix, VertexConsumer buffer, int light, Vector3f at, float size, float alpha, float turn) {
        if (alpha < 0.01f) return;
        float scale = matrix.getScale(new Vector3f()).x * size;
        Vector3f center = matrix.transformPosition(at), view = new Vector3f(center).normalize();
        Vector3f a = view.cross(0, 1, 0, new Vector3f());
        if (a.lengthSquared() < 1e-6f) a.set(1, 0, 0);
        a.normalize().rotateAxis(turn, view.x, view.y, view.z);
        Vector3f b = view.cross(a, new Vector3f()).mul(scale);
        a.mul(scale);
        vertex(buffer, new Vector3f(center).add(a).add(b), 0.95f, 0.97f, 1, alpha, light);
        vertex(buffer, new Vector3f(center).sub(a).add(b), 0.95f, 0.97f, 1, alpha, light);
        vertex(buffer, new Vector3f(center).sub(a).sub(b), 0.95f, 0.97f, 1, alpha, light);
        vertex(buffer, new Vector3f(center).add(a).sub(b), 0.95f, 0.97f, 1, alpha, light);
    }

    private static void streak(Matrix4f matrix, VertexConsumer buffer, int light, float phase, float alpha, Vector3f from, Vector3f bend, Vector3f to) {
        float head = phase * 1.55f, length = 0.55f;
        Vector3f[] left = new Vector3f[SEGMENTS + 1], right = new Vector3f[SEGMENTS + 1];
        float[] fade = new float[SEGMENTS + 1];
        Vector3f center = new Vector3f(), ahead = new Vector3f(), across = new Vector3f();
        float scale = matrix.getScale(new Vector3f()).x;
        for (int s = 0; s <= SEGMENTS; s++) {
            float along = s / (float) SEGMENTS, t = Mth.clamp(head - length * (1 - along), 0, 1);
            matrix.transformPosition(curve(from, bend, to, t, center));
            matrix.transformPosition(curve(from, bend, to, t + 0.03f, ahead));
            // Band immer zur Kamera gedreht, die im Ursprung liegt
            ahead.sub(center).cross(center, across);
            if (across.lengthSquared() < 1e-12f) across.set(0, 1, 0);
            across.normalize((0.08f + 0.2f * along) * scale);
            left[s] = new Vector3f(center).add(across);
            right[s] = new Vector3f(center).sub(across);
            fade[s] = alpha * along * Mth.clamp(t * 4, 0, 1);
        }
        for (int s = 0; s < SEGMENTS; s++) {
            if (fade[s] + fade[s + 1] < 0.02f) continue;
            vertex(buffer, left[s], 0.93f, 0.97f, 1, fade[s], light);
            vertex(buffer, right[s], 0.93f, 0.97f, 1, fade[s], light);
            vertex(buffer, right[s + 1], 0.93f, 0.97f, 1, fade[s + 1], light);
            vertex(buffer, left[s + 1], 0.93f, 0.97f, 1, fade[s + 1], light);
        }
    }

    private static Vector3f curve(Vector3f a, Vector3f b, Vector3f c, float t, Vector3f into) {
        float u = 1 - t;
        return into.set(a).mul(u * u).add(b.x * 2 * u * t, b.y * 2 * u * t, b.z * 2 * u * t).add(c.x * t * t, c.y * t * t, c.z * t * t);
    }

    private static void vertex(VertexConsumer buffer, Vector3f at, float r, float g, float b, float a, int light) {
        buffer.addVertex(at.x, at.y, at.z).setColor(r, g, b, a).setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0, 1, 0);
    }

    private static float random(int seed, int salt) {
        int h = seed * 0x9E3779B9 + salt * 0x85EBCA6B;
        h ^= h >>> 15;
        h *= 0xC2B2AE35;
        h ^= h >>> 13;
        return (h & 0xFFFF) / 65536f;
    }
}
