package local.cinder.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import local.cinder.Cinder;
import local.cinder.SuccessionPayload;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.event.entity.player.PlayerHeartTypeEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

import java.util.Random;

/**
 * "Ecological Succession" screen edge (visual only), two parts:
 * <ul>
 *   <li>a thin leafy rim that grows in from the screen border in {@link #RIM_LAYERS} stages over {@link #GROW_TICKS}
 *       and recedes over {@link #FADE_TICKS} (textures/misc/succession_rim_0..7.png, tools/succession/GenSuccession.java);</li>
 *   <li>single azalea vine strands that fade in and out as a whole, a few at first, then about one per second,
 *       each living up to a minute ({@link SuccessionStrandField}); they sway very slowly (drawn in
 *       {@link #SEGMENT}-pixel pieces that each bend a little). Every other strand is drawn behind the rim, the rest
 *       in front (atlas textures/misc/succession_strands.png + {@link SuccessionStrands}, tools/succession/GenStrands.java).</li>
 * </ul>
 * Everything is drawn at {@link #OPACITY}.
 */
public final class SuccessionOverlay {
    /** Ticks for the rim to grow from nothing to full (vanilla freezing: 140). */
    public static final int GROW_TICKS = 200;
    /** Ticks for the rim to recede. */
    public static final int FADE_TICKS = 100;
    public static final int RIM_LAYERS = 8;
    /** Whole overlay opacity (user: about 20 % see-through). */
    private static final float OPACITY = 0.8f;
    /** Sway: degrees of bend per segment, and the slowest period / extra range in seconds. */
    private static final float SWAY_DEGREES = 0.9f;
    private static final float SWAY_PERIOD_MIN = 7.0f, SWAY_PERIOD_RANGE = 5.0f;
    private static final int SEGMENT = 12;

