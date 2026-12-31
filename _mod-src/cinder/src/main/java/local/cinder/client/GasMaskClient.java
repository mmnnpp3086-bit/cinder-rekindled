package local.cinder.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import com.mojang.math.Axis;
import local.cinder.Cinder;
import local.cinder.CinderRegistry;
import local.cinder.GasMaskFilterItem;
import local.cinder.GasMaskItem;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * Client side of the Gas Mask: Create Big Cannons' mask screen overlay for our mask too, with the glass of
 * the Brass Mask behind it (it cracks as well, see {@link MaskCrack}), the filter timer left of the
 * hotbar while wearing it, and the first-person "screw in a new filter" animation of the Gas Mask Filter.
 */
public final class GasMaskClient {
    private GasMaskClient() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(GasMaskClient::registerLayers);
        // when all mods have registered theirs
        modBus.addListener(EventPriority.LOWEST, GasMaskClient::cracksBehindFrame);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(GasMaskClient::onRenderHand);
        modBus.addListener((FMLClientSetupEvent e) -> {
            if (ModList.get().isLoaded("createbigcannons")) e.enqueueWork(CbcOverlay::register);
        });
    }

    /** Separate class so Create Big Cannons classes are only touched when the mod is there. */
    private static final class CbcOverlay {
        static void register() {
            rbasamoyai.createbigcannons.equipment.gas_mask.GasMaskItem.addOverlayDisplayPredicate(
                    p -> p.getItemBySlot(EquipmentSlot.HEAD).is(CinderRegistry.GAS_MASK.get()));
        }
    }

    // ---------------------------------------------------------------- filter timer left of the hotbar

    private static void registerLayers(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.HOTBAR, ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "gas_mask_timer"),
                GasMaskClient::renderTimer);
        // at the very bottom: the frame, which stays as it is, and the cracks lie on top
        event.registerBelow(VanillaGuiLayers.CAMERA_OVERLAYS, ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "gas_mask_glass"),
                GasMaskClient::renderGlass);
    }

    // ---------------------------------------------------------------- glass

    private static final ResourceLocation GLASS = ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "textures/misc/gas_mask_glass.png");

    /** he looks through the mask right now */
    static boolean visible(Minecraft mc) {
        return mc.player != null && mc.options.getCameraType().isFirstPerson() && mc.getCameraEntity() == mc.player && !mc.player.isSpectator()
                && GasMaskItem.isWorn(mc.player);
    }

    private static LayeredDraw.Layer cracks;

    /** Which of the two mods comes first is up to the loader, so while he wears the mask the frame draws the cracks before itself. */
    private static void cracksBehindFrame(RegisterGuiLayersEvent event) {
        if (!ModList.get().isLoaded("createbigcannons") || !ModList.get().isLoaded("qs_arms_addon")) return;
        try {
            event.wrapLayer(ResourceLocation.fromNamespaceAndPath("createbigcannons", "gas_mask_overlay"), frame -> (graphics, delta) -> {
                if (cracks != null && visible(Minecraft.getInstance())) {
                    cracks.render(graphics, delta);
                    graphics.flush();
                }
                frame.render(graphics, delta);
            });
            event.wrapLayer(ResourceLocation.fromNamespaceAndPath("qs_arms_addon", "fourth_wall_break"), layer -> {
                cracks = layer;
                return (graphics, delta) -> {
                    if (!visible(Minecraft.getInstance())) layer.render(graphics, delta);
                };
            });
        } catch (IllegalArgumentException e) {
            LogUtils.getLogger().warn("Cracks may cover the frame of the Gas Mask", e);
        }
    }

    private static void renderGlass(GuiGraphics graphics, DeltaTracker delta) {
        if (!visible(Minecraft.getInstance())) return;
        int width = graphics.guiWidth(), height = graphics.guiHeight();
        graphics.flush();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        graphics.blit(GLASS, 0, 0, -90, 0, 0, width, height, width, height);
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    private static void renderTimer(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.options.hideGui || player.isSpectator()) return;
        ItemStack mask = player.getItemBySlot(EquipmentSlot.HEAD);
        if (!(mask.getItem() instanceof GasMaskItem)) return;

        int ticks = GasMaskItem.filterTicks(mask);
        int seconds = (ticks + 19) / 20;
        String text = String.format("%d:%02d", seconds / 60, seconds % 60);
        int color = ticks > 0 ? 0xFFFFFF : 0xFF5555;

        int hotbarLeft = graphics.guiWidth() / 2 - 91;
        // the off-hand slot sits left of the hotbar when the main hand is the right one
        boolean offhandLeft = !player.getOffhandItem().isEmpty() && player.getMainArm() == HumanoidArm.RIGHT;
        int right = hotbarLeft - (offhandLeft ? 29 : 0) - 6;
        int textW = mc.font.width(text);
        int x = right - textW - 18;
        int y = graphics.guiHeight() - 19;
        graphics.renderItem(new ItemStack(CinderRegistry.GAS_MASK_FILTER.get()), x, y);
        graphics.drawString(mc.font, text, x + 18, y + 4, color, true);
    }

    // ---------------------------------------------------------------- filter animation

    /**
     * Seconds of the 4 s use: 0..{@link #MOVE} the hand brings the filter to the bottom centre, then 3 twists of
     * {@link #TWIST} s, each starting 1 s after the last. Drawn by us (arm + item) so the hand is always visible,
     * independent of Punchy (only while using; plain holding stays Punchy-style).
     */
    private static final float MOVE = 1.0f, TWIST = 0.7f;
    /** filter size during the animation (held firstperson display scale is 1.05) */
    private static final float ITEM_SCALE = 0.75f;

    /** Fallback if the whole-hands hook below did not run (another mod cancelled the pass first). */
    private static void onRenderHand(net.neoforged.neoforge.client.event.RenderHandEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || !isScrewing(player) || player.getUsedItemHand() != event.getHand()) return;
        event.setCanceled(true);
        draw(event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight(), event.getPartialTick(), player);
    }

    public static boolean isScrewing(LocalPlayer player) {
        return player.isUsingItem() && player.getUseItem().getItem() instanceof GasMaskFilterItem;
    }

    /**
     * Called from {@link local.cinder.mixin.client.HandsRenderMixin} at the head of the first-person hands pass: while a
     * filter is being screwed in, our arm + filter replace the whole pass, so Punchy's own hands are not drawn then.
     */
    public static boolean renderInsteadOfHands(PoseStack pose, net.minecraft.client.renderer.MultiBufferSource.BufferSource buffers,
                                               LocalPlayer player, int light, float partial) {
        if (!isScrewing(player)) return false;
        draw(pose, buffers, light, partial, player);
        buffers.endBatch();
        return true;
    }

    private static void draw(PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers, int light,
                             float partial, LocalPlayer player) {
        Minecraft mc = Minecraft.getInstance();
        ItemStack stack = player.getUseItem();
        float used = GasMaskFilterItem.USE_TICKS - player.getUseItemRemainingTicks() + partial;
        float s = Mth.clamp(used / 20.0f, 0.0f, GasMaskFilterItem.USE_TICKS / 20.0f);
        HumanoidArm arm = player.getUsedItemHand() == net.minecraft.world.InteractionHand.MAIN_HAND
                ? player.getMainArm() : player.getMainArm().getOpposite();
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;

        float move = ease(Mth.clamp(s / MOVE, 0.0f, 1.0f));
        float twist = 0.0f, grip = 0.0f; // grip: 0..1..0 wrist turn during each twist
        if (s > MOVE) {
            float t = s - MOVE;
            int done = Math.min(3, (int) t);
            float f = done >= 3 ? 0.0f : Mth.clamp((t - done) / TWIST, 0.0f, 1.0f);
            twist = (done + ease(f)) * -360.0f; // clockwise as the player sees it = screwing it tight
            grip = Mth.sin(f * (float) Math.PI);
        }

        // where the filter sits: vanilla held position -> bottom centre of the screen
        // start where Punchy holds it (screenshot 2026-12-21): lower right, fist under the filter
        float ix = Mth.lerp(move, side * 0.40f, 0.0f);
        float iy = Mth.lerp(move, -0.16f, -0.30f);
        float iz = Mth.lerp(move, -0.62f, -0.60f);

        // ---- arm: vanilla first-person arm, shifted so the fist grips the filter from below/the side
        pose.pushPose();
        pose.translate(ix - side * 0.56f + side * 0.10f * move, iy + 0.52f - 0.10f * move, iz + 0.72f);
        // wrist turn around the screen axis at the hand, in step with each twist
        pose.translate(side * 0.64f, -0.6f, -0.72f);
        pose.mulPose(Axis.ZP.rotationDegrees(-6.0f * grip * side));
        renderArm(mc, pose, buffers, light, player, side);
        pose.popPose();

        // ---- filter: no display transform, so it spins around its own centre
        pose.pushPose();
        pose.translate(ix, iy, iz);
        pose.mulPose(Axis.XP.rotationDegrees(-20.0f * move)); // open end tipped a little up, towards the face
        pose.mulPose(Axis.YP.rotationDegrees(side * 135.0f * (1 - move)));
        pose.mulPose(Axis.ZP.rotationDegrees(twist));
        pose.scale(ITEM_SCALE, ITEM_SCALE, ITEM_SCALE);
        mc.getItemRenderer().renderStatic(player, stack, net.minecraft.world.item.ItemDisplayContext.NONE, side < 0,
                pose, buffers, player.level(), light,
                net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, player.getId());
        pose.popPose();
    }

    /** Same arm pose as vanilla's first-person empty hand (no swing/equip), from an already placed origin. */
    private static void renderArm(Minecraft mc, PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers, int light,
                                  LocalPlayer player, int side) {
        if (player.isInvisible()) return;
        float f = side;
        pose.mulPose(Axis.YP.rotationDegrees(f * 45.0F));
        pose.translate(f * -1.0F, 3.6F, 3.5F);
        pose.mulPose(Axis.ZP.rotationDegrees(f * 120.0F));
        pose.mulPose(Axis.XP.rotationDegrees(200.0F));
        pose.mulPose(Axis.YP.rotationDegrees(f * -135.0F));
        pose.translate(f * 5.6F, 0.0F, 0.0F);
        var renderer = (net.minecraft.client.renderer.entity.player.PlayerRenderer)
                mc.getEntityRenderDispatcher().<net.minecraft.client.player.AbstractClientPlayer>getRenderer(player);
        if (side > 0) renderer.renderRightHand(pose, buffers, light, player);
        else renderer.renderLeftHand(pose, buffers, light, player);
    }

    private static float ease(float x) {
        return x * x * (3 - 2 * x);
    }
}
