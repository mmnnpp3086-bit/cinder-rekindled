package local.chunkchallenge.client;

import local.chunkchallenge.ChunkChallenge;
import local.chunkchallenge.TimerPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

/** Draws the challenge timer (mm:ss) centered above the hotbar, hearts, hunger and action bar. */
public final class TimerHud {
    private TimerHud() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(TimerHud::registerLayers);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            TimerPayload.clientRunning = false;
            TimerPayload.clientSeconds = 0;
        });
    }

    private static void registerLayers(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.HOTBAR,
                ResourceLocation.fromNamespaceAndPath(ChunkChallenge.MOD_ID, "timer"), TimerHud::render);
    }

    private static void render(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (!TimerPayload.clientRunning || mc.options.hideGui || mc.player == null) return;

        int total = TimerPayload.clientSeconds;
        String text = String.format("%02d:%02d", total / 60, total % 60);

        Font font = mc.font;
        float scale = 0.75f;
        int w = font.width(text);
        int centerX = graphics.guiWidth() / 2;
        // hotbar 22px, xp bar, hearts/armor (~49px), action bar sits at height-68 -> go above that
        int y = graphics.guiHeight() - 88;

        graphics.pose().pushPose();
        graphics.pose().translate(centerX, y, 0);
        graphics.pose().scale(scale, scale, 1f);
        int bx = -w / 2 - 3;
        graphics.fill(bx, -2, bx + w + 6, font.lineHeight + 1, 0x80000000);
        graphics.drawString(font, text, -w / 2, 0, 0xFFFFFF, true);
        graphics.pose().popPose();
    }
}
