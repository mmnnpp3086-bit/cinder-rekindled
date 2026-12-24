package local.cinder;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server -> client: whether the player currently can't take items out of containers ({@link StealGuard}).
 * Only stops the client from predicting the click (no flicker); the server enforces the rule itself.
 */
public record StealLockPayload(boolean locked) implements CustomPacketPayload {
    public static final Type<StealLockPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "steal_lock"));

    public static final StreamCodec<ByteBuf, StealLockPayload> CODEC =
            ByteBufCodecs.BOOL.map(StealLockPayload::new, StealLockPayload::locked);

    /** Last state received from the server; false when not connected to a Cinder server. */
    public static volatile boolean clientLocked;

    public static void handle(StealLockPayload payload, IPayloadContext context) {
        clientLocked = payload.locked();
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
