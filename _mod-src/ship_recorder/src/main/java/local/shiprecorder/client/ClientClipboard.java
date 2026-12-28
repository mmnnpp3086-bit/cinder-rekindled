package local.shiprecorder.client;

import local.shiprecorder.ClipboardPayload;
import net.minecraft.client.Minecraft;

public final class ClientClipboard {
    public static void set(ClipboardPayload payload) {
        Minecraft.getInstance().keyboardHandler.setClipboard(payload.text());
    }

    private ClientClipboard() {
    }
}
