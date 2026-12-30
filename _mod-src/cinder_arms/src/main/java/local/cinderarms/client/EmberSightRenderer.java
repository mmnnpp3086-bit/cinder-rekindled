package local.cinderarms.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.redspace.irons_artifice.client.gun.AttachmentGeoRenderer;
import io.redspace.irons_artifice.client.gun.SimpleItemGeoModel;
import io.redspace.irons_artifice.registry.ItemRegistry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import local.cinderarms.CinderArms;
import local.cinderarms.EmberSight;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Zeichnet das Ember Sight: Sockel mit Batterie und Schalter, Glimmröhre, Glas und Leuchtpunkt. Der Punkt ist wie bei einem echten Reflexvisier auf
 * unendlich gespiegelt: er sitzt dort im Glas, wo die Visierachse vom Auge aus durchs Glas geht. Verschiebt sich die Waffe,
 * bleibt er auf dem Ziel, dreht sie sich, wandert er im Glas mit, und von der Seite ist er gar nicht zu sehen.
 */
public final class EmberSightRenderer extends AttachmentGeoRenderer {
    /** Glasmitte im Modell, halbe Breite und Höhe der Scheibe, Radius der oberen Ecken (siehe tools/ember_sight/gen.py). */
    public static final float CENTER_Y = 2.3F / 16.0F, GLASS_Z = -1.39F / 16.0F;
    private static final float HALF_WIDTH = 1.35F / 16.0F, HALF_HEIGHT = 1.5F / 16.0F, CORNER = 0.6F / 16.0F;
    /** Die Scheibe lehnt oben nach hinten: so viel weiter hinten liegt sie je Einheit Höhe über der Glasmitte. */
    private static final float LEAN = (float) Math.tan(Math.toRadians(16.0));
    private static final List<float[]> PANE = pane();
    private static final float DOT_SPREAD = (float) Math.tan(Math.toRadians(1.3));
    private static final RenderType GLASS = RenderType.entityNoOutline(texture("glass"));
    private static final RenderType DOT = RenderType.entityTranslucentEmissive(texture("dot"));
    private static final RenderType TUBE = RenderType.entityTranslucentEmissive(texture("tube"));
    private static final Map<Matrix4f, AttachmentGeoRenderer> BY_MOUNT = new HashMap<>();
    private final Matrix4f mount;

    public EmberSightRenderer(Matrix4f mount) {
        super(new SimpleItemGeoModel<>(CinderArms.MODID, "ember_sight", "model/ember_sight", "empty"));
        this.mount = mount;
    }

    /** Lage des Visiers relativ zum Bone attachment_optic, je Waffe. */
    public static Matrix4f mountPose(ItemStack gun) {
        if (gun.is(ItemRegistry.CLOCKWORK_RIFLE.get())) return new Matrix4f().translation(0.0F, 1.3F / 16.0F, 0.0F);
        if (gun.is(CinderArms.VETTERLI_71.get()) || gun.is(CinderArms.VETTERLI_71_CYCLONE.get())) return upright(0.8F, 0.59F, 4.0F);
        if (gun.is(CinderArms.MOSIN_NAGANT.get())) return upright(0.8F, 0.44F, -5.4F);
        if (gun.is(CinderArms.AVTOMAT.get())) return upright(1.16F, 0.12F, -5.6F);
        if (gun.is(CinderArms.RANGER_73.get()) || gun.is(CinderArms.FRONTIER_73C.get())) return upright(0.8F, 0.09F, -3.4F);
        if (gun.is(CinderArms.BERTHIER.get()) || gun.is(CinderArms.BERTHIER_CHAUCHAT.get())) return upright(0.8F, 0.06F, -0.5F);
        if (gun.is(CinderArms.CHAUCHAT.get())) return upright(1.15F, 0.3F, 1.0F);
        if (gun.is(CinderArms.GERAET_06.get())) return upright(1.0F, 0.35F, 0.0F);
        if (gun.is(CinderArms.PPR.get()) || gun.is(CinderArms.PPR_CUTTER.get())) return upright(0.93F, 0.39F, 0.0F);
        if (gun.is(CinderArms.LERCKER.get()) || gun.is(CinderArms.LERCKER_ELITE.get())) return upright(0.64F, 0.27F, 0.0F);
        if (gun.is(CinderArms.DOLCH_96.get())) return upright(0.84F, 0.0F, 1.0F);
        return new Matrix4f();
    }