    private static final ResourceLocation ATLAS =
            ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "textures/misc/succession_strands.png");
    private static final ResourceLocation[] RIM = new ResourceLocation[RIM_LAYERS];
    static {
        for (int i = 0; i < RIM_LAYERS; i++) {
            RIM[i] = ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "textures/misc/succession_rim_" + i + ".png");
        }
    }

    private static final SuccessionStrandField FIELD = new SuccessionStrandField(SuccessionStrands.STRANDS.length, new Random());
    private static float progress, previousProgress;
    private static long lastHeartbeat;

    private SuccessionOverlay() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(SuccessionOverlay::registerLayers);
        NeoForge.EVENT_BUS.addListener(SuccessionOverlay::onClientTick);
        NeoForge.EVENT_BUS.addListener(SuccessionOverlay::onHeartType);
        NeoForge.EVENT_BUS.addListener(SuccessionOverlay::onCameraAngles);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            SuccessionPayload.clearClient();
            progress = previousProgress = 0;
            FIELD.clear();
        });
    }

    private static void registerLayers(RegisterGuiLayersEvent event) {
        // same place as the vanilla freeze / pumpkin overlays: under the hotbar, crosshair and chat
        event.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS,
                ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "ecological_succession"), SuccessionOverlay::render);
    }

    /** Main effect: the local player's normal hearts are drawn as poisoned hearts (wither / frozen still win). */
    private static void onHeartType(PlayerHeartTypeEvent event) {
        if (!SuccessionPayload.clientEffect || event.getEntity() != Minecraft.getInstance().player) return;
        if (event.getType() == Gui.HeartType.NORMAL) event.setType(Gui.HeartType.POISIONED);
    }

    /** Heartbeat screen pulse: a small "lub-dub" dip of the view, in time with the Warden heartbeat sound. */
    private static final float PULSE_PITCH = 0.45f, PULSE_ROLL = 0.2f;
    private static final double PULSE_BEAT = 0.12, PULSE_SECOND = 0.22, PULSE_SECOND_STRENGTH = 0.7;

    private static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        long at = SuccessionPayload.clientHeartbeatAt;
        if (at == 0) return;
        double t = (System.nanoTime() - at) / 1.0e9;
        if (t > 1.0) return;
        double v = bump(t) + PULSE_SECOND_STRENGTH * bump(t - PULSE_SECOND);
        if (v <= 0) return;
        event.setPitch(event.getPitch() + (float) (PULSE_PITCH * v));
        event.setRoll(event.getRoll() + (float) (PULSE_ROLL * v));
    }

    private static double bump(double t) {
        return t < 0 || t > PULSE_BEAT ? 0 : Math.sin(Math.PI * t / PULSE_BEAT);
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.isPaused()) return;
        boolean active = SuccessionPayload.clientActive;
        previousProgress = progress;
        if (active) progress = Math.min(1.0f, progress + 1.0f / GROW_TICKS);
        else progress = Math.max(0.0f, progress - 1.0f / FADE_TICKS);
        FIELD.tick(active);
        long beat = SuccessionPayload.clientHeartbeatAt;
        if (beat != 0 && beat != lastHeartbeat) {
            lastHeartbeat = beat;
            // relative to the listener: the heartbeat is "inside" the player and follows them
            mc.getSoundManager().play(new SimpleSoundInstance(SoundEvents.WARDEN_HEARTBEAT.getLocation(), SoundSource.PLAYERS,
                    1.0f, 1.0f, SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0.0, 0.0, 0.0, true));
        }
    }

    private static void render(GuiGraphics graphics, DeltaTracker delta) {
        float partial = delta.getGameTimeDeltaPartialTick(false);
        float p = Mth.lerp(partial, previousProgress, progress);
        if (p <= 0.0f && !FIELD.anyVisible()) return;
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        drawStrands(graphics, partial, 0);
        drawRim(graphics, p);
        drawStrands(graphics, partial, 1);
        graphics.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    private static void drawRim(GuiGraphics graphics, float p) {
        int w = graphics.guiWidth(), h = graphics.guiHeight();
        for (int i = 0; i < RIM_LAYERS; i++) {
            // stage i fades in while p goes from i/LAYERS to (i+1)/LAYERS: the outer rim first, then inwards
            float alpha = Mth.clamp(p * RIM_LAYERS - i, 0.0f, 1.0f);
            if (alpha <= 0.0f) break;
            graphics.setColor(1.0f, 1.0f, 1.0f, alpha * OPACITY);
            graphics.blit(RIM[i], 0, 0, -90, 0.0f, 0.0f, w, h, w, h);
        }
    }

    /** layer 0 = strands behind the rim (even index), 1 = in front (odd index). */
    private static void drawStrands(GuiGraphics graphics, float partial, int layer) {
        int w = graphics.guiWidth(), h = graphics.guiHeight();
        float scale = h / (float) SuccessionStrands.LAYOUT_H;
        double time = Util.getMillis() / 1000.0;
        PoseStack pose = graphics.pose();
        float[][] strands = SuccessionStrands.STRANDS;
        for (int i = layer; i < strands.length; i += 2) {
            float alpha = FIELD.alpha(i, partial);
            if (alpha <= 0.0f) continue;
            float[] s = strands[i];
            int length = (int) s[3];
            int u = (int) s[5], v = (int) s[6];
            double period = SWAY_PERIOD_MIN + (i * 37 % 50) / 50.0 * SWAY_PERIOD_RANGE;
            double phase = i * 2.39;

            graphics.setColor(1.0f, 1.0f, 1.0f, alpha * OPACITY);
            pose.pushPose();
            pose.translate(s[0] * w, s[1] * h, 0.0f);
            pose.mulPose(Axis.ZP.rotationDegrees(s[2]));
            pose.scale(scale, scale, 1.0f);
            for (int j = 0; j * SEGMENT < length; j++) {
                float bend = (float) (SWAY_DEGREES * Math.sin(time * 2 * Math.PI / period + phase + j * 0.7));
                pose.mulPose(Axis.ZP.rotationDegrees(bend));
                int segW = Math.min(SEGMENT, length - j * SEGMENT);
                graphics.blit(ATLAS, 0, -SuccessionStrands.MID, u + j * SEGMENT, v, segW, SuccessionStrands.SPRITE_H,
                        SuccessionStrands.ATLAS_W, SuccessionStrands.ATLAS_H);
                pose.translate(SEGMENT, 0.0f, 0.0f);
            }
            pose.popPose();
        }
    }
}
