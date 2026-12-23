package local.cinder.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Workaround + diagnosis for a rare bug (cause unknown) where the first-person hand, the HUD and the
 * inventory suddenly render (semi-)transparent until restart.
 * <ul>
 * <li>Before hand, HUD and screens the shader colour is checked; if it is not opaque white it is reset and
 *     logged, for the whole session, at most once per {@link #LOG_INTERVAL_MS}. The normal HUD fade-in of
 *     Smooth Loading Screen (JuxtUI, 1.2 s after loading) is ignored unless it gets stuck.</li>
 * <li>A key (F9) writes the render state at every stage of one frame to the log and saves a screenshot. The
 *     same dump is logged once per login while everything is presumably fine, for comparison.</li>
 * </ul>
 */
public final class RenderStateGuard {
    private static final Logger LOG = LogUtils.getLogger();
    private static final long LOG_INTERVAL_MS = 10_000;
    private static final long FADE_LIMIT_MS = 5_000;
    private static final long BASELINE_DELAY_MS = 60_000;

    private static final KeyMapping DUMP_KEY = new KeyMapping("key.cinder.dump_render_state",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F9, "key.categories.misc");

    private static long lastLog;
    private static int leaksSinceLog;
    private static long fadeSince;      // 0 = JuxtUI is not fading the HUD
    private static long baselineAt;     // 0 = none pending
    private static String requested;    // dump the next full frame, with this reason
    private static boolean userRequest;
    private static List<String> dump;   // != null while a frame is being recorded

    private RenderStateGuard() {}

    public static void init(IEventBus modBus) {
        modBus.addListener((RegisterKeyMappingsEvent e) -> e.register(DUMP_KEY));
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(EventPriority.HIGHEST, RenderStateGuard::beforeHand);
        bus.addListener((RenderGuiEvent.Pre e) -> check("HUD"));
        bus.addListener((RenderGuiEvent.Post e) -> record("after HUD"));
        bus.addListener((ScreenEvent.Render.Pre e) -> check("screen"));
        bus.addListener((ScreenEvent.Render.Post e) -> record("after screen"));
        bus.addListener((RenderLevelStageEvent e) -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) record("after level");
        });
        bus.addListener(RenderStateGuard::frameStart);
        bus.addListener(RenderStateGuard::frameEnd);
        // raw key event instead of consumeClick(): also works while the inventory is open
        bus.addListener((InputEvent.Key e) -> {
            if (e.getAction() == GLFW.GLFW_PRESS && DUMP_KEY.matches(e.getKey(), e.getScanCode())
                    && Minecraft.getInstance().level != null) {
                requested = "key pressed";
                userRequest = true;
            }
        });
        bus.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> baselineAt = System.currentTimeMillis() + BASELINE_DELAY_MS);
        bus.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> baselineAt = 0);
    }

    private static void beforeHand(RenderHandEvent event) {
        check("hand " + event.getHand());
    }

    // ---- automatic check ----

    private static void check(String where) {
        record("before " + where);
        float[] c = RenderSystem.getShaderColor();
        boolean fading = JuxtUi.hudAlpha() < 1.0f;
        long now = System.currentTimeMillis();
        if (!fading) fadeSince = 0;
        else if (fadeSince == 0) fadeSince = now;
        boolean stuck = fading && now - fadeSince > FADE_LIMIT_MS;

        boolean leak = c[0] != 1.0f || c[1] != 1.0f || c[2] != 1.0f || c[3] != 1.0f;
        if (fading && !stuck) return; // normal fade-in after loading / fade-out on leaving
        if (!leak && !stuck) return;

        String before = Arrays.toString(c);
        if (leak) RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        leaksSinceLog++;
        if (now - lastLog < LOG_INTERVAL_MS) return;
        LOG.warn("[cinder] Render state leak before {}: shaderColor={}, after reset={}, {} time(s) since the last report, JuxtUI: {}",
                where, before, Arrays.toString(RenderSystem.getShaderColor()), leaksSinceLog, JuxtUi.describe());
        lastLog = now;
        leaksSinceLog = 0;
        if (requested == null) requested = "leak detected before " + where;
    }

    // ---- dump of one frame ----

    private static void frameStart(RenderFrameEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (baselineAt != 0 && mc.screen == null && mc.level != null && System.currentTimeMillis() >= baselineAt) {
            baselineAt = 0;
            if (requested == null) requested = "automatic baseline for comparison";
        }
        if (requested == null || mc.level == null || mc.player == null) return;
        dump = new ArrayList<>();
        record("frame start");
    }

    private static void frameEnd(RenderFrameEvent.Post event) {
        if (dump == null) return;
        record("frame end");
        List<String> lines = dump;
        dump = null;
        Minecraft mc = Minecraft.getInstance();
        StringBuilder sb = new StringBuilder("[cinder] Render state dump (").append(requested).append(")\n");
        boolean byUser = userRequest;
        requested = null;
        userRequest = false;
        if (mc.player != null) {
            sb.append("  screen=").append(mc.screen == null ? "none" : mc.screen.getClass().getName())
              .append(" camera=").append(mc.options.getCameraType())
              .append(" hideGui=").append(mc.options.hideGui)
              .append(" invisible=").append(mc.player.isInvisible())
              .append(" spectator=").append(mc.player.isSpectator())
              .append(" using=").append(mc.player.isUsingItem())
              .append(" main=").append(mc.player.getMainHandItem())
              .append(" off=").append(mc.player.getOffhandItem())
              .append(" effects=").append(mc.player.getActiveEffects()).append('\n');
        }
        sb.append("  JuxtUI: ").append(JuxtUi.describe()).append('\n');
        sb.append("  Spatial GUI: isExtractingScreen=")
          .append(staticField("org.tastytrash.spatialGUI.render.SpatialGUIRenderer", "isExtractingScreen")).append('\n');
        for (String line : lines) sb.append("  ").append(line).append('\n');
        LOG.info(sb.toString());
        if (byUser) {
            Screenshot.grab(mc.gameDirectory, mc.getMainRenderTarget(), message -> mc.execute(() -> {
                if (mc.player == null) return;
                mc.gui.getChat().addMessage(Component.translatable("message.cinder.render_state_dumped"));
                mc.gui.getChat().addMessage(message);
            }));
        }
    }

    /** Adds the current state to the dump, if one is being recorded. Only reads, never changes anything. */
    private static void record(String stage) {
        if (dump == null || !RenderSystem.isOnRenderThread()) return;
        ShaderInstance shader = RenderSystem.getShader();
        int[] mask = new int[4];
        GL11.glGetIntegerv(GL11.GL_COLOR_WRITEMASK, mask);
        float[] blendColor = new float[4];
        GL11.glGetFloatv(0x8005 /* GL_BLEND_COLOR */, blendColor);
        dump.add(String.format(java.util.Locale.ROOT,
                "%-22s color=%s fog=%s..%s shader=%s | GL blend=%b rgb=%d/%d alpha=%d/%d eq=%d/%d color=%s | cached blend %s"
                        + " | mask=%s depth=%b func=%d write=%b cull=%b scissor=%b stencil=%b logicOp=%b | fbo=%d main=%d program=%d",
                stage, Arrays.toString(RenderSystem.getShaderColor()),
                RenderSystem.getShaderFogStart(), RenderSystem.getShaderFogEnd(), shader == null ? "none" : shader.getName(),
                GL11.glIsEnabled(GL11.GL_BLEND),
                GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), GL11.glGetInteger(GL14.GL_BLEND_DST_RGB),
                GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA),
                GL11.glGetInteger(GL20.GL_BLEND_EQUATION_RGB), GL11.glGetInteger(GL20.GL_BLEND_EQUATION_ALPHA),
                Arrays.toString(blendColor), cachedBlend(), Arrays.toString(mask),
                GL11.glIsEnabled(GL11.GL_DEPTH_TEST), GL11.glGetInteger(GL11.GL_DEPTH_FUNC),
                GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK), GL11.glIsEnabled(GL11.GL_CULL_FACE),
                GL11.glIsEnabled(GL11.GL_SCISSOR_TEST), GL11.glIsEnabled(GL11.GL_STENCIL_TEST),
                GL11.glIsEnabled(GL11.GL_COLOR_LOGIC_OP),
                GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING), Minecraft.getInstance().getMainRenderTarget().frameBufferId,
                GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM)));
    }

    /** What Minecraft believes the blend state to be; if it differs from GL, a mod changed GL behind its back. */
    private static String cachedBlend() {
        try {
            Object blend = field(GlStateManager.class, "BLEND").get(null);
            Object mode = field(blend.getClass(), "mode").get(blend);
            return field(mode.getClass(), "enabled").get(mode)
                    + " rgb=" + field(blend.getClass(), "srcRgb").get(blend) + "/" + field(blend.getClass(), "dstRgb").get(blend)
                    + " alpha=" + field(blend.getClass(), "srcAlpha").get(blend) + "/" + field(blend.getClass(), "dstAlpha").get(blend);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return "? (" + e.getClass().getSimpleName() + ")";
        }
    }

    private static Field field(Class<?> type, String name) throws NoSuchFieldException {
        Field f = type.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static Object staticField(String type, String name) {
        try {
            return field(Class.forName(type), name).get(null);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            return "n/a";
        }
    }

    /** Smooth Loading Screen's bundled UI library; optional, only read through reflection. */
    private static final class JuxtUi {
        private static final Class<?> ALIGN = load();
        private static final Method HUD_ALPHA = hudAlphaMethod();

        private static Class<?> load() {
            try {
                return Class.forName("juxtui.util.PanoramaAlign");
            } catch (ReflectiveOperationException | LinkageError e) {
                return null;
            }
        }

        private static Method hudAlphaMethod() {
            try {
                return ALIGN == null ? null : ALIGN.getMethod("hudAlpha");
            } catch (NoSuchMethodException e) {
                return null;
            }
        }

        static float hudAlpha() {
            try {
                return HUD_ALPHA == null ? 1.0f : (float) HUD_ALPHA.invoke(null);
            } catch (ReflectiveOperationException e) {
                return 1.0f;
            }
        }

        static String describe() {
            if (ALIGN == null) return "not loaded";
            StringBuilder sb = new StringBuilder("hudAlpha=").append(hudAlpha()).append(" now=").append(System.nanoTime());
            for (Field f : ALIGN.getDeclaredFields()) {
                if (!Modifier.isStatic(f.getModifiers()) || Modifier.isFinal(f.getModifiers())) continue;
                if (f.getType() != long.class && f.getType() != boolean.class) continue;
                sb.append(' ').append(f.getName()).append('=').append(staticField(ALIGN.getName(), f.getName()));
            }
            return sb.toString();
        }
    }
}
