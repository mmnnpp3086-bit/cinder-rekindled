package local.cinder.mixin.xaero;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import local.cinder.client.WaystoneIcons;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xaero.map.WorldMap;
import xaero.map.common.config.option.WorldMapProfiledConfigOptions;
import xaero.map.element.render.ElementRenderInfo;
import xaero.map.graphics.renderer.multitexture.MultiTextureRenderTypeRendererProvider;
import xaero.map.icon.XaeroIcon;
import xaero.map.mods.gui.Waypoint;
import xaero.map.mods.gui.WaypointRenderer;
import xaero.map.mods.gui.WaypointSymbolCreator;

/**
 * World map: waystone waypoints show the waystone's item on their (coloured) flag instead of the initial letter.
 * Items are queued and drawn after the world map's batched flags.
 */
@Mixin(value = WaypointRenderer.class, remap = false)
public abstract class XaeroMapWaypointIconMixin {
    @WrapOperation(method = "renderElement(Lxaero/map/mods/gui/Waypoint;ZDFDDLxaero/map/element/render/ElementRenderInfo;Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lxaero/map/graphics/renderer/multitexture/MultiTextureRenderTypeRendererProvider;)Z",
            at = @At(value = "INVOKE", target = "Lxaero/map/mods/gui/WaypointSymbolCreator;getSymbolTexture(Lnet/minecraft/client/gui/GuiGraphics;Ljava/lang/String;)Lxaero/map/icon/XaeroIcon;"))
    private XaeroIcon cinder$waystoneIcon(WaypointSymbolCreator creator, GuiGraphics guiGraphics, String symbol, Operation<XaeroIcon> original,
                                          @Local(argsOnly = true) Waypoint w, @Local(argsOnly = true, ordinal = 0) boolean hovered) {
        if (w.getOriginal() instanceof xaero.common.minimap.waypoints.Waypoint mw) {
            ItemStack stack = WaystoneIcons.icon(mw.getX(), mw.getY(), mw.getZ(), mw.getName(), mw.getThirdPartyOrigin());
            if (stack != null && !stack.isEmpty()) {
                boolean background = hovered || Boolean.TRUE.equals(WorldMap.INSTANCE.getConfigs().getClientConfigManager()
                        .getEffective(WorldMapProfiledConfigOptions.WAYPOINT_BACKGROUNDS));
                WaystoneIcons.mapGraphics = guiGraphics;
                // flag is 30 x 43 with its tip at 0,0: item in the square top part, or just above the point without flag
                WaystoneIcons.queueMap(guiGraphics.pose().last().pose(), stack, 0F, background ? -27F : -12F, background ? 1.4F : 1.2F);
                ItemStack candle = WaystoneIcons.bannerStoneCandle(mw.getX(), mw.getY(), mw.getZ(), mw.getThirdPartyOrigin());
                if (candle != null) {
                    WaystoneIcons.queueMap(guiGraphics.pose().last().pose(), candle, 0F, background ? -27F : -12F, 40F, (background ? 1.4F : 1.2F) * 0.7F);
                }
                return null;
            }
        }
        return original.call(creator, guiGraphics, symbol);
    }

    @Inject(method = "renderElement(Lxaero/map/mods/gui/Waypoint;ZDFDDLxaero/map/element/render/ElementRenderInfo;Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lxaero/map/graphics/renderer/multitexture/MultiTextureRenderTypeRendererProvider;)Z",
            at = @At("HEAD"), cancellable = true)
    private void cinder$hideDuplicate(Waypoint w, boolean hovered, double optionalDepth, float optionalScale, double partialX, double partialY,
                                      ElementRenderInfo renderInfo, GuiGraphics guiGraphics, MultiBufferSource.BufferSource vanillaBufferSource,
                                      MultiTextureRenderTypeRendererProvider provider, CallbackInfoReturnable<Boolean> cir) {
        if (isDuplicate(w)) cir.setReturnValue(false);
        else shrinkTrialSpawner(w, guiGraphics);
    }

    @Inject(method = "renderElementShadow(Lxaero/map/mods/gui/Waypoint;ZFDDLxaero/map/element/render/ElementRenderInfo;Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lxaero/map/graphics/renderer/multitexture/MultiTextureRenderTypeRendererProvider;)V",
            at = @At("HEAD"), cancellable = true)
    private void cinder$hideDuplicateShadow(Waypoint w, boolean hovered, float optionalScale, double partialX, double partialY,
                                            ElementRenderInfo renderInfo, GuiGraphics guiGraphics, MultiBufferSource.BufferSource vanillaBufferSource,
                                            MultiTextureRenderTypeRendererProvider provider, CallbackInfo ci) {
        if (isDuplicate(w)) ci.cancel();
        else shrinkTrialSpawner(w, guiGraphics);
    }

    /** Trial spawner waypoints are drawn 30% smaller on the world map (the element's pose is pushed/popped by the caller). */
    private static void shrinkTrialSpawner(Waypoint w, GuiGraphics guiGraphics) {
        if (w.getOriginal() instanceof xaero.common.minimap.waypoints.Waypoint mw
                && WaystoneIcons.isSmallOnMap(mw.getThirdPartyOrigin())) {
            guiGraphics.pose().scale(0.7F, 0.7F, 1F);
        }
    }

    private static boolean isDuplicate(Waypoint w) {
        return w.getOriginal() instanceof xaero.common.minimap.waypoints.Waypoint mw
                && (WaystoneIcons.isLegacyDuplicate(mw.getX(), mw.getY(), mw.getZ(), mw.getThirdPartyOrigin())
                || WaystoneIcons.isForeignTeamWaystone(mw.getName(), mw.getThirdPartyOrigin()));
    }

    @Inject(method = "postRender(Lxaero/map/element/render/ElementRenderInfo;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lxaero/map/graphics/renderer/multitexture/MultiTextureRenderTypeRendererProvider;Z)V",
            at = @At("TAIL"))
    private void cinder$drawIcons(ElementRenderInfo renderInfo, MultiBufferSource.BufferSource vanillaBufferSource,
                                  MultiTextureRenderTypeRendererProvider provider, boolean shadow, CallbackInfo ci) {
        WaystoneIcons.flushMap();
    }
}
