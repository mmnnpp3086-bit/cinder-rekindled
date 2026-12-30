package local.cinder.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import local.cinder.ArmorItems;
import local.cinder.BumpHelmetItem;
import local.cinder.PanoGlassesItem;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * View through quad tube night vision: the finished picture of the world and the hands is copied and drawn again through
 * the tubes (shader cinder:night_vision), before the HUD. The tubes hang on the head, so they lag behind when it turns
 * and bob while walking. Only the picture inside the frame is amplified: around it the world keeps its normal light.
 *
 * Belongs to the Pano Glasses on a worn helmet, which the key (N) turns on; the server keeps that state. Without a charged
 * battery the tubes stay dark.
 */
public final class NightVisionView {
    private NightVisionView() {}

    /** seconds the tubes need to swing down in front of the eyes */
    private static final float SWING = 0.35f;
    /** turning: how far the tubes lag (screen heights per degree), at most this far; spring that pulls them back */
    private static final float LAG = 0.0020f, LAG_MAX = 0.040f, STIFFNESS = 130, DAMPING = 13;
    /** walking: share of vanilla's view bob */
    private static final float BOB_X = 0.14f, BOB_Y = 0.16f, BOB_ROLL = 0.14f;

    private static final KeyMapping KEY = new KeyMapping("key.cinder.toggle_night_vision", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_N,
            "key.categories.misc");
    private static final ResourceLocation SPYGLASS = ResourceLocation.withDefaultNamespace("textures/misc/spyglass_scope.png");
    private static ShaderInstance shader;
    private static RenderTarget copy;
    private static boolean on;
    /** seconds left in the battery, and how far the tubes are powered up */
    private static int charge;
    private static float power;

    private static float down;                 // 0 tubes up .. 1 in front of the eyes
    private static float x, y, vx, vy, roll, vroll, fall;
    private static float lastYaw, lastPitch;
    private static long lastFrame;

