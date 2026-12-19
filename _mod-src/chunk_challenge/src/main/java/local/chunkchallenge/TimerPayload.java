package local.chunkchallenge;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Server → client: whether the challenge runs and how many seconds have passed. */
public record TimerPayload(boolean running, int seconds) implements CustomPacketPayload {
    public static final Type<TimerPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ChunkChallenge.MOD_ID, "timer"));
    public static final StreamCodec<ByteBuf, TimerPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, TimerPayload::running,
            ByteBufCodecs.VAR_INT, TimerPayload::seconds,
            TimerPayload::new);

    /** Last state received on the client (plain fields, safe to load on a dedicated server). */
    public static volatile boolean clientRunning;
    public static volatile int clientSeconds;

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(TimerPayload payload, IPayloadContext context) {
        clientRunning = payload.running();
        clientSeconds = payload.seconds();
    }
}
