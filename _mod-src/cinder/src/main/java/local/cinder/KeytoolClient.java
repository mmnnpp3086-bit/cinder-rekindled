package local.cinder;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent;

/** Draws the two key counts on the Keytool's icon, in the corners next to its keys and in light tones of their colours (readable on top of the keys). */
public final class KeytoolClient {
    private KeytoolClient() {}

    public static void init(IEventBus modBus) {
        modBus.addListener((RegisterItemDecorationsEvent e) -> e.register(CinderRegistry.KEYTOOL.get(), KeytoolClient::render));
    }

    private static boolean render(GuiGraphics graphics, Font font, ItemStack tool, int x, int y) {
        KeytoolItem.Keys keys = KeytoolItem.keys(tool);
        if (keys.trial() == 0 && keys.ominous() == 0) return false;
        if (keys.ominous() > 0) draw(graphics, font, keys.ominous(), x, y, false, 0x7BDBB0);
        if (keys.trial() > 0) draw(graphics, font, keys.trial(), x, y, true, 0xFFB08A);
        return true; // restores the render state
    }

    private static void draw(GuiGraphics graphics, Font font, int count, int x, int y, boolean bottomRight, int color) {
        String text = Integer.toString(count);
        float scale = 0.75f;
        graphics.pose().pushPose();
        graphics.pose().translate(bottomRight ? x + 17 - font.width(text) * scale : x, bottomRight ? y + 17 - 8 * scale : y, 200);
        graphics.pose().scale(scale, scale, 1);
        graphics.drawString(font, text, 0, 0, color, true);
        graphics.pose().popPose();
    }
}
