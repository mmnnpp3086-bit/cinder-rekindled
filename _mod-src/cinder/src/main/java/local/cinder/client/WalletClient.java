package local.cinder.client;

import local.cinder.CinderRegistry;
import local.cinder.WalletItem;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent;

/** Draws the number of emeralds on the Wallet's icon. */
public final class WalletClient {
    private WalletClient() {}

    public static void init(IEventBus modBus) {
        modBus.addListener((RegisterItemDecorationsEvent e) -> e.register(CinderRegistry.WALLET.get(), WalletClient::renderCount));
    }

    /** Bottom right like a stack count, but the exact number, shrunk so that all five digits fit on the icon. */
    private static boolean renderCount(GuiGraphics graphics, Font font, ItemStack wallet, int x, int y) {
        int count = WalletItem.count(wallet);
        if (count <= 0) return false;
        String text = Integer.toString(count);
        int width = font.width(text);
        float scale = Math.min(0.75f, 17f / width);
        graphics.pose().pushPose();
        graphics.pose().translate(x + 17 - width * scale, y + 17 - 8 * scale, 200);
        graphics.pose().scale(scale, scale, 1);
        graphics.drawString(font, text, 0, 0, 0xFFFFFF, true);
        graphics.pose().popPose();
        return true; // restores the render state
    }
}
