package local.cinder.client;

import local.cinder.CameraLockPayload;
import local.cinder.Cinder;
import net.minecraft.client.CameraType;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import local.cinder.CinderRegistry;
import local.cinder.CinderTeam;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import local.cinder.ScoresPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.common.NeoForge;

public final class CinderClient {
    private CinderClient() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(CinderClient::registerLayers);
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) ->
                e.registerBlockEntityRenderer(CinderRegistry.BANNER_STONE_BE.get(), BannerStoneRenderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) ->
                e.registerEntityRenderer(CinderRegistry.GUN_TRADER.get(), GunTraderRenderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> {
            CinderRegistry.ARMORED_VILLAGERS.forEach((team, type) -> e.registerEntityRenderer(type.get(),
                    context -> new ArmoredVillagerRenderer(context, team.name().toLowerCase(java.util.Locale.ROOT))));
            e.registerEntityRenderer(CinderRegistry.ARMORED_VILLAGER_GRAY.get(), context -> new ArmoredVillagerRenderer(context, "gray"));
            e.registerEntityRenderer(CinderRegistry.TALLBOY.get(), TallboyRenderer::new);
            e.registerEntityRenderer(CinderRegistry.TALLBOY_CARRIER.get(), TallboyRenderer::new);
            e.registerEntityRenderer(CinderRegistry.SPECILLAGER.get(), SpecillagerRenderer::new);
            e.registerEntityRenderer(CinderRegistry.SLITHERING_TRADER.get(), SlitheringTraderRenderer::new);
        });
        modBus.addListener((EntityRenderersEvent.RegisterLayerDefinitions e) -> {
            e.registerLayerDefinition(ArmoredVillagerModel.LAYER, ArmoredVillagerModel::createLayer);
            e.registerLayerDefinition(TallboyModel.LAYER, TallboyModel::createLayer);
            e.registerLayerDefinition(SpecillagerModel.LAYER, SpecillagerModel::createLayer);
            e.registerLayerDefinition(SpecillagerModel.BANNER_LAYER, SpecillagerModel::createBannerLayer);
            e.registerLayerDefinition(SlitheringTraderModel.LAYER, SlitheringTraderModel::createLayer);
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            ScoresPayload.clientScores = null;
            CameraLockPayload.clientLocked = false;
            local.cinder.BellGlowPayload.clearClient();
            WaystoneIcons.save();
            local.cinder.BannerStonesPayload.clientStones = java.util.List.of();
            local.cinder.BannerStonesPayload.clientVersion++;
            local.cinder.GuardHolders.Payload.setClient(java.util.List.of());
            local.cinder.TrialSpawnerWaypoints.Payload.clientSpawners = java.util.List.of();
            local.cinder.TrialSpawnerWaypoints.Payload.clientVersion++;
            local.cinder.SlitheringTraderWaypoints.Payload.setClient(java.util.List.of());
        });
        if (net.neoforged.fml.ModList.get().isLoaded("xaerominimap")) {
            NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> local.cinder.client.xaero.XaeroBannerWaypoints.tick());
        }
        NeoForge.EVENT_BUS.addListener(CinderClient::enforceCameraLock);
        NeoForge.EVENT_BUS.addListener(SpecillagerRadioSound::onPlay);
        RenderStateGuard.init(modBus);
        VeilHandFix.init();
        ItemPrices.init(modBus);
    }

    /** Outside of safe zones the server locks the camera: F5 is undone right after the key is handled, before rendering. */
    private static void enforceCameraLock(ClientTickEvent.Post event) {
        if (!CameraLockPayload.clientLocked) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (mc.options.getCameraType() != CameraType.FIRST_PERSON) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
    }

    private static void registerLayers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "scores"), CinderClient::renderScores);
    }

    /** Draws "B | R | L | O" in team colours, centred at the top of the screen. */
    private static void renderScores(GuiGraphics graphics, DeltaTracker delta) {
        ScoresPayload scores = ScoresPayload.clientScores;
        Minecraft mc = Minecraft.getInstance();
        if (scores == null || mc.options.hideGui || mc.player == null) return;

        MutableComponent text = Component.empty();
        CinderTeam[] teams = CinderTeam.values();
        for (int i = 0; i < teams.length; i++) {
            if (i > 0) text.append(Component.literal(" | ").withStyle(ChatFormatting.GRAY));
            text.append(Component.literal(Integer.toString(scores.get(teams[i])))
                    .withStyle(teams[i].color));
        }

        Font font = mc.font;
        float scale = 1.2f;
        int width = font.width(text);
        int screenW = graphics.guiWidth();

        graphics.pose().pushPose();
        graphics.pose().translate(screenW / 2f, 4f, 0f);
        graphics.pose().scale(scale, scale, 1f);
        int x = -width / 2;
        graphics.fill(x - 5, -2, x + width + 4, font.lineHeight + 1, 0x80000000);
        graphics.drawString(font, text, x, 0, 0xFFFFFF, true);
        graphics.pose().popPose();
    }
}
