package local.cinder;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server -> client: Ecological Succession stage of the player ({@link EcologicalSuccession}):
 * 0 = outside, 1 = in an ecological_succession zone (screen overlay grows), 2 = main effect running
 * (poisoned hearts on the client; damage and the sprint lock are server-side).
 */
public record SuccessionPayload(int stage) implements CustomPacketPayload {
    public static final Type<SuccessionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "ecological_succession"));

    public static final StreamCodec<ByteBuf, SuccessionPayload> CODEC =
            ByteBufCodecs.VAR_INT.map(SuccessionPayload::new, SuccessionPayload::stage);

    /** Last state received from the server; false when not connected to a Cinder server. */
    public static volatile boolean clientActive;
    public static volatile boolean clientEffect;

    /** Flag on top of the stage: play the heartbeat screen pulse now (stage itself unchanged). */
    public static final int HEARTBEAT = 0x10;
    /** System.nanoTime() of the last heartbeat pulse (client), 0 = none. */
    public static volatile long clientHeartbeatAt;

    public static void handle(SuccessionPayload payload, IPayloadContext context) {
        int stage = payload.stage() & 0x0F;
        clientActive = stage >= 1;
        clientEffect = stage >= 2;
        if ((payload.stage() & HEARTBEAT) != 0) clientHeartbeatAt = System.nanoTime();
    }

    public static void clearClient() {
        clientActive = false;
        clientEffect = false;
        clientHeartbeatAt = 0;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