    /** Bei diesen Waffen ist die Halterung für das Scope um 40° gekippt; das Visier sitzt stattdessen gerade oben auf (Versatz in Modell-Pixeln). */
    private static Matrix4f upright(float x, float y, float z) {
        return new Matrix4f().rotationZ((float) Math.toRadians(-40.0)).translate(x / 16.0F, y / 16.0F, z / 16.0F);
    }

    public static Optional<AttachmentGeoRenderer> rendererFor(ItemStack gun, ResourceLocation attachment) {
        if (gun == null || !EmberSight.ID.equals(attachment)) return Optional.empty();
        return Optional.of(BY_MOUNT.computeIfAbsent(mountPose(gun), EmberSightRenderer::new));
    }

    private static ResourceLocation texture(String part) {
        return ResourceLocation.fromNamespaceAndPath(CinderArms.MODID, "textures/item/model/ember_sight_" + part + ".png");
    }

    @Override
    public void renderAttachment(PoseStack poseStack, MultiBufferSource buffers, int light, float partialTick) {
        poseStack.mulPose(mount); // der Aufrufer stellt die Pose danach zurück
        super.renderAttachment(poseStack, buffers, light, partialTick);
        float glow = flicker(System.nanoTime() / 1.0E9);
        PoseStack.Pose pose = poseStack.last();
        tube(pose, buffers.getBuffer(TUBE), glow);

        fan(pose, buffers.getBuffer(GLASS), PANE, 0.0F, 0.0F, HALF_HEIGHT, GLASS_Z, 1.0F, light);

        Vector3f eye = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(pose.pose()).invert().transformPosition(new Vector3f());
        float x = eye.x, y = eye.y - CENTER_Y;
        float distance = eye.z - GLASS_Z - y * LEAN;
        if (distance <= 0.0F || distance > 3.0F) return;
        float half = distance * DOT_SPREAD;
        List<float[]> dot = clip(List.of(new float[] {x - half, y - half}, new float[] {x + half, y - half},
                new float[] {x + half, y + half}, new float[] {x - half, y + half}));
        if (dot.size() >= 3) fan(pose, buffers.getBuffer(DOT), dot, x, y, half, GLASS_Z + 0.0008F, 0.9F * glow, LightTexture.FULL_BRIGHT);
    }

    /** Meist ein kaum sichtbares Zittern, alle paar Sekunden ein kurzer schwacher Aussetzer. */
    static float flicker(double seconds) {
        float shimmer = 0.05F * noise(seconds * 11.0, 1) + 0.05F * noise(seconds * 2.3, 2);
        float gate = Mth.clamp((noise(seconds * 0.8, 3) - 0.78F) / 0.12F, 0.0F, 1.0F);
        return 1.0F - shimmer - 0.26F * gate * noise(seconds * 22.0, 4);
    }

    /** Glattes Zufallsrauschen, 0 bis 1. */
    private static float noise(double t, int seed) {
        long cell = (long) Math.floor(t);
        float f = (float) (t - cell);
        return Mth.lerp(f * f * (3.0F - 2.0F * f), hash(cell, seed), hash(cell + 1, seed));
    }

    private static float hash(long cell, int seed) {
        long h = cell * 0x9E3779B97F4A7C15L + seed * 0xC2B2AE3D27D4EB4FL;
        h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
        h = (h ^ h >>> 27) * 0x94D049BB133111EBL;
        return ((h ^ h >>> 31) >>> 40) / (float) (1 << 24);
    }

