package local.cinder;

import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Client half of {@link StealGuard}: forgets the lock when leaving a server. */
public final class StealClient {
    private StealClient() {}

    public static void init() {
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> StealLockPayload.clientLocked = false);
    }
}