    @EventBusSubscriber(modid = "cinder", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    static final class Setup {
        @SubscribeEvent
        static void keys(RegisterKeyMappingsEvent event) {
            event.register(KEY);
        }

        @SubscribeEvent
        static void shaders(RegisterShadersEvent event) throws IOException {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath("cinder", "night_vision"), DefaultVertexFormat.POSITION), s -> shader = s);
        }
    }

    @EventBusSubscriber(modid = "cinder", value = Dist.CLIENT)
    static final class Game {
        /** Before other mods look at their keys: Simple Voice Chat has "disable voice chat" on N as well. */
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        static void keys(ClientTickEvent.Pre event) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) return;
            boolean glasses = !BumpHelmetItem.wornGlasses(mc.player).isEmpty() || !BumpHelmetItem.wornMask(mc.player).isEmpty(), pressed = false;
            while (KEY.consumeClick()) pressed = true;
            if (!pressed || !glasses) return;
            for (KeyMapping other : mc.options.keyMappings) {
                if (other != KEY && other.same(KEY)) while (other.consumeClick()) { }
            }
            PacketDistributor.sendToServer(new ArmorItems.Toggle());
        }

        @SubscribeEvent
        static void tick(ClientTickEvent.Post event) {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player == null) return;
            ItemStack glasses = BumpHelmetItem.wornGlasses(player);
            on = player.isAlive() && glasses.has(ArmorItems.NIGHT_VISION.get());
            int now = PanoGlassesItem.charge(glasses);
            if (now > charge + 1) power = 0; // a fresh battery: they start up again
            charge = now;
        }

        @SubscribeEvent
        static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
            on = false;
            down = 0;
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
        static void beforeHud(RenderGuiEvent.Pre event) {
            Minecraft mc = Minecraft.getInstance();
            if (shader == null || mc.player == null || (!on && down <= 0)) return;
            float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
            move(mc.player, partial, mc.options.bobView().get(), mc.isPaused());
            if (visible(mc) && down > 0) draw(mc, mc.player, partial);
        }
    }

    private static boolean visible(Minecraft mc) {
        return (on || down > 0) && mc.options.getCameraType().isFirstPerson() && mc.getCameraEntity() == mc.player;
    }

    /** One frame of the tubes' own motion. */
    private static void move(LocalPlayer player, float partial, boolean bob, boolean paused) {
        long now = Util.getNanos();
        float dt = (now - lastFrame) / 1.0e9f, yaw = player.getViewYRot(partial), pitch = player.getViewXRot(partial);
        lastFrame = now;
        float turn = Mth.wrapDegrees(yaw - lastYaw), nod = pitch - lastPitch;
        lastYaw = yaw;
        lastPitch = pitch;
        if (paused) return;
        if (dt > 0.25f) { // just switched on, or a hitch: start at rest
            x = y = vx = vy = roll = vroll = 0;
            turn = nod = 0;
            dt = Math.min(dt, 0.05f);
        }
        down = Mth.clamp(down + (on ? dt : -dt) / SWING, 0, 1);
        power = Mth.clamp(power + (on && charge > 0 && down > 0.7f ? dt / 0.30f : -dt / 0.12f), 0, 1);
        float speed = (float) (player.getY() - player.yo);
        if (player.onGround()) speed = 0;
        x -= turn * LAG;
        y += nod * LAG;
        roll += turn * LAG * 0.35f;
        vy -= (speed - fall) * 0.5f; // jumping presses them down, landing makes them dip
        fall = speed;
        for (float left = dt; left > 0; left -= 0.004f) {
            float h = Math.min(left, 0.004f);
            vx += (-STIFFNESS * x - DAMPING * vx) * h;
            vy += (-STIFFNESS * y - DAMPING * vy) * h;
            vroll += (-STIFFNESS * roll - DAMPING * vroll) * h;
            x += vx * h;
            y += vy * h;
            roll += vroll * h;
        }
        x = Mth.clamp(x, -0.2f, 0.2f);
        y = Mth.clamp(y, -0.2f, 0.2f);
        roll = Mth.clamp(roll, -0.1f, 0.1f);
    }

    private static void draw(Minecraft mc, LocalPlayer player, float partial) {
        RenderTarget main = mc.getMainRenderTarget();
        if (copy == null) copy = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
        if (copy.width != main.width || copy.height != main.height) copy.resize(main.width, main.height, Minecraft.ON_OSX);
        copy.setFilterMode(GL11.GL_LINEAR);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, copy.width, copy.height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        main.bindWrite(true);

        float ox = LAG_MAX * (float) Math.tanh(x / LAG_MAX), oy = LAG_MAX * (float) Math.tanh(y / LAG_MAX), tilt = roll;
        if (mc.options.bobView().get()) {
            float step = -(player.walkDist + (player.walkDist - player.walkDistO) * partial) * Mth.PI;
            float bob = Mth.lerp(partial, player.oBob, player.bob);
            ox += Mth.sin(step) * bob * BOB_X;
            oy -= Math.abs(Mth.cos(step - 0.35f)) * bob * BOB_Y;
            tilt += Mth.sin(step - 0.25f) * bob * BOB_ROLL;
        }
        float time = (Util.getMillis() % 600000L) / 1000f; // breathing: hardly there
        ox += Mth.sin(time * 0.9f) * 0.0018f;
        oy += Mth.sin(time * 1.7f) * 0.0028f;
        float up = 1 - down;
        oy += up * up * 1.25f;

        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableBlend();
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderTexture(0, copy.getColorTextureId());
        RenderSystem.setShaderTexture(1, SPYGLASS);
        shader.safeGetUniform("Screen").set((float) main.width, (float) main.height);
        shader.safeGetUniform("Offset").set(ox, oy);
        shader.safeGetUniform("Roll").set(tilt);
        shader.safeGetUniform("Seed").set(time % 61f);
        shader.safeGetUniform("Power").set(power * power);
        BufferBuilder quad = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        quad.addVertex(-1, -1, 0);
        quad.addVertex(1, -1, 0);
        quad.addVertex(1, 1, 0);
        quad.addVertex(-1, 1, 0);
        BufferUploader.drawWithShader(quad.buildOrThrow());
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
    }
}
