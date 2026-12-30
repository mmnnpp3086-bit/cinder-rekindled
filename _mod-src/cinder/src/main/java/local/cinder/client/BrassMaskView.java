package local.cinder.client;

import com.mojang.blaze3d.systems.RenderSystem;
import local.cinder.BumpHelmetItem;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * What the wearer of a Brass Mask sees while it is down: black around the window and the glass over the rest, still like
 * the overlay of a carved pumpkin, below the HUD but above {@link MaskCrack}, so that cracks end at the frame. It only moves while the mask is folded.
 */
@EventBusSubscriber(modid = "cinder", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
final class BrassMaskView {
    private BrassMaskView() {}

    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("cinder", "textures/misc/brass_mask_overlay.png");
    /** seconds to fold it */
    private static final float FOLD = .18F;
    /** 0 up .. 1 down */
    private static float down;
    private static long last;

    @SubscribeEvent
    static void layers(RegisterGuiLayersEvent event) {
        event.registerBelow(VanillaGuiLayers.CROSSHAIR, ResourceLocation.fromNamespaceAndPath("cinder", "brass_mask"), BrassMaskView::render);
    }

    /** he looks through the glass right now */
    static boolean visible(Minecraft mc) {
        return down > 0 && mc.player != null && mc.options.getCameraType().isFirstPerson() && mc.getCameraEntity() == mc.player;
    }

    private static void render(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        long now = Util.getMillis();
        float step = (now - last) / 1000F / FOLD;
        last = now;
        boolean on = mc.player.isAlive() && !mc.player.isSpectator() && BumpHelmetItem.isDown(BumpHelmetItem.wornMask(mc.player));
        down = Mth.clamp(down + (on ? step : -step), 0, 1);
        if (!visible(mc)) return;
        int width = graphics.guiWidth(), height = graphics.guiHeight(), y = Math.round((down * (2 - down) - 1) * height);
        graphics.flush();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        graphics.blit(TEXTURE, 0, y, -90, 0, 0, width, height, width, height);
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }
}