    /** Umriss der Scheibe um die Glasmitte, gegen den Uhrzeigersinn: unten eckig, oben abgerundet. */
    private static List<float[]> pane() {
        List<float[]> outline = new ArrayList<>(12);
        outline.add(new float[] {-HALF_WIDTH, -HALF_HEIGHT});
        outline.add(new float[] {HALF_WIDTH, -HALF_HEIGHT});
        for (int side = 0; side < 2; side++) {
            float centerX = (side == 0 ? 1.0F : -1.0F) * (HALF_WIDTH - CORNER);
            for (int i = 0; i <= 4; i++) {
                double angle = Math.PI / 2.0 * (side + i / 4.0);
                outline.add(new float[] {centerX + CORNER * (float) Math.cos(angle), HALF_HEIGHT - CORNER + CORNER * (float) Math.sin(angle)});
            }
        }
        return List.copyOf(outline);
    }

    /** Schneidet ein Vieleck auf den Umriss der Scheibe zu (Koordinaten um die Glasmitte). */
    private static List<float[]> clip(List<float[]> polygon) {
        for (int side = 0; side < PANE.size() && !polygon.isEmpty(); side++) {
            float[] from = PANE.get(side), to = PANE.get((side + 1) % PANE.size());
            float nx = to[1] - from[1], ny = from[0] - to[0], edge = from[0] * nx + from[1] * ny;
            List<float[]> kept = new ArrayList<>(polygon.size() + 1);
            for (int i = 0; i < polygon.size(); i++) {
                float[] a = polygon.get(i), b = polygon.get((i + 1) % polygon.size());
                float da = edge - a[0] * nx - a[1] * ny, db = edge - b[0] * nx - b[1] * ny;
                if (da >= 0.0F) kept.add(a);
                if (da * db < 0.0F) {
                    float t = da / (da - db);
                    kept.add(new float[] {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t});
                }
            }
            polygon = kept;
        }
        return polygon;
    }

    /** Konvexes Vieleck in der Glasebene als Vierecke; die Textur deckt das Quadrat um (cx, cy) mit halber Kante half ab. */
    private static void fan(PoseStack.Pose pose, VertexConsumer buffer, List<float[]> polygon, float cx, float cy, float half, float z, float alpha, int light) {
        for (int i = 1; i + 1 < polygon.size(); i += 2) {
            float[][] quad = {polygon.getFirst(), polygon.get(i), polygon.get(i + 1), polygon.get(Math.min(i + 2, polygon.size() - 1))};
            for (float[] p : quad) {
                vertex(pose, buffer, p[0], p[1] + CENTER_Y, z + p[1] * LEAN, (p[0] - cx) / half * 0.5F + 0.5F, 0.5F - (p[1] - cy) / half * 0.5F, 1.0F, alpha, light);
            }
        }
    }

    private static void tube(PoseStack.Pose pose, VertexConsumer buffer, float glow) {
        float x = 0.17F / 16.0F, y0 = 0.45F / 16.0F, y1 = 0.75F / 16.0F, z0 = -0.8F / 16.0F, z1 = 0.1F / 16.0F;
        float[][] around = {{-x, y0}, {-x, y1}, {x, y1}, {x, y0}};
        for (int i = 0; i < 4; i++) {
            float[] a = around[i], b = around[(i + 1) % 4];
            vertex(pose, buffer, a[0], a[1], z0, 0.0F, 0.0F, glow, 1.0F, LightTexture.FULL_BRIGHT);
            vertex(pose, buffer, a[0], a[1], z1, 1.0F, 0.0F, glow, 1.0F, LightTexture.FULL_BRIGHT);
            vertex(pose, buffer, b[0], b[1], z1, 1.0F, 1.0F, glow, 1.0F, LightTexture.FULL_BRIGHT);
            vertex(pose, buffer, b[0], b[1], z0, 0.0F, 1.0F, glow, 1.0F, LightTexture.FULL_BRIGHT);
        }
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z, float u, float v, float shade, float alpha, int light) {
        buffer.addVertex(pose, x, y, z).setColor(shade, shade, shade, Mth.clamp(alpha, 0.0F, 1.0F)).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0F, 1.0F, 0.0F);
    }
}
