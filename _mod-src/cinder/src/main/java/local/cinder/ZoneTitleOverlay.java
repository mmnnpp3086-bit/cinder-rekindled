package local.cinder;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client only: zone transition title, drawn like the vanilla title but at half its size
 * (title scale 2 instead of 4, subtitle 1 instead of 2).
 */
public final class ZoneTitleOverlay {
    private static final int FADE_IN = 5, STAY = 15, FADE_OUT = 10; // 1.5 s total
    private static final float TITLE_SCALE = 2.0f, SUBTITLE_SCALE = 1.0f;

    private static Component title = Component.empty();
    private static Component subtitle = Component.empty();
    private static int ticksLeft;

    private ZoneTitleOverlay() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(ZoneTitleOverlay::registerLayers);
        NeoForge.EVENT_BUS.addListener(ZoneTitleOverlay::onClientTick);
    }

    static void show(Component newTitle, Component newSubtitle) {
        title = newTitle;
        subtitle = newSubtitle;
        ticksLeft = FADE_IN + STAY + FADE_OUT;
    }

    private static void registerLayers(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.TITLE,
                ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "zone_title"), ZoneTitleOverlay::render);
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        if (ticksLeft > 0 && !Minecraft.getInstance().isPaused()) ticksLeft--;
    }

    private static void render(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (ticksLeft <= 0 || mc.options.hideGui) return;
        float t = ticksLeft - delta.getGameTimeDeltaPartialTick(false);
        int total = FADE_IN + STAY + FADE_OUT;
        float alpha;
        if (t > total - FADE_IN) alpha = (total - t) / FADE_IN;
        else if (t < FADE_OUT) alpha = t / FADE_OUT;
        else alpha = 1.0f;
        int a = Mth.clamp((int) (alpha * 255.0f), 0, 255);
        if (a <= 8) return;
        int color = 0xFFFFFF | (a << 24);

        Font font = mc.font;
        graphics.pose().pushPose();
        graphics.pose().translate(graphics.guiWidth() / 2.0f, graphics.guiHeight() / 2.0f, 0.0f);

        graphics.pose().pushPose();
        graphics.pose().scale(TITLE_SCALE, TITLE_SCALE, TITLE_SCALE);
        graphics.drawStringWithBackdrop(font, title, -font.width(title) / 2, -10, font.width(title), color);
        graphics.pose().popPose();

        if (!subtitle.getString().isEmpty()) {
            graphics.pose().pushPose();
            graphics.pose().scale(SUBTITLE_SCALE, SUBTITLE_SCALE, SUBTITLE_SCALE);
            graphics.drawStringWithBackdrop(font, subtitle, -font.width(subtitle) / 2, 5, font.width(subtitle), color);
            graphics.pose().popPose();
        }
        graphics.pose().popPose();
    }
}
