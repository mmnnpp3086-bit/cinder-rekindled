package local.cinder;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server -> client: whether the player is forced into first person. Third person (F5) is only allowed
 * inside a savezone ("Safe Zone"); creative and spectator players are never locked.
 * Enforced client-side by {@link local.cinder.client.CinderClient}.
 */
public record CameraLockPayload(boolean locked) implements CustomPacketPayload {
    public static final Type<CameraLockPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "camera_lock"));

    public static final StreamCodec<ByteBuf, CameraLockPayload> CODEC =
            ByteBufCodecs.BOOL.map(CameraLockPayload::new, CameraLockPayload::locked);

    /** Last state received from the server; false when not connected to a Cinder server. */
    public static volatile boolean clientLocked;

    public static void handle(CameraLockPayload payload, IPayloadContext context) {
        clientLocked = payload.locked();
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
