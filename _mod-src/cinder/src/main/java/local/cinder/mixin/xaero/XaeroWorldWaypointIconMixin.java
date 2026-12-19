package local.cinder.mixin.xaero;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import local.cinder.client.WaystoneIcons;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xaero.common.graphics.renderer.multitexture.MultiTextureRenderTypeRendererProvider;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.element.render.MinimapElementRenderInfo;
import xaero.hud.minimap.waypoint.WaypointPurpose;
import xaero.hud.minimap.waypoint.render.world.WaypointWorldRenderer;

/**
 * In-world waypoints of waystones: the coloured box keeps its colour, but instead of the initial letter
 * the waystone's item is drawn in it. Items are queued and drawn after Xaero's batched boxes.
 */
@Mixin(value = WaypointWorldRenderer.class, remap = false)
public abstract class XaeroWorldWaypointIconMixin {
    @Shadow protected int opacity;
    @Shadow protected VertexConsumer waypointBackgroundConsumer;

    @Shadow
    private void renderColorBackground(PoseStack matrixStack, int addedFrame, float r, float g, float b, float a, VertexConsumer consumer) {
    }

    @Inject(method = "renderElement(Lxaero/common/minimap/waypoints/Waypoint;ZZDFDDLxaero/hud/minimap/element/render/MinimapElementRenderInfo;Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;)Z",
            at = @At("HEAD"), cancellable = true)
    private void cinder$captureGraphics(Waypoint w, boolean highlighted, boolean outOfBounds, double optionalDepth, float optionalScale,
                                        double partialX, double partialY, MinimapElementRenderInfo renderInfo, GuiGraphics guiGraphics,
                                        MultiBufferSource.BufferSource vanillaBufferSource, CallbackInfoReturnable<Boolean> cir) {
        WaystoneIcons.worldGraphics = guiGraphics;
        if (WaystoneIcons.isLegacyDuplicate(w.getX(), w.getY(), w.getZ(), w.getThirdPartyOrigin())
                || WaystoneIcons.isForeignTeamWaystone(w.getName(), w.getThirdPartyOrigin())) {
            cir.setReturnValue(false);
            return;
        }
        // in-world waypoints only show up once the player is within MAX_WORLD_DISTANCE blocks (deathpoints always)
        if (w.getPurpose() != WaypointPurpose.DEATH && renderInfo.renderEntityPos != null) {
            double dx = w.getX() + 0.5 - renderInfo.renderEntityPos.x;
            double dy = w.isYIncluded() ? w.getY() - renderInfo.renderEntityPos.y : 0.0;
            double dz = w.getZ() + 0.5 - renderInfo.renderEntityPos.z;
            if (dx * dx + dy * dy + dz * dz > MAX_WORLD_DISTANCE * MAX_WORLD_DISTANCE) {
                cir.setReturnValue(false);
            }
        }
    }

    private static final double MAX_WORLD_DISTANCE = 32.0;

    @Inject(method = "renderIcon", at = @At("HEAD"), cancellable = true)
    private void cinder$waystoneIcon(Waypoint w, boolean highlit, PoseStack matrixStack, Font fontRenderer,
                                     MultiBufferSource.BufferSource bufferSource, CallbackInfo ci) {
        if (w.getPurpose() == WaypointPurpose.DEATH) return;
        ItemStack stack = WaystoneIcons.icon(w.getX(), w.getY(), w.getZ(), w.getName(), w.getThirdPartyOrigin());
        if (stack == null || stack.isEmpty()) return;
        int color = w.getWaypointColor().getHex();
        float red = (color >> 16 & 0xFF) / 255.0F;
        float green = (color >> 8 & 0xFF) / 255.0F;
        float blue = (color & 0xFF) / 255.0F;
        float alpha = 0.52274513F * this.opacity / 100.0F;
        if (highlit) alpha = Math.min(1.0F, alpha * 1.5F);
        // box -6..5 x -10..1 (one pixel bigger than the letter box), item 10 px in its centre
        renderColorBackground(matrixStack, 1, red, green, blue, alpha, this.waypointBackgroundConsumer);
        WaystoneIcons.queueWorld(matrixStack.last().pose(), stack, -0.5F, -4.5F, 10F / 16F);
        ItemStack candle = WaystoneIcons.bannerStoneCandle(w.getX(), w.getY(), w.getZ(), w.getThirdPartyOrigin());
        if (candle != null) WaystoneIcons.queueWorld(matrixStack.last().pose(), candle, -0.5F, -4.5F, 40F, 10F / 16F * 0.7F);
        ci.cancel();
    }

    @Inject(method = "postRender", at = @At("TAIL"))
    private void cinder$drawIcons(MinimapElementRenderInfo renderInfo, MultiBufferSource.BufferSource vanillaBufferSource,
                                  MultiTextureRenderTypeRendererProvider provider, CallbackInfo ci) {
        WaystoneIcons.flushWorld();
    }
}
